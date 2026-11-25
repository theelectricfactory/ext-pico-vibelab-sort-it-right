package com.pico.theelectricfactory.vibelab.content

import android.content.res.AssetManager
import android.util.Log
import com.pico.spatial.core.ecs.BoundingBox
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.ModelComponent
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.resource.MeshInstancesResource
import com.pico.spatial.core.math.Quat
import com.pico.spatial.core.math.Transform
import com.pico.spatial.core.math.Vector3
import com.pico.theelectricfactory.vibelab.game.ITEMS
import com.pico.theelectricfactory.vibelab.game.Material
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield
import org.json.JSONArray
import org.json.JSONObject

/*
 * Know it's pile, built from two delivered files in `assets/models/`:
 *
 * - `PilaBasura_modelos.glb` holds one node per model (a wine bottle, a can, a tray…) at identity.
 * - `PilaBasura_instancias.json` says where each copy goes: `estructura` is the pole and the seven
 *   trays, `objetos` the things on them, each with its `nombre`, the `modelo` it copies, its
 *   `bandeja` (the layer prefix, `P1_Residuos`…) and a position / rotation (xyzw) / scale in metres,
 *   relative to the base of the pole.
 *
 * Each layer becomes one group, `pile_layer_<material>`, which is what the rest of the game talks to.
 * In a layer, a model used once is a plain clone; a model used more than once (cans, bottles, cups)
 * is one entity drawing every copy with a `MeshInstancesResource`, a single draw call. The copies'
 * `nombre`s stay addressable: Sort it's items are fresh clones of their model at their scale
 * ([cloneNode]). A new export is a file replacement, as long as it keeps the names and prefixes.
 */

internal const val PILE_MODELS_URI = "asset://models/PilaBasura_modelos.glb"
internal const val PILE_LAYOUT_ASSET = "models/PilaBasura_instancias.json"

/** The model is ~2.3 m tall; at 0.7 it stands ~1.6 m, at eye height, every tray in view. */
internal const val PILE_SCALE = 0.7f

/** The model's layers, bottom to top, and the name prefixes that make up each. */
internal val PILE_LAYERS: List<Pair<Material, List<String>>> =
    listOf(
        Material.Other to listOf("P1_Residuos", "Bandeja_residuos"),
        Material.Textiles to listOf("P2_Textil", "Bandeja_textil"),
        Material.Metal to listOf("P3_Metal", "Bandeja_metal"),
        Material.Glass to listOf("P4_Vidrio", "Bandeja_vidrio"),
        Material.Plastics to listOf("P5_Plastico", "Bandeja_plastico"),
        Material.Food to listOf("P6_Organico", "Bandeja_organico"),
        Material.Paper to listOf("P7_Papel", "Bandeja_papel"),
    )

/** How far the open layer slides out toward the player (model units). */
internal const val PILE_PULL_OUT = 0.12f

/**
 * The "?" bubbles stand clear of the pile: in front of every layer near their height, even one slid
 * out, by [BUBBLE_GAP] metres. "Near" is the bubble's own height and a little above it, since from eye
 * height a layer overhead can cover a bubble below it.
 */
private const val BUBBLE_GAP = 0.06f
private const val BUBBLE_BELOW = 0.07f
private const val BUBBLE_ABOVE = 0.2f

private const val AXIS_PREFIX = "Eje"
private const val TAG = "PileModel"

/** One copy of a model, as the layout file places it. [layer] is null for the pole. */
private class Placement(
    val name: String,
    val model: String,
    val layer: Material?,
    val position: Vector3,
    val rotation: Quat,
    val scale: Vector3,
) {
    val transform: Transform get() = Transform(position, rotation, scale)
}

private fun layerOf(prefix: String): Material? =
    PILE_LAYERS.firstOrNull { (_, prefixes) -> prefixes.any { prefix.startsWith(it) } }?.first

private fun JSONArray.vector(): Vector3 = Vector3(getDouble(0).toFloat(), getDouble(1).toFloat(), getDouble(2).toFloat())

private fun JSONArray.quat(): Quat =
    Quat(getDouble(0).toFloat(), getDouble(1).toFloat(), getDouble(2).toFloat(), getDouble(3).toFloat())

private fun JSONObject.placement(layerKey: String?): Placement {
    val name = getString("nombre")
    return Placement(
        name = name,
        model = getString("modelo"),
        layer = layerOf(if (layerKey != null) getString(layerKey) else name),
        position = getJSONArray("position").vector(),
        rotation = getJSONArray("rotation_xyzw").quat(),
        scale = getJSONArray("scale").vector(),
    )
}

/** The layout file: the pole and trays first, then every object. */
private fun readLayout(text: String): List<Placement> {
    val json = JSONObject(text)
    val out = mutableListOf<Placement>()
    json.getJSONArray("estructura").let { a -> for (i in 0 until a.length()) out += a.getJSONObject(i).placement(null) }
    json.getJSONArray("objetos").let { a -> for (i in 0 until a.length()) out += a.getJSONObject(i).placement("bandeja") }
    return out
}

/** The axis-aligned box around [local] once it is scaled, turned and moved by [p]: (min, max). */
private fun placedBox(local: BoundingBox, p: Placement): Pair<Vector3, Vector3> {
    var lo = Vector3(Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE)
    var hi = Vector3(-Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE)
    for (sx in listOf(-1f, 1f)) for (sy in listOf(-1f, 1f)) for (sz in listOf(-1f, 1f)) {
        val c = local.center
        val h = local.halfExtent
        val corner = Vector3((c.x + sx * h.x) * p.scale.x, (c.y + sy * h.y) * p.scale.y, (c.z + sz * h.z) * p.scale.z)
        val w = p.rotation.rotateVector(corner) + p.position
        lo = Vector3(minOf(lo.x, w.x), minOf(lo.y, w.y), minOf(lo.z, w.z))
        hi = Vector3(maxOf(hi.x, w.x), maxOf(hi.y, w.y), maxOf(hi.z, w.z))
    }
    return lo to hi
}

/**
 * Where each layer's "?" bubble goes, in room coordinates: at the layer's height, left or right of
 * centre in turn, and in front of every layer it could touch or be hidden by — slid out or not.
 */
private fun bubbleSpots(boxes: Map<Material, Pair<Vector3, Vector3>>): Map<Material, Vector3> {
    fun room(v: Vector3) = PILE_AT + v * PILE_SCALE
    val out = mutableMapOf<Material, Vector3>()
    PILE_LAYERS.forEachIndexed { i, (m, _) ->
        val (lo, hi) = boxes[m] ?: return@forEachIndexed
        val a = room(lo)
        val b = room(hi)
        val y = (a.y + b.y) / 2f
        val front =
            boxes.values.filter { (l, h) -> room(h).y >= y - BUBBLE_BELOW && room(l).y <= y + BUBBLE_ABOVE }
                .maxOf { (_, h) -> PILE_AT.z + (h.z + PILE_PULL_OUT) * PILE_SCALE }
        val side = if (i % 2 == 0) -1f else 1f
        out[m] = Vector3((a.x + b.x) / 2f + side * (b.x - a.x) / 2f * 0.55f, y, front + BUBBLE_GAP)
    }
    return out
}

private fun Entity.setTransform(position: Vector3, rotation: Quat, scale: Vector3) {
    components[TransformComponent::class.java]?.apply {
        setPosition(position)
        setQuaternion(rotation)
        setScaleVector(scale)
    }
}

/**
 * The loaded pile. [root] carries the room position and scale; [layers] are the per-material groups,
 * whose own origin is the pile's (so moving one moves it as a whole); [hits] are their tap targets.
 */
internal class PileModel private constructor(
    val root: Entity,
    /** The models file as loaded, kept hidden: every copy on the pile, and every item, clones it. */
    private val models: Entity,
    /** Every copy on the pile by its `nombre`, so an item can be cloned at its own scale. */
    private val placements: Map<String, Placement>,
    val axis: Entity?,
    val layers: Map<Material, Entity>,
    val hits: Map<Material, Entity>,
    /** Where each layer's "?" bubble goes, in room coordinates: on its front, alternating sides. */
    val bubbleSpots: Map<Material, Vector3>,
) {
    /**
     * A copy of the pile object [name] (its `nombre` in the layout) standing on its own: its model at
     * the scale the pile gives it, with no position or rotation. It shares the model's meshes and
     * materials, which stay alive with the pile. Null if there is no such object or model.
     */
    fun cloneNode(name: String): Entity? {
        val p = placements[name] ?: return null
        val copy = cloneModel(models, p.model) ?: return null
        copy.setTransform(Vector3(0f, 0f, 0f), Quat.identity(), p.scale)
        return copy
    }

    companion object {
        /** A shown, stand-alone clone of the models file's node [model], at identity. */
        private fun cloneModel(models: Entity, model: String): Entity? {
            val node = models.findEntity(model) ?: return null
            val copy = node.clone(Entity.CloneOptions(recursive = true, shouldShareMaterialInstance = true)) ?: return null
            copy.enabled = true
            // A copy of an instanced model must draw itself once, not every copy on the pile.
            copy.components[ModelComponent::class.java]?.meshInstances = null
            copy.setTransform(Vector3(0f, 0f, 0f), Quat.identity(), Vector3(1f, 1f, 1f))
            return copy
        }

        /** Loads the models and the layout and builds the pile, or returns null (and logs why). */
        suspend fun load(assets: AssetManager): PileModel? {
            val layout =
                try {
                    withContext(Dispatchers.IO) { assets.open(PILE_LAYOUT_ASSET).bufferedReader().use { readLayout(it.readText()) } }
                } catch (e: Exception) {
                    Log.e(TAG, "could not read $PILE_LAYOUT_ASSET", e)
                    return null
                }
            val models =
                try {
                    Entity.loadSuspend(PILE_MODELS_URI)
                } catch (e: Exception) {
                    Log.e(TAG, "could not load $PILE_MODELS_URI", e)
                    return null
                }
            val root = group("pile")
            root.place(PILE_AT)
            root.setScale(PILE_SCALE)
            models.enabled = false
            root.addChild(models)

            // Each model's own box, to measure the layers without asking the renderer about instances.
            val modelBoxes = mutableMapOf<String, BoundingBox?>()
            fun boxOf(model: String) = modelBoxes.getOrPut(model) { models.findEntity(model)?.getVisualBounds(models.findEntity(model)) }

            val missingModels = layout.map { it.model }.distinct().filter { models.findEntity(it) == null }
            if (missingModels.isNotEmpty()) Log.w(TAG, "models missing from $PILE_MODELS_URI: $missingModels")

            var axis: Entity? = null
            layout.firstOrNull { it.layer == null && it.name.startsWith(AXIS_PREFIX) }?.let { p ->
                axis = cloneModel(models, p.model)?.also {
                    it.setName(p.name)
                    it.setTransform(p.position, p.rotation, p.scale)
                    root.addChild(it)
                }
            }

            val layers = mutableMapOf<Material, Entity>()
            val hits = mutableMapOf<Material, Entity>()
            val boxes = mutableMapOf<Material, Pair<Vector3, Vector3>>()
            PILE_LAYERS.forEachIndexed { i, (m, _) ->
                val here = layout.filter { it.layer == m }
                if (here.isEmpty()) return@forEachIndexed
                val layer = group("pile_layer_${m.name.lowercase()}").withOpacity()
                root.addChild(layer)

                var lo = Vector3(Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE)
                var hi = Vector3(-Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE)
                for ((model, copies) in here.groupBy { it.model }) {
                    val body = cloneModel(models, model) ?: continue
                    if (copies.size == 1) {
                        val p = copies.single()
                        body.setName(p.name)
                        body.setTransform(p.position, p.rotation, p.scale)
                    } else {
                        body.setName("${layer.getName()}_$model")
                        body.components[ModelComponent::class.java]?.meshInstances =
                            MeshInstancesResource.create(body.getName(), copies.map { MeshInstancesResource.Instance(it.name, it.transform) })
                    }
                    layer.addChild(body)
                    val box = boxOf(model) ?: continue
                    for (p in copies) {
                        val (a, b) = placedBox(box, p)
                        lo = Vector3(minOf(lo.x, a.x), minOf(lo.y, a.y), minOf(lo.z, a.z))
                        hi = Vector3(maxOf(hi.x, b.x), maxOf(hi.y, b.y), maxOf(hi.z, b.z))
                    }
                }
                yield()

                val center = Vector3((lo.x + hi.x) / 2f, (lo.y + hi.y) / 2f, (lo.z + hi.z) / 2f)
                val half = Vector3((hi.x - lo.x) / 2f, (hi.y - lo.y) / 2f, (hi.z - lo.z) / 2f)

                // The tap target: the layer's box, a little narrower than the layer so its corners
                // do not reach the panels and bubbles beside the pile.
                val hit = group("pile_layer_${m.name.lowercase()}_hit", center)
                hit.makeInteractive(Vector3(half.x * 1.7f, half.y * 2f, half.z * 1.7f))
                hit.setInteractive(false)
                layer.addChild(hit)

                boxes[m] = lo to hi
                layer.enabled = false
                layers[m] = layer
                hits[m] = hit
            }
            val bubbles = bubbleSpots(boxes)
            adaptMaterials(root)

            val placements = layout.associateBy { it.name }
            // Sort it's items are clones of these objects: say up front if the layout lost any.
            val missing = ITEMS.map { it.node }.filter { it !in placements }
            if (missing.isNotEmpty()) Log.w(TAG, "item nodes missing from the pile: $missing")
            return PileModel(root, models, placements, axis, layers, hits, bubbles)
        }
    }
}

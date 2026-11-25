package com.pico.theelectricfactory.vibelab.content

import android.util.Log
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.resource.BlendingMode
import com.pico.spatial.core.math.EulerAngles
import com.pico.spatial.core.math.Vector3
import java.io.Closeable
import kotlin.random.Random
import com.pico.theelectricfactory.vibelab.game.Item
import com.pico.theelectricfactory.vibelab.game.Material

/*
 * The things the player handles: Sort it's items, and what each material becomes in Reuse it.
 *
 * Items are clones of the pile's own objects (`PilaBasura_modelos.glb`, placed by `PilaBasura_instancias.json`), so what the player
 * sorts is exactly what they saw on the pile. The recycled objects are the delivered models in
 * `assets/models/becomes_<material>.glb`; metal and glass have none, so they reuse a can and a jar
 * from the pile. "Everything else" becomes nothing.
 */

private const val TAG = "Objects"

/** How big an item's collider is at least: roomy enough to catch with a ray or a pinch. */
private const val MIN_GRAB = 0.24f

/** No item is taller or wider than this, so the jeans and the newspapers stay handleable. */
private const val MAX_ITEM_SIZE = 0.34f

/**
 * An item ready to sort, named `item_<id>` (the contract the drag gesture looks for), centred on its
 * visual middle, with a collider. Falls back to a small grey box if the pile has no such object.
 */
internal suspend fun itemEntity(item: Item, pile: PileModel?): Entity {
    val root = group("item_${item.id}").withOpacity()
    val body = pile?.cloneNode(item.node)
    if (body == null) {
        Log.w(TAG, "no node '${item.node}' in the pile; using a box for ${item.id}")
        root.addChild(part(box(0.14f, 0.14f, 0.14f), pbr(color(0xFFB0BEC5))))
        root.makeInteractive(Vector3(MIN_GRAB, MIN_GRAB, MIN_GRAB))
        return root
    }
    root.addChild(body)
    fitInside(root, body, MAX_ITEM_SIZE, centre = true)
    val b = body.getVisualBounds(root)
    val size = b.halfExtent * 2f
    root.makeInteractive(Vector3(maxOf(size.x + 0.06f, MIN_GRAB), maxOf(size.y + 0.06f, MIN_GRAB), maxOf(size.z + 0.06f, MIN_GRAB)))
    return root
}

/** How big a recycled object is over its bin: about the bin's own width, so it has presence. */
private const val BECOMES_HEIGHT = 0.4f

/** The delivered recycled objects, and the pile nodes that stand in for metal and glass. */
private fun becomesSource(m: Material): String? =
    when (m) {
        Material.Paper -> "asset://models/becomes_paper.glb"
        Material.Plastics -> "asset://models/becomes_plastics.glb"
        Material.Food -> "asset://models/becomes_food.glb"
        Material.Textiles -> "asset://models/becomes_textiles.glb"
        Material.Metal -> "node:P3_Metal_lata_bebida_01"
        Material.Glass -> "node:P4_Vidrio_frasco_mermelada_01"
        Material.Other -> null
    }

/**
 * What each material becomes, standing on its own base (pivot at the bottom centre), about
 * [BECOMES_HEIGHT] tall. "Everything else" has none. Missing models are logged and skipped.
 */
internal suspend fun loadBecomes(pile: PileModel?): Map<Material, Entity> {
    val out = mutableMapOf<Material, Entity>()
    for (m in Material.entries) {
        val source = becomesSource(m) ?: continue
        val body: Entity? =
            if (source.startsWith("node:")) {
                pile?.cloneNode(source.removePrefix("node:"))
            } else {
                runCatching { Entity.loadSuspend(source) }
                    .onFailure { Log.e(TAG, "could not load $source", it) }
                    .getOrNull()
                    ?.also { adaptMaterials(it) }
            }
        if (body == null) continue
        val root = group("becomes_${m.name.lowercase()}")
        root.addChild(body)
        fitInside(root, body, BECOMES_HEIGHT, centre = false)
        addBits(root, m)
        out[m] = root
    }
    return out
}

/**
 * Scales [body] so its largest side is at most [size] and moves it so [root]'s origin is its visual
 * centre ([centre]) or the middle of its base.
 */
private fun fitInside(root: Entity, body: Entity, size: Float, centre: Boolean) {
    val first = body.getVisualBounds(root)
    val largest = maxOf(first.halfExtent.x, first.halfExtent.y, first.halfExtent.z) * 2f
    if (largest > size) {
        val k = size / largest
        val t = body.components[com.pico.spatial.core.ecs.TransformComponent::class.java]
        val s = t?.scaleVector ?: Vector3(1f, 1f, 1f)
        t?.setScaleVector(Vector3(s.x * k, s.y * k, s.z * k))
    }
    val b = body.getVisualBounds(root)
    val base = if (centre) b.center else Vector3(b.center.x, b.center.y - b.halfExtent.y, b.center.z)
    body.place(body.position - base)
}

// ---------------------------------------------------------------------------------------------
// Idle life: while a recycled object is on show it never stands still
// ---------------------------------------------------------------------------------------------

/**
 * Small decorative bits floating around each recycled object, like the plastic bottle's pellets:
 * scraps of paper, crumbs and leaves, flakes of aluminium, glints of glass, tufts of wool. Plastics
 * has its own pellets in the model, so it gets none.
 */
private fun bitsOf(m: Material): List<Pair<Long, Vector3>> =
    when (m) {
        Material.Paper -> listOf(0xFFF7F3EA to Vector3(0.03f, 0.003f, 0.022f), 0xFFE9DCC0 to Vector3(0.026f, 0.003f, 0.02f))
        Material.Food -> listOf(0xFF7CB342 to Vector3(0.022f, 0.006f, 0.014f), 0xFF4E342E to Vector3(0.012f, 0.012f, 0.012f))
        Material.Metal -> listOf(0xFFD5DBE2 to Vector3(0.02f, 0.003f, 0.02f), 0xFFB0BEC5 to Vector3(0.016f, 0.003f, 0.016f))
        Material.Glass -> listOf(0xFFBFEFF5 to Vector3(0.014f, 0.014f, 0.014f), 0xFFE6FAF7 to Vector3(0.01f, 0.01f, 0.01f))
        Material.Textiles -> listOf(0xFFC9A7E8 to Vector3(0.016f, 0.016f, 0.016f), 0xFFE8D2B0 to Vector3(0.012f, 0.012f, 0.012f))
        Material.Plastics, Material.Other -> emptyList()
    }

/** The ring of bits, named so the idle animation can find it. */
private const val BITS = "bits"
private const val BIT_COUNT = 8

private suspend fun addBits(root: Entity, m: Material) {
    val kinds = bitsOf(m)
    if (kinds.isEmpty()) return
    val ring = group(BITS)
    root.addChild(ring)
    val random = Random(m.ordinal * 17 + 3)
    for (i in 0 until BIT_COUNT) {
        val (c, size) = kinds[i % kinds.size]
        val glass = m == Material.Glass
        val material = if (glass) unlit(color(c, 0.75f), BlendingMode.TRANSPARENT) else pbr(color(c), roughness = if (m == Material.Metal) 0.25f else 0.7f, metallic = if (m == Material.Metal) 0.8f else 0f)
        val mesh = if (size.x == size.y) sphere(size.x / 2) else box(size.x, size.y, size.z)
        val angle = i * 360f / BIT_COUNT + random.nextFloat() * 20f
        val at = arc(angle, 0.17f + random.nextFloat() * 0.06f, 0.06f + random.nextFloat() * (BECOMES_HEIGHT - 0.04f))
        ring.addChild(part(mesh, material, Vector3(at.x, at.y, -at.z), EulerAngles(random.nextFloat() * 90f, random.nextFloat() * 360f, random.nextFloat() * 90f)))
    }
}

/**
 * Brings a recycled object to life while it is on show: it turns slowly and bobs; its bits orbit the
 * other way, each bobbing on its own beat; and its own decorative parts move — the bottle's pellets
 * float, the paper's loose sheet flutters, the sprout's leaves sway, the jumper's tag swings.
 * Closing the result stops all of it.
 */
internal fun startIdle(obj: Entity, rest: Vector3): Closeable {
    val loops = mutableListOf<Closeable>()
    loops += obj.loop { group(spin(14f), swing(rest, rest + Vector3(0f, 0.025f, 0f), 1.3f)) }
    obj.findEntity(BITS)?.let { ring ->
        loops += ring.loop { spin(9f, clockwise = true) }
        ring.getChildren().forEachIndexed { i, bit ->
            val p = bit.position
            loops += bit.loop { swing(p, p + Vector3(0f, 0.02f + (i % 3) * 0.006f, 0f), 0.7f + (i % 4) * 0.15f) }
        }
    }
    fun visit(e: Entity) {
        val name = e.getName()
        val t = e.components[TransformComponent::class.java]
        when {
            name.startsWith("plastico_pellet") && t != null -> {
                val p = t.position
                val k = (name.takeLast(2).toIntOrNull() ?: 1)
                loops += e.loop { swing(p, p + Vector3(0f, 0.018f, 0f), 0.6f + (k % 4) * 0.12f) }
            }
            (name == "papel_hoja_levantada" || name.startsWith("organico_brote_hoja") || name == "textil_etiqueta") && t != null -> {
                val r = t.eulerAngles
                val swingBy = if (name == "textil_etiqueta") 14f else 8f
                loops += e.loop { rock(r, EulerAngles(r.pitch + swingBy, r.yaw, r.roll + swingBy * 0.5f), 0.9f) }
            }
        }
        e.getChildren().forEach(::visit)
    }
    visit(obj)
    return Closeable { loops.forEach { it.close() } }
}

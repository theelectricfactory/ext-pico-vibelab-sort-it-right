package com.pico.theelectricfactory.vibelab.content

import android.content.res.AssetManager
import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.json.JSONObject
import android.util.Log
import com.pico.spatial.core.ecs.Entity
import androidx.compose.runtime.withFrameNanos
import com.pico.spatial.core.ecs.BlendShapeControllerComponent
import com.pico.spatial.core.ecs.EnvironmentLightingSettingsComponent
import com.pico.spatial.core.ecs.ModelComponent
import com.pico.spatial.core.ecs.resource.PhysicallyBasedMaterial
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.animation.SpatialAnimation
import com.pico.spatial.core.ecs.resource.AnimationResource
import com.pico.spatial.core.math.Vector3
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.sin

/*
 * The "Sort It Right" 3D title: `assets/models/SortItRight_juego.glb`, one mesh per letter, crushed
 * by morph targets (blend shapes, in order from a little crushed to the ball; 7 per letter today, any
 * number works) and moved by transforms, with one authored animation, `Idle` (looped, 6 s).
 *
 * The intro is driven from code: [play] brings the letters in one by one, each from a ball, for a
 * snappy, bouncy entrance. `Idle` is played after it, on the root and on every letter (the clips exist on
 * both, and only the letters' own drive the crush morphs). It sits inside the title panel, in the slot the panel leaves for it (see [fitTo]).
 */

internal const val TITLE_MODEL_URI = "asset://models/SortItRight_juego.glb"
private const val TITLE_MODEL_ASSET = "models/SortItRight_juego.glb"

private const val TAG = "TitleModel"

/** How long the panel gets to pop in before the first letter appears. */
private const val FIRST_LETTER_DELAY_S = 0.35f

/** How far apart the letters start: each ball pops while the one before is still settling. */
private const val LETTER_STAGGER_S = 0.2f

/** A letter's beats, in seconds from its start: the ball pops in, waits a blink, then grows. */
private const val POP_S = 0.16f
private const val GROW_AT_S = 0.2f
private const val GROW_S = 0.42f

/** When a letter's wobble has died down and it is set to rest exactly. */
private const val LETTER_DONE_S = 1.1f

/** The squash-and-stretch wobble: how hard, how fast (Hz) and how quickly it dies (s). */
private const val WOBBLE = 0.22f
private const val WOBBLE_HZ = 2.4f
private const val WOBBLE_DECAY_S = 0.22f

/** How high a letter hops as it unfolds, in the model's own meters (a letter is ~0.6 tall). */
private const val HOP = 0.12f

/**
 * The title's look, for contrast. The export gives every letter an emissive copy of its own colour
 * texture at 0.45, which lights the whole letter evenly: it lifts the shadows and flattens the colour.
 * Turned down to [TITLE_EMISSIVE], the room's light does the shaping, and [TITLE_ROOM_LIGHT] (more of
 * the room's light than the default 1.0) keeps it as bright while the metals and plastics get their
 * shading and highlights back.
 */
private const val TITLE_EMISSIVE = 0.12f
private const val TITLE_ROOM_LIGHT = 1.45f

internal class TitleModel private constructor(val root: Entity, private val model: Entity, formed: Pair<Vector3, Vector3>?) {
    /** The width of the model as loaded, in its own meters (~4 m per the export notes). */
    private val naturalWidth: Float

    init {
        // Centre the model on the formed title's centre, so placing [root] places its middle. The
        // renderer's bounds cannot be used: they take in every morph too — the balls drop below
        // and behind the letters — so the box is ~35% taller than the title and its middle too low.
        // The file's own (unmorphed) extents are exact; the renderer's are only the fallback.
        val (centre, size) =
            formed ?: model.getVisualBounds(root).let { it.center to it.halfExtent * 2f }
        naturalWidth = size.x.takeIf { it > 0.01f } ?: 4f
        model.place(Vector3(-centre.x, -centre.y, -centre.z))
    }

    /** Scales the title to [widthMeters] wide and centres it at [centre]. */
    fun fitTo(centre: Vector3, widthMeters: Float) {
        root.place(centre)
        root.setScale(widthMeters / naturalWidth)
    }

    /**
     * The intro, driven from code rather than the authored `Intro` clip so it can be properly
     * bouncy: left to right, each letter pops in as a crushed ball, then straight away
     * unfolds into its letter (walking its crush morphs back to none), squashing, stretching and
     * hopping as it goes; the next ball pops in while the one before is still wobbling. Returns
     * when the whole title is formed, with the `Idle` clips already looping.
     *
     * Runs a frame at a time, so it needs a coroutine with a frame clock (any Compose scope).
     */
    suspend fun play() {
        val letters = letters(model).sortedBy { it.position.x }.map(::Letter)
        letters.forEach { it.hide() }
        val started = withFrameNanos { it }
        val total = FIRST_LETTER_DELAY_S + (letters.size - 1).coerceAtLeast(0) * LETTER_STAGGER_S + LETTER_DONE_S
        while (true) {
            val now = withFrameNanos { it }
            val t = (now - started) / 1e9f
            letters.forEachIndexed { i, l -> l.at(t - FIRST_LETTER_DELAY_S - i * LETTER_STAGGER_S) }
            if (t >= total) break
        }
        (listOf(model) + letters.map { it.entity }).forEach { e ->
            clip(e, "Idle")?.let { e.playAnimation(it.repeat(SpatialAnimation.INFINITE)) }
        }
    }


    /** One letter of the intro, posed for any moment of its own timeline by [at]. */
    private class Letter(val entity: Entity) {
        private val transform = entity.components[TransformComponent::class.java]
        private val rest = entity.position
        private val morphs =
            entity.components[BlendShapeControllerComponent::class.java]
                ?: BlendShapeControllerComponent().also { entity.components.set(it) }
        private val count = morphs.getBlendShapeWeights().size.takeIf { it > 0 } ?: 20
        private var done = false

        fun hide() {
            // Not zero: a speck too small to see is still drawn, so its materials are ready (and
            // nothing stalls) when the letter pops.
            transform?.setScaleVector(Vector3(HIDDEN, HIDDEN, HIDDEN))
            crush(1f)
        }

        fun at(t: Float) {
            if (t < 0f || done) return
            if (t >= LETTER_DONE_S) {
                done = true
                pose(1f, 1f, 0f)
                crush(0f)
                return
            }
            if (t < GROW_AT_S) {
                // The ball pops in, overshooting, stretched tall by the speed of its arrival.
                val p = (t / POP_S).coerceAtMost(1f)
                val s = easeOutBack(p)
                val stretch = 0.25f * sin(PI.toFloat() * p)
                pose(s * (1f - 0.6f * stretch), s * (1f + stretch), 0f)
                return
            }
            // It unfolds: squashes as it pushes off, stretches as it grows, then wobbles to rest.
            val g = t - GROW_AT_S
            val p = (g / GROW_S).coerceAtMost(1f)
            crush(1f - easeOutCubic(p))
            val k = -WOBBLE * exp(-g / WOBBLE_DECAY_S) * cos(2f * PI.toFloat() * WOBBLE_HZ * g)
            pose(1f - 0.6f * k, 1f + k, HOP * sin(PI.toFloat() * p))
        }

        private fun pose(sx: Float, sy: Float, hop: Float) {
            transform?.setScaleVector(Vector3(sx, sy, sx))
            entity.place(Vector3(rest.x, rest.y + hop, rest.z))
        }

        /**
         * Sets how crushed the letter is, 1 (the ball) to 0 (the letter), by walking the authored
         * morphs in order: the last one is the ball, each one before it a little more formed, and
         * none at all is the finished letter — the same path the authored `Intro` takes.
         */
        private fun crush(amount: Float) {
            val pos = amount * count - 1f
            val weights = MutableList(count) { 0f }
            val i = floor(pos).toInt()
            val frac = pos - i
            if (i in 0 until count) weights[i] = 1f - frac
            if (i + 1 in 0 until count) weights[i + 1] = frac
            if (amount >= 1f) weights[count - 1] = 1f
            morphs.setBlendShapeWeights(weights)
        }
    }

    companion object {
        private const val HIDDEN = 1e-3f
        suspend fun load(assets: AssetManager): TitleModel? {
            val model =
                try {
                    Entity.loadSuspend(TITLE_MODEL_URI)
                } catch (e: Exception) {
                    Log.e(TAG, "could not load $TITLE_MODEL_URI", e)
                    return null
                }
            val root = group("title")
            root.addChild(model)
            punchUp(model)
            // Measured (in init) before anything is hidden, so its width and centre are the title's.
            val formed = runCatching { formedBounds(assets) }.onFailure { Log.w(TAG, "could not read the title's extents", it) }.getOrNull()
            val title = TitleModel(root, model, formed)
            // Then the letters are hidden: as exported they stand crushed, and the title is switched
            // on a few frames before its intro, which would show them like that for a moment.
            letters(model).forEach { Letter(it).hide() }
            return title
        }

        /** Gives the letters their contrast back (see [TITLE_EMISSIVE]). */
        private fun punchUp(model: Entity) {
            val glow = Color4(TITLE_EMISSIVE, TITLE_EMISSIVE, TITLE_EMISSIVE, 1f)
            fun visit(e: Entity) {
                e.components[ModelComponent::class.java]?.let { m ->
                    e.components.set(EnvironmentLightingSettingsComponent(TITLE_ROOM_LIGHT))
                    for (slot in 0 until m.materials.size) {
                        val material = m.materials[slot] as? PhysicallyBasedMaterial ?: continue
                        material.setEmissiveColor(glow)
                        m.materials[slot] = material
                    }
                }
                e.getChildren().forEach(::visit)
            }
            visit(model)
        }

        /**
         * The formed title's box (centre, size), from the .glb's own data: each mesh's unmorphed
         * POSITION extents, moved and scaled by its node. Only the file's JSON chunk is read.
         */
        private fun formedBounds(assets: AssetManager): Pair<Vector3, Vector3>? {
            val json =
                assets.open(TITLE_MODEL_ASSET).use { input ->
                    val header = ByteArray(20)
                    if (input.read(header) != 20) return null
                    val length = ByteBuffer.wrap(header, 12, 4).order(ByteOrder.LITTLE_ENDIAN).int
                    val chunk = ByteArray(length)
                    var read = 0
                    while (read < length) {
                        val n = input.read(chunk, read, length - read)
                        if (n < 0) return null
                        read += n
                    }
                    JSONObject(String(chunk, Charsets.UTF_8))
                }
            val nodes = json.getJSONArray("nodes")
            val meshes = json.getJSONArray("meshes")
            val accessors = json.getJSONArray("accessors")
            val lo = FloatArray(3) { Float.MAX_VALUE }
            val hi = FloatArray(3) { -Float.MAX_VALUE }
            for (i in 0 until nodes.length()) {
                val node = nodes.getJSONObject(i)
                if (!node.has("mesh")) continue
                val t = node.optJSONArray("translation")
                val s = node.optJSONArray("scale")
                val prims = meshes.getJSONObject(node.getInt("mesh")).getJSONArray("primitives")
                for (p in 0 until prims.length()) {
                    val acc = accessors.getJSONObject(prims.getJSONObject(p).getJSONObject("attributes").getInt("POSITION"))
                    val mn = acc.getJSONArray("min")
                    val mx = acc.getJSONArray("max")
                    for (k in 0 until 3) {
                        val off = t?.getDouble(k)?.toFloat() ?: 0f
                        val sc = s?.getDouble(k)?.toFloat() ?: 1f
                        lo[k] = minOf(lo[k], off + mn.getDouble(k).toFloat() * sc)
                        hi[k] = maxOf(hi[k], off + mx.getDouble(k).toFloat() * sc)
                    }
                }
            }
            if (lo[0] > hi[0]) return null
            return Vector3((lo[0] + hi[0]) / 2, (lo[1] + hi[1]) / 2, (lo[2] + hi[2]) / 2) to
                Vector3(hi[0] - lo[0], hi[1] - lo[1], hi[2] - lo[2])
        }

        private fun clip(e: Entity, name: String): AnimationResource? =
            runCatching { e.getAnimationResources() }.getOrNull()?.firstOrNull { it.getName().contains(name, ignoreCase = true) }

        private fun easeOutBack(x: Float): Float {
            val c1 = 1.9f
            val c3 = c1 + 1f
            return 1f + c3 * (x - 1f).pow(3) + c1 * (x - 1f).pow(2)
        }

        private fun easeOutCubic(x: Float): Float = 1f - (1f - x).pow(3)

        /** The letter entities (`Letra_*`), wherever they sit under the model. */
        private fun letters(model: Entity): List<Entity> {
            val out = mutableListOf<Entity>()
            fun visit(e: Entity) {
                if (e.getName().startsWith("Letra_")) out += e
                e.getChildren().forEach(::visit)
            }
            visit(model)
            return out
        }
    }
}

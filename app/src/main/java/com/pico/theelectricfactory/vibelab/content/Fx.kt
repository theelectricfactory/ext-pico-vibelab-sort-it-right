package com.pico.theelectricfactory.vibelab.content

import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.ModelComponent
import com.pico.spatial.core.ecs.animation.EaseType
import com.pico.spatial.core.ecs.resource.Material
import com.pico.spatial.core.ecs.resource.MeshModel
import com.pico.spatial.core.ecs.resource.MeshResource
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.EulerAngles
import com.pico.spatial.core.math.Vector3
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/*
 * The scene's effects, all built in code: the burst of stars when an item lands in the right bin, a
 * puff of grey when it is the wrong one, and the confetti of a passed level.
 *
 * The SDK's ParticleComponent can only come from a Spatial Editor scene — it cannot be created at
 * runtime — so these are small entities moved by tweens instead.
 * The meshes are made once and shared; the materials are cached per colour.
 */
internal class Fx(private val scope: CoroutineScope) {
    private val starMesh = MeshResource.createWithMeshModel(star(0.025f), name = "fx_star").apply { toGlobal() }
    private val puffMesh = sphere(0.025f)
    /** A GlowOrb's ball: the light fades out well inside its edge, so it reads smaller than it is. */
    private val orbMesh = sphere(0.022f)
    private val flashMesh = sphere(0.14f)
    private val confettiMesh = box(0.022f, 0.012f, 0.002f)
    private val materials = mutableMapOf<List<Float>, Material>()

    /** Cached by the colour's value: a fresh Color4 per call must not mean a fresh material. */
    private fun solid(c: Color4) = materials.getOrPut(listOf(c.red, c.green, c.blue, c.alpha)) { unlit(c) }

    /**
     * A burst of light in [colors] out of [at], in [parent]'s coordinates: a soft flash where it
     * starts, then motes that rise, twinkle and go. With the shaders loaded the motes are GlowOrbs —
     * balls of light with no hard edge, mixed with a few crisp stars for sparkle; without them, stars.
     */
    fun sparkle(parent: Entity, at: Vector3, colors: List<Color4>, count: Int = 22) {
        val glow = Shaders.orb(colors.first()) != null
        if (glow) flash(parent, at, colors.first())
        repeat(count) { i ->
            val color = colors[i % colors.size]
            val orb = if (glow && i % 3 != 0) Shaders.orb(color) else null
            val piece = if (orb != null) piece(orbMesh, orb) else piece(starMesh, solid(color))
            parent.addChild(piece)
            val out = at + randomDirection() * (0.12f + Random.nextFloat() * 0.18f) + Vector3(0f, 0.1f, 0f)
            val end = out + Vector3(0f, 0.08f + Random.nextFloat() * 0.12f, 0f)
            val life = 0.9f + Random.nextFloat() * 0.6f
            val delay = Random.nextFloat() * 0.2f
            val size = 0.8f + Random.nextFloat() * 0.9f
            val roll = Random.nextFloat() * 90f
            scope.launch {
                try {
                    piece.animate(delay + life) {
                        group(
                            sequence(
                                position(out, life * 0.4f, EaseType.EASE_OUT_CUBIC, from = at, delay = delay),
                                position(end, life * 0.6f, EaseType.EASE_INOUT),
                            ),
                            sequence(
                                scale(size, 0.15f, EaseType.EASE_OUT_CUBIC, from = 0f, delay = delay),
                                scale(size * 0.6f, (life - 0.15f) / 2, EaseType.EASE_INOUT),
                                scale(0f, (life - 0.15f) / 2, EaseType.EASE_IN),
                            ),
                            turn(EulerAngles(roll = roll), EulerAngles(roll = roll + 170f), life, EaseType.EASE_OUT, delay = delay),
                        )
                    }
                } finally {
                    piece.removeFromParent()
                }
            }
        }
    }

    /** A soft bloom of light at [at] that swells and fades in a third of a second. */
    private fun flash(parent: Entity, at: Vector3, color: Color4) {
        val material = Shaders.orb(color, intensity = 2.2f, softness = 3f) ?: return
        val piece = piece(flashMesh, material)
        piece.place(at)
        parent.addChild(piece)
        scope.launch {
            try {
                piece.animate(0.4f) {
                    sequence(scale(1f, 0.12f, EaseType.EASE_OUT_CUBIC, from = 0.2f), scale(0f, 0.28f, EaseType.EASE_IN))
                }
            } finally {
                piece.removeFromParent()
            }
        }
    }

    /** A small grey puff over [at]: the wrong bin. */
    fun puff(parent: Entity, at: Vector3) {
        val grey = solid(Color4(0.72f, 0.76f, 0.78f, 1f))
        repeat(8) {
            val piece = piece(puffMesh, grey)
            parent.addChild(piece)
            val out = at + randomDirection() * 0.1f + Vector3(0f, 0.08f, 0f)
            scope.launch {
                try {
                    piece.animate(0.7f) {
                        group(
                            position(out, 0.7f, EaseType.EASE_OUT_CUBIC, from = at),
                            sequence(scale(1.4f, 0.2f, EaseType.EASE_OUT, from = 0f), scale(0f, 0.5f, EaseType.EASE_IN)),
                        )
                    }
                } finally {
                    piece.removeFromParent()
                }
            }
        }
    }

    /** Confetti falling over [centre], [halfWidth] each side, in [colors]. */
    fun confetti(parent: Entity, centre: Vector3, halfWidth: Float, colors: List<Color4>, count: Int = 70) {
        repeat(count) { i ->
            scope.launch {
                delay((Random.nextFloat() * 1000).toLong())
                val x = centre.x + (Random.nextFloat() * 2 - 1) * halfWidth
                val z = centre.z + (Random.nextFloat() * 2 - 1) * 0.25f
                val from = Vector3(x, centre.y + 0.5f + Random.nextFloat() * 0.3f, z)
                val to = Vector3(x + (Random.nextFloat() - 0.5f) * 0.15f, 0.05f, z)
                val seconds = 2.4f + Random.nextFloat() * 1.2f
                val spin = EulerAngles(Random.nextFloat() * 360f, Random.nextFloat() * 360f, Random.nextFloat() * 360f)
                val spun = EulerAngles(spin.pitch + 170f, spin.yaw + 120f, spin.roll + 150f)
                val piece = piece(confettiMesh, solid(colors[i % colors.size]))
                piece.place(from)
                parent.addChild(piece)
                try {
                    piece.animate(seconds) {
                        group(
                            position(to, seconds, EaseType.LINEAR, from = from),
                            turn(spin, spun, seconds),
                            sequence(scale(1f, 0.15f, EaseType.EASE_OUT, from = 0f), scale(1f, seconds - 0.45f), scale(0f, 0.3f, EaseType.EASE_IN)),
                        )
                    }
                } finally {
                    piece.removeFromParent()
                }
            }
        }
    }

    private fun piece(mesh: MeshResource, material: Material): Entity =
        Entity().apply {
            components.set(ModelComponent(mesh, material))
            setScale(0f)
        }
}

/** A four-pointed star, drawn twice (facing forward and sideways) so it reads from any angle. */
private fun star(radius: Float): MeshModel {
    val waist = radius * 0.22f
    val positions = mutableListOf<Vector3>()
    val normals = mutableListOf<Vector3>()
    val indices = mutableListOf<Int>()
    listOf(Vector3(0f, 0f, 1f), Vector3(1f, 0f, 0f)).forEach { normal ->
        val centre = positions.size
        positions += Vector3(0f, 0f, 0f)
        normals += normal
        for (i in 0 until 8) {
            val angle = i * PI.toFloat() / 4
            val r = if (i % 2 == 0) radius else waist
            val across = r * cos(angle)
            val up = r * sin(angle)
            positions += if (normal.z != 0f) Vector3(across, up, 0f) else Vector3(0f, up, across)
            normals += normal
        }
        for (i in 0 until 8) indices += listOf(centre, centre + 1 + i, centre + 1 + (i + 1) % 8)
    }
    return MeshModel(positions = positions, triangleIndices = indices, normals = normals)
}

private fun randomDirection(): Vector3 {
    val y = Random.nextFloat() * 2 - 1
    val angle = Random.nextFloat() * 2 * PI.toFloat()
    val ring = kotlin.math.sqrt(1 - y * y)
    return Vector3(ring * cos(angle), y, ring * sin(angle))
}

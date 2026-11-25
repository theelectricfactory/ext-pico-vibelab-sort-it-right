package com.pico.theelectricfactory.vibelab.content

import com.pico.spatial.core.ecs.CollisionComponent
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.HoverEffectComponent
import com.pico.spatial.core.ecs.InteractableComponent
import com.pico.spatial.core.ecs.ModelComponent
import com.pico.spatial.core.ecs.OpacityControllerComponent
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.resource.BlendingMode
import com.pico.spatial.core.ecs.resource.Material
import com.pico.spatial.core.ecs.resource.MaterialCullingMode
import com.pico.spatial.core.ecs.resource.MeshResource
import com.pico.spatial.core.ecs.resource.PhysicallyBasedMaterial
import com.pico.spatial.core.ecs.resource.PhysicsMaterialResource
import com.pico.spatial.core.ecs.resource.ShapeResource
import com.pico.spatial.core.ecs.resource.UnlitMaterial
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.EulerAngles
import com.pico.spatial.core.math.Vector3
import kotlin.math.atan2
import kotlinx.coroutines.yield

/*
 * The building blocks of the code-built 3D (effects, shadows, the sky): primitive meshes, cached
 * flat-colour materials and the helpers that place entities in the room.
 */

/** 0xAARRGGBB to the SDK's colour. */
internal fun color(argb: Long, alpha: Float? = null): Color4 =
    Color4(
        ((argb shr 16) and 0xFF) / 255f,
        ((argb shr 8) and 0xFF) / 255f,
        (argb and 0xFF) / 255f,
        alpha ?: (((argb shr 24) and 0xFF) / 255f),
    )

internal fun androidx.compose.ui.graphics.Color.toColor4(alpha: Float = this.alpha): Color4 = Color4(red, green, blue, alpha)

/**
 * A lit, slightly soft plastic-looking surface. [opacity] below 1 makes it see-through, for glass.
 *
 * Cached: creating a material costs real time on the device, and the scene asks for the same few
 * colours hundreds of times. Shared materials are never changed after creation.
 */
internal fun pbr(c: Color4, roughness: Float = 0.55f, metallic: Float = 0f, opacity: Float = 1f): Material =
    PBR_CACHE.getOrPut(listOf(c.red, c.green, c.blue, c.alpha, roughness, metallic, opacity)) {
        PhysicallyBasedMaterial.create(if (opacity < 1f) BlendingMode.TRANSPARENT else BlendingMode.OPAQUE).apply {
            setBaseColor(c)
            setRoughness(roughness)
            setMetallic(metallic)
            if (opacity < 1f) setOpacity(opacity)
            // Shared by many entities: global, or the first entity to go releases it for all.
            toGlobal()
        }
    }

private val PBR_CACHE = mutableMapOf<List<Float>, Material>()

/** Flat, unshaded colour; [BlendingMode.ADD] reads as light rather than paint. */
internal fun unlit(c: Color4, blending: BlendingMode = BlendingMode.OPAQUE): Material =
    UnlitMaterial.create(blending).apply {
        setBaseColor(c)
        setCullingMode(MaterialCullingMode.NONE)
        // Shared by many entities (sparkles, glows): global, or the first one to go releases it.
        toGlobal()
    }

/**
 * One mesh with one material, placed at [at] inside its parent.
 *
 * It suspends after each piece: creating a mesh or a material the first time takes a while (up to a
 * second), and building the whole room in one go on the main thread froze the app
 * long enough for the system to kill it. Yielding lets frames and input through between pieces.
 */
internal suspend fun part(
    mesh: MeshResource,
    material: Material,
    at: Vector3 = Vector3(0f, 0f, 0f),
    turn: EulerAngles? = null,
    scale: Vector3? = null,
): Entity =
    Entity().apply {
        components.set(ModelComponent(mesh, material))
        place(at)
        turn?.let { components[TransformComponent::class.java]?.setEulerAngles(it) }
        scale?.let { components[TransformComponent::class.java]?.setScaleVector(it) }
    }.also { yield() }

/*
 * Meshes, cached by their dimensions and made global: a resource belongs to the entity that uses it
 * unless it is global, so without that the first entity removed closes the mesh for every other one
 * (the crash "can't construct ModelComponent with a closed MeshResource"). Generating one is not free, and a box with rounded corners is
 * expensive — about a second each — so [round] is kept for the few big pieces that
 * show it (the bins); everything small is a sharp box.
 */
private val MESH_CACHE = mutableMapOf<List<Any>, MeshResource>()

internal fun box(w: Float, h: Float, d: Float, round: Float = 0f): MeshResource =
    MESH_CACHE.getOrPut(listOf("box", w, h, d, round)) { MeshResource.createBox(Vector3(w, h, d), round).apply { toGlobal() } }

internal fun cylinder(radius: Float, height: Float): MeshResource =
    MESH_CACHE.getOrPut(listOf("cylinder", radius, height)) { MeshResource.createCylinder(height, radius).apply { toGlobal() } }

internal fun sphere(radius: Float): MeshResource =
    MESH_CACHE.getOrPut(listOf("sphere", radius)) { MeshResource.createSphere(radius).apply { toGlobal() } }

/** An empty entity named [name], to group parts under. */
internal fun group(name: String, at: Vector3 = Vector3(0f, 0f, 0f)): Entity =
    Entity().apply {
        setName(name)
        place(at)
    }

/**
 * Makes this entity a target for taps and drags: a box collider [size] big, centred on it, and the
 * system's hover highlight. Gestures report the entity that owns the collider, so it goes on the
 * named root of a prop.
 */
internal fun Entity.makeInteractive(size: Vector3) {
    components.set(CollisionComponent(collisionShape = listOf(ShapeResource.createBox(size)), physicsMaterial = PhysicsMaterialResource()))
    components.set(InteractableComponent())
    components.set(HoverEffectComponent())
}

internal fun Entity.setInteractive(on: Boolean) {
    if (on) components.set(InteractableComponent()) else components.remove(InteractableComponent::class.java)
}

internal fun Entity.withOpacity(value: Float = 1f): Entity = apply { components.set(OpacityControllerComponent(value)) }

internal val Entity.position: Vector3
    get() = components[TransformComponent::class.java]?.position ?: Vector3(0f, 0f, 0f)

/** Turns this entity about the vertical axis so its front (+Z) faces the player at the origin. */
internal fun Entity.faceOrigin(from: Vector3 = position, pitch: Float = 0f) {
    val yaw = Math.toDegrees(atan2(-from.x, -from.z).toDouble()).toFloat()
    components[TransformComponent::class.java]?.setEulerAngles(EulerAngles(pitch = pitch, yaw = yaw, roll = 0f))
}

/** A point on the floor-level arc around the player: [degrees] from straight ahead, [radius] out. */
internal fun arc(degrees: Float, radius: Float, y: Float = 0f): Vector3 {
    val r = Math.toRadians(degrees.toDouble())
    return Vector3((radius * kotlin.math.sin(r)).toFloat(), y, (-radius * kotlin.math.cos(r)).toFloat())
}

package com.pico.theelectricfactory.vibelab.content

import android.util.Log
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.ModelComponent
import com.pico.spatial.core.ecs.resource.AssetBundle
import com.pico.spatial.core.ecs.resource.Material
import com.pico.spatial.core.ecs.resource.MeshResource
import com.pico.spatial.core.ecs.resource.ShaderGraphMaterial
import com.pico.spatial.core.math.Color3
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.Vector3

/*
 * The app's ShaderGraph materials, packed by the Spatial Editor into `assets/fx/Fx.bundle` (scene
 * `Hi`, one host entity per material). Each is a node graph that runs on the GPU; the app only sets a parameter
 * when something changes — how much a rim glows — never anything per frame.
 *
 *   GlowOrb        unlit, additive: a soft ball of light, bright in the middle and fading to nothing
 *                  at the edge from any angle (inverted fresnel). The sparkles are made of these.
 *   RimShell       unlit, additive: light along the silhouette (fresnel). Worn as a thin shell over a
 *                  model, so the model keeps its own textures: the held item's and the hovered bin's glow.
 *   ContactShadow  unlit, transparent: a round, soft-edged shadow, for things standing on the floor.
 *   SkyGradient    unlit: the optional immersive sky, a seamless vertical gradient in the palette.
 *
 * If the bundle cannot load, every getter returns null and callers keep their plain look.
 */
internal object Shaders {
    private const val TAG = "Shaders"
    private const val BUNDLE_URI = "asset://fx/Fx.bundle"
    private const val ORB = "Scenes/Hi/Root/Orb/DefaultMaterial"
    private const val RIM = "Scenes/Hi/Root/Rim/DefaultMaterial"
    private const val SHADOW = "Scenes/Hi/Root/Shadow/DefaultMaterial"
    private const val SKY = "Scenes/Hi/Root/Sky/DefaultMaterial"

    /** Kept for the app's lifetime: closing the bundle would free the materials it lent out. */
    private var bundle: AssetBundle? = null
    private var failed = false

    private val orbs = mutableMapOf<List<Float>, Material>()
    private var shadow: Material? = null

    /** Loads a fresh copy of the material at [key], or null. */
    @Synchronized
    private fun load(key: String): ShaderGraphMaterial? {
        if (failed) return null
        return runCatching {
            val b = bundle ?: AssetBundle.load(BUNDLE_URI).also { bundle = it }
            ShaderGraphMaterial.loadFromAssetBundle(b, key)
        }.onFailure {
            Log.e(TAG, "could not load $key from $BUNDLE_URI", it)
            failed = true
        }.getOrNull()
    }

    /**
     * Loads the bundle and compiles each shader once, ahead of need. Off the main thread: the first
     * copy of each shader costs about a second (it is compiled), every later copy a millisecond or two.
     * The stage calls it at launch, while the title model loads, so nothing on screen ever waits.
     */
    @Synchronized
    fun warmUp() {
        contactShadow()
        orb(Color4(1f, 0.96f, 0.8f, 1f))
        rim(Color4(1f, 1f, 1f, 1f))?.close()
        sky()?.close()
    }

    /** A soft ball of light in [color]; shared per colour, never changed after it is made. */
    @Synchronized
    fun orb(color: Color4, intensity: Float = 1.6f, softness: Float = 2.2f): Material? =
        orbs[listOf(color.red, color.green, color.blue, intensity, softness)] ?: load(ORB)?.also { m ->
            m.set("Color", color)
            m.set("Intensity", intensity)
            m.set("Softness", softness)
            m.toGlobal()
            orbs[listOf(color.red, color.green, color.blue, intensity, softness)] = m
        }

    /** The floor shadow; one material shared by every shadow (they differ only in size). */
    @Synchronized
    fun contactShadow(): Material? =
        shadow ?: load(SHADOW)?.also { m ->
            m.set("Darkness", 0.5f)
            m.set("Falloff", 1.8f)
            m.toGlobal()
            shadow = m
        }

    /** The immersive sky's material (see Sky). */
    @Synchronized
    fun sky(): ShaderGraphMaterial? = load(SKY)?.also { it.toGlobal() }

    /** A rim material of its own, for one thing whose glow is driven on its own. */
    @Synchronized
    fun rim(color: Color4, power: Float = 2.2f): ShaderGraphMaterial? =
        load(RIM)?.also { m ->
            m.set("Color", color)
            m.set("Power", power)
            m.set("Intensity", 0f)
            m.toGlobal()
        }
}

internal fun ShaderGraphMaterial.set(name: String, value: Float) {
    runCatching { setParameter(name, value) }.onFailure { Log.w("Shaders", "set $name=$value failed: ${it.message}") }
}

internal fun ShaderGraphMaterial.set(name: String, value: Color4) {
    runCatching { setParameter(name, Color3(value.red, value.green, value.blue)) }.onFailure { Log.w("Shaders", "set $name failed: ${it.message}") }
}

/**
 * Covers every mesh under [root] with a shell of [material], [grow] times its size about the mesh's
 * own origin, so the light sits just outside the surface. The shells are children of the meshes,
 * so they follow every move, turn and bounce. Returns them, to switch on and off.
 */
internal fun addShell(root: Entity, material: Material, grow: Float = 1.025f): List<Entity> {
    val shells = mutableListOf<Entity>()
    fun visit(e: Entity) {
        val children = e.getChildren().toList()
        e.components[ModelComponent::class.java]?.let { model ->
            val mesh: MeshResource = model.mesh ?: return@let
            // The mesh is now drawn by two entities: global, or the first one to go would close it.
            runCatching { mesh.toGlobal() }
            val shell = Entity().apply {
                setName("shell")
                components.set(ModelComponent(mesh, Array(model.materials.size.coerceAtLeast(1)) { material }))
                setScale(grow)
            }
            e.addChild(shell)
            shells += shell
        }
        children.forEach(::visit)
    }
    visit(root)
    return shells
}

/** A round, soft shadow [diameter] wide, lying on the floor under its parent; null without shaders. */
internal fun contactShadow(diameter: Float, at: Vector3 = Vector3(0f, 0.003f, 0f)): Entity? {
    val material = Shaders.contactShadow() ?: return null
    return Entity().apply {
        setName("contact_shadow")
        components.set(ModelComponent(shadowPlane(), material))
        place(at)
        setScale(diameter)
    }
}

/** A 1 m square on the floor plane, made once. */
private var plane: MeshResource? = null

private fun shadowPlane(): MeshResource =
    plane ?: MeshResource.createPlane(1f, 1f, 0f).apply { toGlobal() }.also { plane = it }

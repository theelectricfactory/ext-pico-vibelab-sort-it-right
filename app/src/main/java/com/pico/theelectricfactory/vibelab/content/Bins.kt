package com.pico.theelectricfactory.vibelab.content

import android.util.Log
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.ModelComponent
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.resource.BlendingMode
import com.pico.spatial.core.ecs.resource.PhysicallyBasedMaterial
import com.pico.spatial.core.ecs.resource.ShaderGraphMaterial
import com.pico.spatial.core.ecs.resource.TextureResource
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.EulerAngles
import com.pico.spatial.core.math.Vector3
import com.pico.theelectricfactory.vibelab.game.Material
import androidx.compose.runtime.withFrameNanos
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.yield

/*
 * The bins of Sort it and Reuse it: the delivered `assets/models/PilaBasura_Contenedor.glb`, one copy
 * per material.
 *
 * The model is a body (`Contenedor`) with a label plane in front (`Contenedor_etiqueta`) and a lid on
 * top (`Contenedor_tapa`). Each copy gets its material's colour on the body, the darker one on the
 * lid, and its own label — the PNGs in `assets/textures/`, white artwork on transparency — all as
 * materials made here, so no two bins share one.
 *
 * The lid's pivot is its centre, so at load it is moved under a hinge along its back edge, which is
 * what opens it. Sort it's bins have no lid (the hinge is hidden); Reuse it shows it shut, then opens
 * it. [BinProp.inside] is where what the material becomes waits to rise.
 */

internal const val BIN_MODEL_URI = "asset://models/PilaBasura_Contenedor.glb"

/** The model is 31 × 34 cm; scaled up a little so it reads at a metre and a half. */
internal const val BIN_SCALE = 1.25f
internal const val BIN_WIDTH = 0.314f * BIN_SCALE
internal const val BIN_HEIGHT = 0.343f * BIN_SCALE

/** How far the lid swings open, in degrees about its hinge. */
internal const val LID_OPEN = -110f

private const val TAG = "Bins"

/** The model's lid node, and the name part that marks its label plane. */
private const val LID_NODE = "Contenedor_tapa"
private const val LABEL = "etiqueta"

/** The label texture of each material, in `assets/textures/`. */
private fun Material.labelTexture(): String =
    "textures/etiqueta_" +
        when (this) {
            Material.Paper -> "papel"
            Material.Plastics -> "plastico"
            Material.Glass -> "vidrio"
            Material.Metal -> "metal"
            Material.Food -> "organico"
            Material.Textiles -> "textil"
            Material.Other -> "residuos"
        } + ".png"

/**
 * One bin. [root] stands on the floor with its front (+Z) toward the player. [hinge] carries the lid and turns about the back edge; [inside] is where the
 * material's recycled object sits until it rises; [hit] is the tap target, used only in Reuse it.
 */
internal class BinProp(
    val material: Material,
    val root: Entity,
    /** The model's copy, whose colour [setHover] swaps. */
    val body: Entity,
    val hinge: Entity,
    val inside: Entity,
    val hit: Entity,
) {
    /** The hover shade on show now (see [setHover]). */
    internal var shadeShown = 0

    /**
     * The hover light: a RimShell in the bin's own colour over the whole bin, its own material so
     * each bin's glow is driven alone. Empty without shaders, and the bin whitens instead.
     */
    internal var glow: List<Entity> = emptyList()
    internal var glowMaterial: ShaderGraphMaterial? = null
    internal var glowShown = -1f
}

/** Loads the bin model once and makes the seven bins from it; null (and a log) if it cannot load. */
internal suspend fun loadBins(): Map<Material, BinProp>? {
    val template =
        try {
            Entity.loadSuspend(BIN_MODEL_URI)
        } catch (e: Exception) {
            Log.e(TAG, "could not load $BIN_MODEL_URI", e)
            return null
        }
    val bins = mutableMapOf<Material, BinProp>()
    for (m in Material.entries) {
        val body = template.clone(Entity.CloneOptions(recursive = true, shouldShareMaterialInstance = true)) ?: continue
        body.enabled = true
        body.components[TransformComponent::class.java]?.setScaleVector(Vector3(BIN_SCALE, BIN_SCALE, BIN_SCALE))
        paint(body, m)
        yield()

        val name = m.name.lowercase()
        val root = group("bin_$name").withOpacity()
        root.addChild(body)

        val look = m.look

        // The model's lid, moved under a hinge on its back edge (both in the body's own units).
        val hinge = group("bin_${name}_lid")
        body.findEntity(LID_NODE)?.let { lid ->
            val at = lid.position
            val back = lid.getVisualBounds(lid).let { it.center.z - it.halfExtent.z }
            hinge.place(Vector3(at.x, at.y, at.z + back))
            lid.removeFromParent()
            hinge.addChild(lid)
            lid.place(Vector3(0f, 0f, -back))
        } ?: Log.w(TAG, "no '$LID_NODE' node in $BIN_MODEL_URI; the bins open without a lid")
        hinge.enabled = false
        body.addChild(hinge)

        val inside = group("bin_${name}_inside", Vector3(0f, BIN_HEIGHT * 0.3f, 0f))
        root.addChild(inside)

        val hit = group("bin_${name}_hit", Vector3(0f, BIN_HEIGHT / 2, 0f))
        hit.makeInteractive(Vector3(BIN_WIDTH * 1.1f, BIN_HEIGHT + 0.1f, BIN_WIDTH * 1.1f))
        hit.setInteractive(false)
        root.addChild(hit)

        // A soft shadow where it stands, so it sits on the real floor rather than floating over it.
        contactShadow(BIN_WIDTH * 1.9f)?.let(root::addChild)

        root.enabled = false
        bins[m] = BinProp(m, root, body, hinge, inside, hit).also { bin ->
            Shaders.rim(lerp(look.base, Color.White, 0.35f).toColor4(), power = 1.8f)?.let { material ->
                bin.glowMaterial = material
                bin.glow = addShell(body, material, grow = 1.03f).onEach { it.enabled = false }
            }
        }
        yield()
    }
    return bins
}

/** The body takes the material's colour; the label plane takes the material's label. */
private fun paint(body: Entity, m: Material) {
    val label =
        runCatching {
            PhysicallyBasedMaterial.create(BlendingMode.TRANSPARENT).apply {
                setBaseColorTexture(TextureResource.load(m.labelTexture()))
                setBaseColor(Color4(1f, 1f, 1f, 1f))
                setRoughness(0.45f)
                toGlobal()
            }
        }.onFailure { Log.w(TAG, "label ${m.labelTexture()} not loaded", it) }.getOrNull()
    fun visit(e: Entity) {
        e.components[ModelComponent::class.java]?.let { model ->
            val name = e.getName()
            for (slot in 0 until model.materials.size) {
                model.materials[slot] =
                    when {
                        name.contains(LABEL, ignoreCase = true) -> label ?: model.materials[slot]
                        name == LID_NODE -> m.lidMaterial(0f)
                        else -> m.bodyMaterial(0f)
                    }
            }
        }
        e.getChildren().forEach(::visit)
    }
    visit(body)
}

/** How far toward white a hovered bin goes, and how much it grows. */
private const val HOVER_WHITE = 0.5f
private const val HOVER_SCALE = 1.06f

/** With the shaders: how bright the hover rim gets, and how much of the whitening is kept. */
private const val HOVER_GLOW = 1.6f
private const val GLOW_WHITE = 0.35f

/** One breath of Reuse it's invitation, in seconds, and how far it settles between breaths (0–1). */
private const val INVITE_PERIOD = 1.4f
private const val INVITE_LOW = 0.25f

/** How many shades a breath steps through: the colours are cached materials, so a few do. */
private const val HOVER_SHADES = 12

/**
 * Reuse it's invitation to tap: the hover state, breathing — the whole bin, lid and all, goes whiter
 * and swells, then settles back, over and over. Runs a frame at a time in [scope] (it needs a frame
 * clock, as any Compose scope has); closing it stops it and puts the bin back as it was.
 */
internal fun BinProp.invite(scope: CoroutineScope, delaySeconds: Float): java.io.Closeable {
    val job =
        scope.launch {
            val start = withFrameNanos { it }
            while (isActive) {
                withFrameNanos { now ->
                    val t = (now - start) / 1e9f - delaySeconds
                    val wave = if (t < 0f) 0f else (1f - cos(2f * PI.toFloat() * t / INVITE_PERIOD)) / 2f
                    setHover(INVITE_LOW + (1f - INVITE_LOW) * wave)
                }
            }
        }
    return java.io.Closeable {
        job.cancel()
        setHover(0f)
    }
}

private fun Material.bodyMaterial(amount: Float) =
    pbr(lerp(look.base, Color.White, HOVER_WHITE * amount).toColor4(), roughness = 0.42f)

private fun Material.lidMaterial(amount: Float) =
    pbr(lerp(look.lip, Color.White, HOVER_WHITE * amount).toColor4(), roughness = 0.4f)

/**
 * The hover state of a drop target: the whole body goes whiter and the bin a touch bigger. Its label
 * keeps its own material.
 */
internal fun BinProp.setHover(on: Boolean) = setHover(if (on) 1f else 0f)

/**
 * The hover state at [amount], 0 (none) to 1 (full): body and lid go that far toward white, and the
 * bin grows that much of [HOVER_SCALE]. The colour steps through [HOVER_SHADES] shades and is only
 * swapped when the shade changes; the size follows smoothly.
 */
internal fun BinProp.setHover(amount: Float) {
    val glowing = glowMaterial != null
    glowMaterial?.let { m ->
        val level = amount.coerceIn(0f, 1f)
        if (kotlin.math.abs(level - glowShown) > 0.01f) {
            glowShown = level
            m.set("Intensity", level * HOVER_GLOW)
            glow.forEach { it.enabled = level > 0.01f }
        }
    }
    // With the glow, the body only lightens a little; without it, the whitening is the whole cue.
    val shade = (amount.coerceIn(0f, 1f) * (if (glowing) GLOW_WHITE else 1f) * HOVER_SHADES).roundToInt()
    if (shade != shadeShown) {
        shadeShown = shade
        val a = shade / HOVER_SHADES.toFloat()
        val coat = material.bodyMaterial(a)
        val lidCoat = material.lidMaterial(a)
        fun visit(e: Entity) {
            val name = e.getName()
            // The glow's shells keep their own material.
            if (name == "shell") return
            if (!name.contains(LABEL, ignoreCase = true)) {
                val paint = if (name == LID_NODE) lidCoat else coat
                e.components[ModelComponent::class.java]?.let { model -> for (slot in 0 until model.materials.size) model.materials[slot] = paint }
            }
            e.getChildren().forEach(::visit)
        }
        visit(body)
    }
    body.components[TransformComponent::class.java]?.setScaleVector(Vector3(1f, 1f, 1f) * (BIN_SCALE * (1f + (HOVER_SCALE - 1f) * amount)))
}

/** Sets the lid's angle about its hinge: 0 closed, [LID_OPEN] open. */
internal fun BinProp.setLid(degrees: Float) {
    hinge.components[TransformComponent::class.java]?.setEulerAngles(EulerAngles(pitch = degrees, yaw = 0f, roll = 0f))
}

package com.pico.theelectricfactory.vibelab.content

import androidx.compose.runtime.withFrameNanos
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.math.EulerAngles
import com.pico.spatial.core.math.Vector3
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.sqrt

/*
 * Reuse it's magic hop, 1.9 s: the bin crouches (squash), jumps and drifts back a little while
 * tipping its face up toward the player, sways and trembles in the air, falls, squashes on landing
 * and bounces until it is back in its own pose.
 *
 * Split over two transforms so the deformation always sits on the floor:
 * - the bin's root carries the jump, the drift back, the tip and the sway (its pivot is its base);
 * - the model node ([BinProp.body]) carries only the squash and stretch, from its base.
 * The lid flips up on the landing and slaps shut.
 *
 * Driven a frame at a time from code, so it needs a frame clock (any Compose scope has one). The
 * rest poses are captured once and put back in a `finally`, so a cancelled hop never leaves a bin
 * crooked.
 */

internal const val HOP_SECONDS = 1.9f

// The phases, in seconds from the start.
private const val CROUCH_END = 0.28f
private const val LAUNCH_END = 0.62f
private const val HANG_END = 1.16f
private const val FALL_END = 1.4f

/** How high the bin jumps, how far it drifts back, and how far it tips its face up (metres, degrees). */
private const val JUMP = 0.2f
private const val DRIFT_BACK = 0.08f
private const val TIP_UP = 12f

/** The sway in the air (degrees, cycles a second), and the tremble on top of it. */
private const val SWAY = 8f
private const val SWAY_HZ = 2.6f
private const val TREMBLE = 1.6f
private const val TREMBLE_HZ = 19f

/** The squash at the crouch and the landing, and the stretch on the way up and down (fraction). */
private const val CROUCH = 0.2f
private const val STRETCH = 0.16f
private const val LANDING = 0.26f

/** The landing's bounce: how fast it dies and how fast it swings, and the little rebound (metres). */
private const val BOUNCE_DECAY = 7f
private const val BOUNCE_HZ = 3.2f
private const val REBOUND = 0.035f

/** The lid's flip on the landing (degrees, negative opens). */
private const val LID_FLIP = -36f

/**
 * One hop, from [rest] — the bin's place in the row, which it ends exactly on. Returns when the
 * hop is over, or when the caller is cancelled; either way the bin is left in its rest pose.
 */
internal suspend fun BinProp.hop(rest: Vector3) {
    val rootT = root.components[TransformComponent::class.java] ?: return
    val bodyT = body.components[TransformComponent::class.java] ?: return
    val restAngles = rootT.eulerAngles
    val restBody = bodyT.scaleVector
    // "Back" is away from the player, on the floor.
    val toPlayer = Vector3(-rest.x, 0f, -rest.z).let { v ->
        val len = sqrt(v.x * v.x + v.z * v.z)
        if (len < 1e-3f) Vector3(0f, 0f, 1f) else Vector3(v.x / len, 0f, v.z / len)
    }
    try {
        val start = withFrameNanos { it }
        var t = 0f
        while (t < HOP_SECONDS) {
            t = withFrameNanos { (it - start) / 1e9f }
            val p = pose(t)
            rootT.setPosition(rest + Vector3(0f, p.lift, 0f) - toPlayer * p.back)
            rootT.setEulerAngles(EulerAngles(restAngles.pitch + p.pitch, restAngles.yaw + p.yaw, restAngles.roll + p.roll))
            bodyT.setScaleVector(Vector3(restBody.x * p.sxz, restBody.y * p.sy, restBody.z * p.sxz))
            setLid(p.lid)
        }
    } finally {
        rootT.setPosition(rest)
        rootT.setEulerAngles(restAngles)
        bodyT.setScaleVector(restBody)
        setLid(0f)
    }
}

/** Where the hop is at [t] seconds: offsets from rest, and the body's squash (1 = none). */
private class HopPose(
    val lift: Float,
    val back: Float,
    val pitch: Float,
    val yaw: Float,
    val roll: Float,
    val sy: Float,
    val sxz: Float,
    val lid: Float,
)

private fun pose(t: Float): HopPose {
    var lift = 0f
    var back = 0f
    var tip = 0f
    var roll = 0f
    var yaw = 0f
    var squash = 0f // > 0 squashes, < 0 stretches
    var lid = 0f
    when {
        t < CROUCH_END -> {
            // Crouch: down onto its haunches, ready to spring.
            squash = CROUCH * easeOut(t / CROUCH_END)
        }
        t < LAUNCH_END -> {
            // Spring up and back, tipping its face up; the crouch snaps into a stretch and settles.
            val u = (t - CROUCH_END) / (LAUNCH_END - CROUCH_END)
            lift = JUMP * easeOutCubic(u)
            back = DRIFT_BACK * easeInOut(u)
            tip = TIP_UP * easeInOut(u)
            squash = if (u < 0.35f) lerp(CROUCH, -STRETCH, easeOut(u / 0.35f)) else lerp(-STRETCH, 0f, easeInOut((u - 0.35f) / 0.65f))
        }
        t < HANG_END -> {
            // In the air: floats at the top, sways and trembles with excitement.
            val u = (t - LAUNCH_END) / (HANG_END - LAUNCH_END)
            val h = t - LAUNCH_END
            lift = JUMP + 0.015f * sin(PI.toFloat() * u)
            back = DRIFT_BACK
            tip = TIP_UP
            val envelope = sin(PI.toFloat() * u) // in and out, so the fall starts upright
            roll = SWAY * envelope * sin(2f * PI.toFloat() * SWAY_HZ * h)
            roll += TREMBLE * envelope * sin(2f * PI.toFloat() * TREMBLE_HZ * h)
            yaw = TREMBLE * 0.7f * envelope * sin(2f * PI.toFloat() * TREMBLE_HZ * 1.3f * h + 1f)
            squash = 0.025f * envelope * sin(2f * PI.toFloat() * TREMBLE_HZ * 0.5f * h)
        }
        t < FALL_END -> {
            // The fall: straight back to its place, stretching as it drops.
            val u = (t - HANG_END) / (FALL_END - HANG_END)
            lift = JUMP * (1f - u * u)
            back = DRIFT_BACK * (1f - easeInOut(u))
            tip = TIP_UP * (1f - easeInOut(u))
            squash = -STRETCH * 0.7f * u
        }
        else -> {
            // The landing: a big squash that bounces out, a little rebound, and the lid flipping up.
            val h = t - FALL_END
            val damp = exp(-BOUNCE_DECAY * h)
            squash = LANDING * damp * cos(2f * PI.toFloat() * BOUNCE_HZ * h)
            lift = REBOUND * exp(-5f * h) * kotlin.math.abs(sin(2f * PI.toFloat() * 1.6f * h))
            roll = -2.5f * damp * sin(2f * PI.toFloat() * 2.2f * h)
            lid = LID_FLIP * exp(-6f * h) * sin(PI.toFloat() * minOf(1f, h / 0.12f)).coerceAtLeast(0f) +
                if (h > 0.12f) -LID_FLIP * 0.12f * exp(-9f * (h - 0.12f)) * sin(2f * PI.toFloat() * 4f * (h - 0.12f)) else 0f
            // Settle exactly on the rest pose at the end.
            val fade = 1f - easeInOut(((t - (HOP_SECONDS - 0.1f)) / 0.1f).coerceIn(0f, 1f))
            squash *= fade
            lift *= fade
            roll *= fade
            lid *= fade
        }
    }
    // Volume is (roughly) kept: what flattens spreads, what stretches thins.
    val sy = 1f - squash
    val sxz = 1f + squash * 0.6f
    return HopPose(lift, back, -tip, yaw, roll, sy, sxz, lid)
}

private fun lerp(a: Float, b: Float, u: Float) = a + (b - a) * u

private fun easeOut(u: Float) = 1f - (1f - u) * (1f - u)

private fun easeOutCubic(u: Float) = 1f - (1f - u) * (1f - u) * (1f - u)

private fun easeInOut(u: Float) = if (u < 0.5f) 2f * u * u else 1f - 2f * (1f - u) * (1f - u)

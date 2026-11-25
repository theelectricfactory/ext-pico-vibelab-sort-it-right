package com.pico.theelectricfactory.vibelab.content

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.OpacityControllerComponent
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.animation.AnimationBindTarget
import com.pico.spatial.core.ecs.animation.EaseType
import com.pico.spatial.core.ecs.animation.RepeatMode
import com.pico.spatial.core.ecs.animation.SpatialAnimation
import com.pico.spatial.core.ecs.animation.TweenAnimation
import com.pico.spatial.core.ecs.resource.AnimationResource
import com.pico.spatial.core.math.EulerAngles
import com.pico.spatial.core.math.Vector3
import java.io.Closeable
import kotlinx.coroutines.delay

/*
 * The 3D motion vocabulary of the app: pops, bounces, spins and fades on entities.
 *
 * Movement runs as SDK tween animations, so the engine plays it frame by frame and the app only starts
 * it. The SDK has no bounce or overshoot easing, so a bounce is a short sequence of tweens that
 * passes the target and comes back. Only opacity is driven from Kotlin, because it is a component
 * value rather than something a tween can bind to; it is only ever used on a few entities at a time.
 */

/** Collects the animation resources a motion is made of, so they can all be released together. */
internal class Motion : Closeable {
    private val made = mutableListOf<AnimationResource>()

    fun position(to: Vector3, seconds: Float, ease: EaseType = EaseType.EASE_OUT, from: Vector3? = null, delay: Float = 0f) =
        keep(TweenAnimation.createTweenAnimation(bindTarget = AnimationBindTarget.bindPosition(), from = from, to = to, duration = seconds, delay = delay, easeType = ease))

    fun scale(to: Float, seconds: Float, ease: EaseType = EaseType.EASE_OUT, from: Float? = null, delay: Float = 0f) =
        keep(
            TweenAnimation.createTweenAnimation(
                bindTarget = AnimationBindTarget.bindScale(),
                from = from?.let(::uniform),
                to = uniform(to),
                duration = seconds,
                delay = delay,
                easeType = ease,
            )
        )

    fun turn(from: EulerAngles, to: EulerAngles, seconds: Float, ease: EaseType = EaseType.LINEAR, delay: Float = 0f) =
        keep(TweenAnimation.createTweenAnimation(bindTarget = AnimationBindTarget.bindEulerAngles(), from = from, to = to, duration = seconds, delay = delay, easeType = ease))

    /** From [from] to [to] and back for ever, easing at both ends. Starts at [from]. */
    fun swing(from: Vector3, to: Vector3, halfPeriod: Float) =
        keep(
            TweenAnimation.createTweenAnimation(
                bindTarget = AnimationBindTarget.bindPosition(),
                from = from,
                to = to,
                duration = halfPeriod,
                easeType = EaseType.EASE_INOUT,
                repeatMode = RepeatMode.REVERSE,
                repeatCount = SpatialAnimation.INFINITE,
            )
        )

    /** Grows and shrinks between [low] and [high] for ever, after [delay] seconds: a twinkle. */
    fun pulse(low: Float, high: Float, halfPeriod: Float, delay: Float = 0f) =
        keep(
            TweenAnimation.createTweenAnimation(
                bindTarget = AnimationBindTarget.bindScale(),
                from = uniform(low),
                to = uniform(high),
                duration = halfPeriod,
                delay = delay,
                easeType = EaseType.EASE_INOUT,
                repeatMode = RepeatMode.REVERSE,
                repeatCount = SpatialAnimation.INFINITE,
            )
        )

    /**
     * A full turn about the vertical axis every [seconds], for ever. Three legs of 120°, so the
     * engine turns the way it is told however it interpolates the angles.
     */
    fun spin(seconds: Float, clockwise: Boolean = false): AnimationResource {
        val sign = if (clockwise) -1f else 1f
        val third = seconds / 3
        val legs = (0 until 3).map { i ->
            turn(EulerAngles(yaw = sign * i * 120f), EulerAngles(yaw = sign * (i + 1) * 120f), third, EaseType.LINEAR)
        }
        return add(AnimationResource.sequence(legs).repeat(SpatialAnimation.INFINITE))
    }

    /** From [from] to [to] and back for ever, easing at both ends: a rocking or a flutter. */
    fun rock(from: EulerAngles, to: EulerAngles, halfPeriod: Float, delay: Float = 0f) =
        keep(
            TweenAnimation.createTweenAnimation(
                bindTarget = AnimationBindTarget.bindEulerAngles(),
                from = from,
                to = to,
                duration = halfPeriod,
                delay = delay,
                easeType = EaseType.EASE_INOUT,
                repeatMode = RepeatMode.REVERSE,
                repeatCount = SpatialAnimation.INFINITE,
            )
        )

    fun sequence(vararg parts: AnimationResource): AnimationResource = add(AnimationResource.sequence(parts.toList()))

    fun group(vararg parts: AnimationResource): AnimationResource = add(AnimationResource.group(parts.toList()))

    override fun close() {
        made.forEach { it.close() }
        made.clear()
    }

    private fun keep(tween: TweenAnimation) = add(AnimationResource.generateWithTweenAnimation(tween))

    private fun add(resource: AnimationResource) = resource.also { made += it }
}

private fun uniform(value: Float) = Vector3(value, value, value)

/**
 * Plays the motion [build] makes on this entity and suspends for [seconds], its length. Then the
 * playback is stopped and its resources released, or straight away if the caller is cancelled.
 *
 * The playback must be stopped before its resources go: a playback left running keeps driving the
 * entity, and does not leave it where the animation ended. So where it ends up is the caller's to set
 * explicitly afterwards — every caller does.
 */
internal suspend fun Entity.animate(seconds: Float, build: Motion.() -> AnimationResource) {
    val motion = Motion()
    val playback = playAnimation(motion.build())
    try {
        delay((seconds * 1000).toLong())
    } finally {
        playback.stop()
        playback.close()
        motion.close()
    }
}

/** Starts a motion that never ends on its own. Closing the result stops it and releases it. */
internal fun Entity.loop(build: Motion.() -> AnimationResource): Closeable {
    val motion = Motion()
    val playback = playAnimation(motion.build())
    return Closeable {
        playback.stop()
        playback.close()
        motion.close()
    }
}

/** How long [bounceTo] takes. */
internal const val BOUNCE_SECONDS = 0.5f + 0.16f + 0.12f

/** How far past its target a bounce carries, at most. */
private const val BOUNCE_OVERSHOOT = 0.03f

/**
 * Moves to [target] from wherever the entity is and lands with a bounce: it carries on a little past
 * the target, comes back short of it, and settles. Ends pinned at [target].
 */
internal suspend fun Entity.bounceTo(target: Vector3) {
    val transform = components[TransformComponent::class.java] ?: return
    val travel = target - transform.position
    val distance = travel.length()
    // Already there: leave alone whatever else the entity is doing, such as popping in.
    if (distance < 0.001f) return
    stopAllAnimations()
    val overshoot = travel.normalize() * minOf(BOUNCE_OVERSHOOT, distance * 0.3f)
    try {
        animate(BOUNCE_SECONDS) {
            sequence(
                position(target + overshoot, 0.5f, EaseType.EASE_OUT_CUBIC),
                position(target - overshoot * 0.35f, 0.16f, EaseType.EASE_INOUT),
                position(target, 0.12f, EaseType.EASE_OUT),
            )
        }
    } finally {
        // Make the end state explicit instead of relying on where the animation leaves the entity.
        stopAllAnimations()
        transform.setPosition(target)
    }
}

/** How long [popIn] takes. */
internal const val POP_SECONDS = 0.45f

/** Grows from nothing to full size, past it and back, like something landing. */
internal suspend fun Entity.popIn(delay: Float = 0f) {
    setScale(0f)
    animate(delay + POP_SECONDS) {
        sequence(
            scale(1.15f, POP_SECONDS - 0.26f, EaseType.EASE_OUT_CUBIC, from = 0f, delay = delay),
            scale(0.94f, 0.14f, EaseType.EASE_INOUT),
            scale(1f, 0.12f, EaseType.EASE_OUT),
        )
    }
    setScale(1f)
}

internal fun Entity.setScale(value: Float) {
    components[TransformComponent::class.java]?.setScaleVector(uniform(value))
}

internal fun Entity.place(position: Vector3) {
    components[TransformComponent::class.java]?.setPosition(position)
}

/**
 * Fades this entity's [OpacityControllerComponent] to [target] over [ms]. Driven from Kotlin a frame at
 * a time, so it must run in a coroutine that has a frame clock (any Compose scope does).
 */
internal suspend fun Entity.fadeTo(target: Float, ms: Int) {
    val opacity = components[OpacityControllerComponent::class.java] ?: return
    val value = Animatable(opacity.opacity)
    value.animateTo(target, tween(ms)) { opacity.opacity = this.value }
}

internal fun Entity.setOpacity(value: Float) {
    components[OpacityControllerComponent::class.java]?.opacity = value
}

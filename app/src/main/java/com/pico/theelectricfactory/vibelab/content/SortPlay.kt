package com.pico.theelectricfactory.vibelab.content

import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.animation.EaseType
import com.pico.spatial.core.ecs.resource.BlendingMode
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.EulerAngles
import com.pico.spatial.core.math.Vector3
import com.pico.theelectricfactory.vibelab.game.Feedback
import com.pico.theelectricfactory.vibelab.game.FeedbackKind
import com.pico.theelectricfactory.vibelab.game.Item
import com.pico.theelectricfactory.vibelab.game.Material
import com.pico.theelectricfactory.vibelab.game.SortRound
import kotlin.math.sin
import kotlin.random.Random
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * One round of Sort it in the room: items pop up behind the bins, drift down toward the floor, get
 * grabbed and dropped over the bins. The rules live in [round]; this only moves entities and reports
 * what happened to them.
 *
 * Falling is drawn from the frame loop, not a tween, because a grab or a drop can interrupt it at any
 * moment. To keep it from looking stiff, each item drifts like something light: it turns slowly,
 * sways a little from side to side and tilts as it goes, each with its own rhythm; and a soft
 * shadow on the floor under it grows darker as it gets closer, which also tells the player how
 * much time is left to catch it.
 *
 * Everything runs on the main thread — the frame loop and the drag callbacks alike — so there is no
 * locking; lists are copied before being walked because a callback can change them.
 *
 * Entities are never removed while an animation may still be driving them: removing one mid-tween
 * and then stopping the tween on it crashes. [discard] stops and hides the entity at once and removes
 * it a moment later, on [cleanupScope], which outlives the round.
 */
internal class SortPlay(
    private val room: Room,
    private val fx: Fx,
    private val sfx: Sfx,
    private val scope: CoroutineScope,
    private val cleanupScope: CoroutineScope,
    val round: SortRound,
    private val onFeedback: (Feedback, at: Vector3) -> Unit,
) {
    /** An item in the air and what it is doing. */
    class Airborne(val token: Int, val item: Item, val entity: Entity, val slot: Int, val shadow: Entity, val glow: List<Entity>) {
        /** Sinking under its own weight; false while it pops in, is held, or is being resolved. */
        var falling = false
        var busy = false

        /** Where it hangs, without the sway; the sway is drawn around it. */
        var anchor = Vector3(0f, 0f, 0f)

        /** Its own rhythm, so no two items drift in step. */
        val phase = Random.nextFloat() * 6.28f
        val spin = (if (Random.nextBoolean()) 1f else -1f) * (25f + Random.nextFloat() * 25f)
        var time = 0f
    }

    private val air = mutableListOf<Airborne>()
    private var held: Airborne? = null
    private var sinceSpawnMs = SPAWN_GAP_MS
    private var lastSecond = Int.MAX_VALUE

    /** Slots whose item is still being built. */
    private val building = mutableSetOf<Int>()

    /** The fallback shadow, without shaders: one flat disc, shared by every shadow. */
    private val shadowMesh = cylinder(0.12f, 0.002f)
    private val shadowMaterial = unlit(Color4(0f, 0f, 0f, 0.28f), BlendingMode.TRANSPARENT)

    /**
     * The light on the item in hand: a RimShell over it, shared by every item since only one is ever
     * held. It brightens as it is picked up and goes as it is let go (see [glowTo]).
     */
    private val heldGlow = Shaders.rim(HELD_GLOW_COLOR, power = 2f)
    private var glowJob: kotlinx.coroutines.Job? = null

    /** Fades the held item's light to [target] over [seconds], showing [shells] while it is on. */
    private fun glowTo(shells: List<Entity>, target: Float, seconds: Float) {
        val m = heldGlow ?: return
        glowJob?.cancel()
        if (target > 0f) shells.forEach { it.enabled = true }
        glowJob = scope.launch {
            val from = glowLevel
            val start = androidx.compose.runtime.withFrameNanos { it }
            while (true) {
                val p = ((androidx.compose.runtime.withFrameNanos { it } - start) / 1e9f / seconds).coerceAtMost(1f)
                glowLevel = from + (target - from) * (1f - (1f - p) * (1f - p))
                m.set("Intensity", glowLevel)
                if (p >= 1f) break
            }
            if (target <= 0f) shells.forEach { it.enabled = false }
        }
    }

    private var glowLevel = 0f

    /** What is in each of the three slots, for the name labels over the items. */
    fun inSlot(slot: Int): Airborne? = air.firstOrNull { it.slot == slot }

    /** One frame: the clock, new items, and everything drifting down. */
    fun frame(dtMs: Long) {
        round.advance(dtMs)?.let { onFeedback(it, LAST_TEN_AT) }
        val seconds = ((round.remainingMs + 999) / 1000).toInt()
        if (seconds != lastSecond && seconds in 1..10) sfx.play(Sound.TimerTick)
        sfx.hurry(seconds in 1..10)
        lastSecond = seconds

        sinceSpawnMs += dtMs
        if (sinceSpawnMs >= SPAWN_GAP_MS && round.canSpawn()) {
            val free = ITEM_SLOTS.indices.firstOrNull { slot -> slot !in building && air.none { it.slot == slot } }
            if (free != null) spawn(free)
        }

        val dt = dtMs / 1000f
        val fall = round.level.fallSpeed * dt
        for (a in air.toList()) {
            if (!a.falling || a.busy || a === held) continue
            a.time += dt
            a.anchor = Vector3(a.anchor.x, a.anchor.y - fall, a.anchor.z)
            if (a.anchor.y <= ITEM_FLOOR) {
                lose(a)
                continue
            }
            drift(a)
        }
    }

    /** Draws an item's drift around its anchor: a slow turn, a sway and a tilt; and its shadow. */
    private fun drift(a: Airborne) {
        val t = a.time
        val sway = sin(t * 1.3f + a.phase) * 0.03f
        val bob = sin(t * 2.1f + a.phase) * 0.012f
        a.entity.place(Vector3(a.anchor.x + sway, a.anchor.y + bob, a.anchor.z))
        a.entity.components[TransformComponent::class.java]?.setEulerAngles(
            EulerAngles(pitch = sin(t * 1.7f + a.phase) * 10f, yaw = a.spin * t + a.phase * 57f, roll = sin(t * 1.1f + a.phase) * 12f)
        )
        placeShadow(a, a.anchor)
    }

    /** The shadow sits on the floor under [over], bigger and fainter the higher the item is. */
    private fun placeShadow(a: Airborne, over: Vector3) {
        val height = (over.y - ITEM_FLOOR).coerceAtLeast(0f)
        val spread = 1f + height * 0.6f
        a.shadow.place(Vector3(over.x, 0.004f, over.z))
        a.shadow.components[TransformComponent::class.java]?.setScaleVector(Vector3(spread, 1f, spread))
    }

    private fun spawn(slot: Int) {
        val next = round.spawn() ?: return
        sinceSpawnMs = 0
        building += slot
        scope.launch {
            try {
                appear(next.token, next.item, slot)
            } finally {
                building -= slot
            }
        }
    }

    /** The item pops up in its slot with a soft glint, then starts drifting and can be grabbed. */
    private suspend fun appear(token: Int, item: Item, slot: Int) {
        val entity = itemEntity(item, room.pile)
        entity.setInteractive(false)
        val at = ITEM_SLOTS[slot]
        entity.place(at)
        entity.setScale(0f)
        room.items.addChild(entity)
        // A soft, round shadow under it (the ContactShadow shader); a plain disc without shaders.
        val shadow = contactShadow(0.3f)?.let { soft -> group("item_shadow").also { it.addChild(soft) } } ?: part(shadowMesh, shadowMaterial)
        room.items.addChild(shadow)
        val glow = heldGlow?.let { addShell(entity, it, grow = 1.04f) }.orEmpty()
        glow.forEach { it.enabled = false }
        val a = Airborne(token, item, entity, slot, shadow, glow)
        a.anchor = at
        placeShadow(a, at)
        air += a
        building -= slot
        sfx.play(Sound.ItemSpawn, at = at)
        fx.sparkle(room.fx, at, SPAWN_GLINT, count = 10)
        entity.popIn()
        // Not while paused under a panel (see setPaused): that item would steal the panel's clicks.
        entity.setInteractive(!paused)
        a.falling = true
    }

    /** The player took hold of [entity]. Returns false when it is not an item that can be held. */
    fun grab(entity: Entity): Boolean {
        val a = air.firstOrNull { it.entity === entity || entity.isInside(it.entity) } ?: return false
        if (a.busy || !a.falling) return false
        held = a
        sfx.play(Sound.ItemGrab, at = a.entity.position)
        glowTo(a.glow, HELD_GLOW, 0.18f)
        return true
    }

    /** Moves the held item by [delta] meters and lights the bin it is over. */
    fun move(delta: Vector3) {
        val a = held ?: return
        val p = a.entity.position + delta
        val clamped = Vector3(p.x, p.y.coerceIn(ITEM_FLOOR + 0.04f, ITEM_CEILING), p.z)
        a.entity.place(clamped)
        placeShadow(a, clamped)
        room.hoverOnly(binUnder(clamped, room.binSpots))
    }

    /** The player let go: into the bin it is over, if any, or it carries on drifting from there. */
    fun release() {
        val a = held ?: return
        held = null
        glowTo(a.glow, 0f, 0.3f)
        sfx.hurry(false)
        room.hoverOnly(null)
        a.anchor = a.entity.position
        val bin = binUnder(a.entity.position, room.binSpots) ?: return
        drop(a, bin)
    }

    private fun drop(a: Airborne, bin: Material) {
        val result = round.drop(a.token, bin) ?: return
        val spot = room.binSpot(bin)
        val mouth = spot + Vector3(0f, BIN_HEIGHT + 0.08f, 0f)
        // Just over the bin's rim and a little toward the player: low and in front of the bins, out of
        // the column the items fall through, so the banner never stands between the player and an item.
        onFeedback(result.feedback, spot + Vector3(0f, BIN_HEIGHT + 0.16f, 0.2f))
        a.busy = true
        a.entity.setInteractive(false)
        if (result.correct) {
            sfx.play(Sound.BinCorrect, at = mouth)
            if (result.feedback.kind == FeedbackKind.Streak) sfx.play(Sound.Streak)
            fx.sparkle(room.fx, mouth, bin.fxColors())
            a.shadow.enabled = false
            scope.launch {
                val from = a.entity.position
                a.entity.animate(0.45f) {
                    sequence(
                        position(mouth, 0.25f, EaseType.EASE_OUT, from = from),
                        group(
                            position(mouth - Vector3(0f, 0.25f, 0f), 0.2f, EaseType.EASE_IN),
                            scale(0f, 0.2f, EaseType.EASE_IN, from = 1f),
                        ),
                    )
                }
                air.remove(a)
                discard(a)
            }
        } else {
            // The wrong bin bounces it back to its place, to try again.
            sfx.play(Sound.BinWrong, at = mouth)
            fx.puff(room.fx, mouth)
            scope.launch {
                a.entity.bounceTo(ITEM_SLOTS[a.slot])
                a.anchor = ITEM_SLOTS[a.slot]
                a.busy = false
                a.entity.setInteractive(true)
            }
        }
    }

    private fun lose(a: Airborne) {
        a.busy = true
        val at = a.entity.position
        sfx.play(Sound.ItemLost, at = at)
        fx.puff(room.fx, at)
        round.lost(a.token)
        air.remove(a)
        discard(a)
    }

    /**
     * Paused under a panel (the settings or the level picker): every item stops taking the ray, so a
     * panel in front of them gets every click. Hiding the items is not enough — a hidden item's
     * collider still catches the ray, and the items float right behind the main panel. Back on,
     * only the items that were grabbable get it back.
     */
    fun setPaused(paused: Boolean) {
        this.paused = paused
        held = null
        for (a in air) a.entity.setInteractive(!paused && a.falling && !a.busy)
    }

    private var paused = false

    /** Ends the round's 3D: everything still in the air goes. */
    fun clear() {
        held = null
        room.hoverOnly(null)
        air.forEach(::discard)
        air.clear()
    }

    /** Stops and hides an item and its shadow now; takes them out once any tween has let go. */
    private fun discard(a: Airborne) {
        a.entity.setInteractive(false)
        a.entity.stopAllAnimations()
        a.entity.enabled = false
        a.shadow.enabled = false
        cleanupScope.launch {
            delay(DISCARD_DELAY_MS)
            a.entity.removeFromParent()
            a.shadow.removeFromParent()
        }
    }

    private companion object {
        const val SPAWN_GAP_MS = 1200L
        const val DISCARD_DELAY_MS = 600L
        /** The held item's rim light: a fresh, slightly minty white, like the app's accent. */
        val HELD_GLOW_COLOR = Color4(0.82f, 1f, 0.9f, 1f)
        const val HELD_GLOW = 1.3f
        val SPAWN_GLINT = listOf(Color4(1f, 0.96f, 0.8f, 1f), Color4(0.78f, 0.97f, 0.42f, 1f))
    }
}

/** Whether this entity is somewhere under [ancestor]. */
internal fun Entity.isInside(ancestor: Entity): Boolean {
    var e: Entity? = getParent()
    while (e != null) {
        if (e === ancestor) return true
        e = e.getParent()
    }
    return false
}

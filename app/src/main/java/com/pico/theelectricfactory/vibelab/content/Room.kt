package com.pico.theelectricfactory.vibelab.content

import android.content.Context
import com.pico.spatial.core.ecs.DirectionalLightComponent
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.animation.EaseType
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.EulerAngles
import com.pico.spatial.core.math.Vector3
import com.pico.theelectricfactory.vibelab.game.Material
import com.pico.theelectricfactory.vibelab.game.Step
import java.io.Closeable
import kotlin.math.sqrt
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/*
 * Where everything stands in the room, in meters. The Stage's origin is at the player's feet, +Y up
 * and −Z the way they were facing when it opened, so these are absolute positions in the room.
 *
 *   Know it:   the pile, 2.3 m ahead, ~1.6 m tall; headline to its left, the open fact to its right
 *   Sort it:   bins in a row 1.35 m ahead; items appear behind them, ~1.9 m out, and sink
 *   Reuse it:  the same bins, in the same row, now with lids
 *
 * The full-size panels stand between the player and the bins, a little above eye level.
 */

/** The pile's centre on the floor. */
internal val PILE_AT = Vector3(0f, 0f, -2.3f)

/** The bins stand in a row straight ahead: the set on show, in bin order, centred, [BIN_SPACING] apart. */
internal const val BIN_ROW_Z = -1.35f
/**
 * The lid is wider than the bin (~41 cm) and a hovered bin grows 6%, and each bin turns to face the
 * player, so the row leaves ~8 cm between lids at their biggest: neighbours never touch.
 */
internal const val BIN_SPACING = 0.53f

/** The main panel: every full-size card (title, chapters, level cards, results, ending). */
internal val MAIN_PANEL_AT = Vector3(0f, 1.4f, -1.3f)

/**
 * Know it: the headline to the pile's left; the open fact in front of the pile's right side, nearer
 * the middle and the player so it reads at a glance.
 */
internal val HEADLINE_AT = Vector3(-1.15f, 1.35f, -1.75f)
internal val FACT_CARD_AT = Vector3(0.55f, 1.3f, -1.35f)

/** The open fact's card rises and falls with its layer, between these heights (see Room.factCardAt). */
internal const val FACT_CARD_LOW = 0.95f
internal const val FACT_CARD_HIGH = 1.65f

/** Sort it: the HUD above the bins, tilted down toward the player. */
internal val HUD_AT = Vector3(0f, 1.78f, -1.25f)
internal const val HUD_PITCH = 12f

/**
 * Where the "10 seconds left" banner shows: just above the HUD. Never below it — a panel is a solid
 * target for the ray, so anything standing between the player and the falling items keeps them from
 * being grabbed.
 */
internal val LAST_TEN_AT = Vector3(0f, 1.98f, -1.3f)

/** Reuse it: the progress pill and its hint, centred just above the bins, near eye level. */
internal val REUSE_PILL_AT = Vector3(0f, 1.55f, -1.45f)

/**
 * The highest a held item can be lifted: below the HUD as the player sees it, so an item let go up
 * there can never end up behind the HUD, where its panel would catch the ray.
 */
internal const val ITEM_CEILING = 1.55f

/** Items appear behind the bins, in up to three slots, and sink slowly toward the floor. */
internal val ITEM_SLOTS = listOf(Vector3(-0.34f, 1.35f, -1.85f), Vector3(0f, 1.45f, -1.9f), Vector3(0.34f, 1.35f, -1.85f))
internal const val ITEM_FLOOR = 0.08f

/** About eye height. Used to tell which bin an item is held over, as the player sees it. */
private val EYE = Vector3(0f, 1.5f, 0f)

/** How close an item must come to a bin's opening, directly or along the player's line of sight. */
private const val BIN_CATCH = 0.34f

/** Where each of [active] stands in the bin row: in bin order, centred on straight ahead. */
internal fun binLayout(active: Collection<Material>): Map<Material, Vector3> {
    val sorted = active.sortedBy { it.ordinal }
    val half = (sorted.size - 1) / 2f
    return sorted.mapIndexed { i, m -> m to Vector3((i - half) * BIN_SPACING, 0f, BIN_ROW_Z) }.toMap()
}

/**
 * The bin an item at [p] is held over, among [bins], or null. Either test counts: the item is right
 * over the bin's opening, or the bin's opening lies on the player's line of sight through the item —
 * which also catches items held behind the bins, as the player sees them.
 */
internal fun binUnder(p: Vector3, bins: Map<Material, Vector3>): Material? {
    fun horizontal(a: Vector3, b: Vector3) = kotlin.math.hypot((a.x - b.x).toDouble(), (a.z - b.z).toDouble()).toFloat()
    val d = p - EYE
    val dLen = d.length()
    fun offSight(mouth: Vector3): Float {
        if (dLen < 0.01f) return Float.MAX_VALUE
        val v = mouth - EYE
        val along = (v.x * d.x + v.y * d.y + v.z * d.z) / dLen
        if (along <= 0f) return Float.MAX_VALUE
        val vv = v.x * v.x + v.y * v.y + v.z * v.z
        return sqrt((vv - along * along).coerceAtLeast(0f))
    }
    return bins.entries
        .map { (m, at) ->
            val mouth = at + Vector3(0f, BIN_HEIGHT, 0f)
            m to minOf(horizontal(p, at).takeIf { p.y > BIN_HEIGHT - 0.05f } ?: Float.MAX_VALUE, offSight(mouth))
        }
        .filter { it.second < BIN_CATCH }
        .minByOrNull { it.second }
        ?.first
}

/** A material's three colours, for sparkles and confetti. */
internal fun Material.fxColors(): List<Color4> = listOf(look.top.toColor4(), look.base.toColor4(), Color4(1f, 0.96f, 0.8f, 1f))

/**
 * Every 3D thing in the room, loaded once and then only shown, hidden and moved. The game talks to it
 * through the named roots, so swapping a model does not change anything here.
 *
 * It loads in stages, in the order the experience needs them: [start] brings the pile (Know it), and
 * [loadRest] then the bins (Sort it) and the recycled objects (Reuse it) in the background, while the
 * player is busy with what is already there. A step that needs a later stage waits for it ([ready]).
 */
internal class Room private constructor(
    val root: Entity,
    /** Know it's pile, the delivered model; null if it could not be loaded (Know it then has no 3D). */
    val pile: PileModel?,
    /** Know it's "?" tiles, one per layer, standing in front of the pile. */
    val facts: Map<Material, FactTile>,
    /** Parent of the items in the air, and of the effects. */
    val items: Entity,
    val fx: Entity,
) {
    /** The bins, filled by [loadRest]. */
    val bins = mutableMapOf<Material, BinProp>()

    /** What each material becomes, for Reuse it, filled by [loadRest]; "Everything else" has none. */
    val becomes = mutableMapOf<Material, Entity>()

    private var factsShown = false

    /** Shows Know it's tiles, popping in one after another up the pile, or hides them. */
    suspend fun showFacts(on: Boolean) {
        if (on == factsShown) return
        factsShown = on
        if (!on) {
            facts.keys.forEach(::hideFact)
            return
        }
        // Only the layers already standing get theirs now; [buildPile] brings the rest, each with
        // its layer.
        kotlinx.coroutines.coroutineScope {
            for (m in facts.keys) if (pile?.layers?.get(m)?.enabled == true) launch { popFact(m) }
        }
    }

    private var factsTappable = true

    /** The tiles on show. */
    private val factsUp = mutableSetOf<Material>()

    /** Pops [m]'s tile in, and sets it breathing, unless it is already up or Know it is not on. */
    private suspend fun popFact(m: Material) {
        val t = facts[m] ?: return
        if (!factsShown || !factsUp.add(m)) return
        t.root.enabled = true
        t.root.popIn()
        if (factsShown && factsTappable && m in factsUp) t.setPulsing(true, delay = m.ordinal * 0.12f)
    }

    private fun hideFact(m: Material) {
        val t = facts[m] ?: return
        factsUp.remove(m)
        t.setPulsing(false)
        t.root.enabled = false
    }

    /**
     * Where the open fact's card goes: beside the pile, at a height that follows its layer — low for
     * the bottom tray, high for the top one — so a new fact visibly lands somewhere new.
     */
    fun factCardAt(m: Material): Vector3? {
        val spots = pile?.bubbleSpots ?: return null
        val y = spots[m]?.y ?: return null
        val lo = spots.values.minOf { it.y }
        val hi = spots.values.maxOf { it.y }
        val u = if (hi - lo < 1e-3f) 0.5f else (y - lo) / (hi - lo)
        return Vector3(FACT_CARD_AT.x, FACT_CARD_LOW + (FACT_CARD_HIGH - FACT_CARD_LOW) * u, FACT_CARD_AT.z)
    }

    /** Swaps each tile's "?" for a check once its fact has been read. */
    fun markRead(read: Set<Material>) = facts.forEach { (m, t) -> t.setRead(m in read) }

    private val binsLoaded = CompletableDeferred<Unit>()
    private val becomesLoaded = CompletableDeferred<Unit>()

    /**
     * Loads the later stages: the bins, then the recycled objects (which clone the pile's can and
     * jar). Each stage counts as done even if its model fails, so no step waits for ever.
     */
    suspend fun loadRest() {
        try {
            loadBins().orEmpty().forEach { (m, bin) ->
                bin.root.enabled = false
                root.addChild(bin.root)
                bins[m] = bin
            }
        } finally {
            binsLoaded.complete(Unit)
        }
        try {
            loadBecomes(pile).forEach { (m, obj) ->
                obj.enabled = false
                becomes[m] = obj
            }
        } finally {
            becomesLoaded.complete(Unit)
        }
    }

    /** Waits until what [step] shows has loaded: the bins from Sort it on, the recycled objects for Reuse it. */
    suspend fun ready(step: Step) {
        when (step) {
            Step.Title, Step.Purpose, is Step.Chapter, Step.KnowIt, Step.HomeRules -> Unit
            Step.ReuseIt -> {
                binsLoaded.await()
                becomesLoaded.await()
            }
            else -> binsLoaded.await()
        }
    }

    private val halos = mutableMapOf<Material, Closeable>()

    /** The idle animations of the recycled objects on show, stopped when the ending clears them. */
    private val idles = mutableMapOf<Material, Closeable>()

    /** Where the bins on show stand right now. */
    var binSpots: Map<Material, Vector3> = emptyMap()
        private set

    fun binSpot(material: Material): Vector3 = binSpots[material] ?: binLayout(listOf(material)).getValue(material)

    // ---- The pile ----

    /**
     * Builds the pile up, tray by tray from the bottom: each layer drops in from a little above its
     * place and fades in.
     */
    suspend fun buildPile(sfx: Sfx) {
        val p = pile ?: return
        p.root.setScale(PILE_SCALE)
        p.root.enabled = true
        p.axis?.enabled = true
        p.layers.values.forEach { it.enabled = false }
        facts.keys.forEach(::hideFact)
        kotlinx.coroutines.coroutineScope {
            for ((m, _) in PILE_LAYERS) {
                val layer = p.layers[m] ?: continue
                layer.setOpacity(0f)
                layer.place(Vector3(0f, DROP_IN, 0f))
                layer.enabled = true
                sfx.play(Sound.ItemSpawn, 0.6f, at = PILE_AT + Vector3(0f, 0.8f, 0.4f))
                // The layer's "?" tile pops as the layer lands, while the next one drops in.
                launch {
                    delay(FACT_AFTER_LAYER_MS)
                    popFact(m)
                }
                kotlinx.coroutines.coroutineScope {
                    launch { layer.fadeTo(1f, 350) }
                    launch { layer.bounceTo(Vector3(0f, 0f, 0f)) }
                }
            }
        }
    }

    fun hidePile() {
        pile?.root?.enabled = false
    }

    /** Sort it has no pile: the whole thing shrinks into the floor as the chapter starts. */
    fun clearPile(scope: CoroutineScope) {
        val p = pile ?: return
        if (!p.root.enabled) return
        pileTappable(false)
        scope.launch {
            p.root.animate(0.6f) { scale(0f, 0.6f, EaseType.EASE_IN, from = PILE_SCALE) }
            p.root.enabled = false
            p.root.setScale(PILE_SCALE)
        }
    }

    /** Pile layers only take taps in Know it, so they never catch a ray meant for a panel. */
    /** The pile's layers and its "?" tiles take taps, or let them through to nothing (see the stage). */
    fun pileTappable(on: Boolean) {
        pileWanted = on
        applyPile()
    }

    private var pileWanted = true

    private fun applyPile() {
        val on = pileWanted && !covered
        pile?.hits?.values?.forEach { it.setInteractive(on) }
        factsTappable = on
        for ((m, t) in facts) {
            t.setTappable(on)
            // They breathe only while they can be tapped, and only once on show.
            if (m in factsUp) t.setPulsing(on, delay = m.ordinal * 0.12f)
        }
    }

    /**
     * A panel (the settings, the level picker) is open over the room: nothing 3D takes the ray, so the
     * panel gets every click. The PICO ray favours a 3D collider behind a panel over the panel itself,
     * and the pile, the bins and the items all stand right behind the main panel. Closed, everything
     * is as tappable as it was.
     */
    var covered = false
        set(value) {
            if (field == value) return
            field = value
            applyPile()
            bins.forEach { (m, bin) -> bin.hit.setInteractive(m in binsWanted && !value) }
        }

    /** The bins that should take taps when nothing covers the room. */
    private val binsWanted = mutableSetOf<Material>()

    private fun binTappable(bin: BinProp, on: Boolean) {
        if (on) binsWanted += bin.material else binsWanted -= bin.material
        bin.hit.setInteractive(on && !covered)
    }

    /** The open fact's layer slides a little toward the player, out of the stack. */
    fun highlightLayer(open: Material?) {
        val p = pile ?: return
        for ((m, layer) in p.layers) layer.place(if (m == open) Vector3(0f, 0f, PILE_PULL_OUT) else Vector3(0f, 0f, 0f))
    }

    // ---- Bins ----

    /**
     * Shows [active] in the bin row and hides the rest. [layoutFor] is the set the row is centred on:
     * the level's full set, so bins still to pop in already have their place. Bins already on show
     * slide to their new spot when the row grows. Sort it's bins have no lids.
     */
    fun showBins(active: Collection<Material>, layoutFor: Collection<Material> = active, scope: CoroutineScope? = null) {
        val spots = binLayout(layoutFor)
        binSpots = spots
        hoverOnly(null)
        for ((m, bin) in bins) {
            halos.remove(m)?.close()
            bin.hinge.enabled = false
            binTappable(bin, false)
            bin.root.setOpacity(1f)
            val spot = spots[m]
            val wasOn = bin.root.enabled
            bin.root.enabled = m in active
            if (spot == null) continue
            if (wasOn && m in active && scope != null) {
                scope.launch {
                    bin.root.bounceTo(spot)
                    bin.root.faceOrigin(spot)
                }
            } else {
                bin.root.place(spot)
                bin.root.faceOrigin(spot)
            }
        }
    }

    suspend fun popBin(material: Material) {
        val bin = bins[material] ?: return
        bin.root.place(binSpot(material))
        bin.root.faceOrigin()
        bin.root.enabled = true
        bin.root.popIn()
        bin.setHover(true)
        delay(900)
        bin.setHover(false)
    }

    private var hovered: Material? = null

    /** Sort it: the bin an item would drop into lights up whole, whiter and a touch bigger. */
    fun hoverOnly(material: Material?) {
        if (material == hovered) return
        hovered?.let { bins[it]?.setHover(false) }
        material?.let { bins[it]?.setHover(true) }
        hovered = material
    }

    // ---- Reuse it: the same bins, now with lids, and a little magic ----

    /**
     * Chapter 3's entrance: every bin comes back to its place in the row with its lid shut. Then the
     * recycling happens inside, quickly, left to right like a hand swept across a keyboard: each bin
     * hops (see `BinHop.kt`), sparkles in its colour and plays its note — a glissando across the room.
     * The lids only flip on the landing: what is inside is still a surprise. Last, a bright landing, and every bin breathes in its
     * hover state — whiter and a touch bigger, pulsing — inviting a tap.
     */
    suspend fun reuseMagic(fx: Fx, sfx: Sfx, scope: CoroutineScope) {
        val all = Material.entries
        showBins(emptySet(), layoutFor = all)
        for (m in all) {
            val bin = bins[m] ?: continue
            bin.becomesObject()?.enabled = false
            bin.setLid(0f)
            bin.hinge.enabled = true
        }
        kotlinx.coroutines.coroutineScope {
            for ((i, m) in all.withIndex()) {
                launch {
                    delay(i * 60L)
                    popBin(m)
                }
            }
        }
        kotlinx.coroutines.coroutineScope {
            for ((i, m) in all.withIndex()) {
                val bin = bins[m] ?: continue
                launch {
                    delay(i * GLISS_STEP_MS)
                    val mouth = binSpot(m) + Vector3(0f, BIN_HEIGHT + 0.1f, 0f)
                    sfx.play(Sound.GLISS[i % Sound.GLISS.size], at = mouth)
                    fx.sparkle(this@Room.fx, mouth, m.fxColors(), count = 16)
                    bin.hop(binSpot(m))
                }
            }
        }
        sfx.play(Sound.GlissEnd)
        for ((m, bin) in bins) {
            fx.sparkle(this.fx, binSpot(m) + Vector3(0f, BIN_HEIGHT + 0.1f, 0f), listOf(Color4(1f, 0.96f, 0.8f, 1f), Color4(1f, 0.85f, 0.3f, 1f)), count = 10)
            halos.remove(m)?.close()
            halos[m] = bin.invite(scope, delaySeconds = m.ordinal * 0.08f)
            binTappable(bin, true)
        }
    }


    /**
     * Opens a bin for good: the lid swings up and what the material became rises out of it, large, in
     * a burst of its colours. "Everything else" opens on nothing but a grey puff.
     */
    suspend fun openBin(material: Material, fx: Fx, sfx: Sfx) {
        val bin = bins[material] ?: return
        halos.remove(material)?.close()
        binTappable(bin, false)
        val mouth = binSpot(material) + Vector3(0f, BIN_HEIGHT + 0.12f, 0f)
        sfx.play(Sound.BinOpen, at = mouth)
        bin.hinge.animate(0.5f) { turn(EulerAngles(pitch = 0f), EulerAngles(pitch = LID_OPEN), 0.5f, EaseType.EASE_OUT_CUBIC) }
        bin.setLid(LID_OPEN)
        val obj = bin.becomesObject()
        if (obj != null) {
            sfx.play(Sound.BecomesReveal, at = mouth)
            val low = Vector3(0f, BIN_HEIGHT * 0.3f, 0f)
            val top = Vector3(0f, BIN_HEIGHT + 0.04f, 0f)
            obj.place(low)
            obj.setScale(0.2f)
            obj.enabled = true
            fx.sparkle(this.fx, mouth, material.fxColors(), count = 34)
            obj.animate(0.8f) {
                sequence(
                    group(
                        position(top + Vector3(0f, 0.06f, 0f), 0.55f, EaseType.EASE_OUT_CUBIC, from = low),
                        scale(1.12f, 0.55f, EaseType.EASE_OUT_CUBIC, from = 0.2f),
                    ),
                    group(position(top, 0.25f, EaseType.EASE_INOUT), scale(1f, 0.25f, EaseType.EASE_INOUT)),
                )
            }
            obj.place(top)
            obj.setScale(1f)
            idles.remove(material)?.close()
            idles[material] = startIdle(obj, top)
        } else {
            sfx.play(Sound.BecomesEmpty, at = mouth)
            fx.puff(this.fx, mouth)
        }
    }

    /** The recycled object that belongs in this bin, attached to it the first time it is asked for. */
    private fun BinProp.becomesObject(): Entity? {
        val obj = becomes[material] ?: return null
        if (obj.getParent() == null) root.addChild(obj)
        return obj
    }

    /**
     * Puts every bin back to how it loaded: lid shut and hidden, no recycled object out, no hover or
     * invitation, nothing animating, full size and opacity, not tappable. Where it stands and whether
     * it is on show are left to the step ([showBins]). Called on every step change, so nothing one
     * step did — an open lid, an object above a bin — turns up in the next.
     */
    fun resetBins() {
        halos.values.forEach { it.close() }
        halos.clear()
        idles.values.forEach { it.close() }
        idles.clear()
        hovered = null
        for ((m, bin) in bins) {
            bin.root.stopAllAnimations()
            bin.hinge.stopAllAnimations()
            bin.body.stopAllAnimations()
            becomes[m]?.let { obj ->
                obj.stopAllAnimations()
                obj.enabled = false
                obj.place(Vector3(0f, BIN_HEIGHT * 0.3f, 0f))
                obj.setScale(1f)
            }
            bin.setHover(0f)
            bin.setLid(0f)
            bin.hinge.enabled = false
            binTappable(bin, false)
            bin.root.setOpacity(1f)
            bin.root.setScale(1f)
        }
    }

    /** The ending is the panel alone: the bins and whatever is left of the pile go. */
    fun clearForEnding(scope: CoroutineScope) {
        halos.values.forEach { it.close() }
        halos.clear()
        idles.values.forEach { it.close() }
        idles.clear()
        hidePile()
        for ((_, bin) in bins) {
            binTappable(bin, false)
            if (!bin.root.enabled) continue
            scope.launch {
                bin.root.fadeTo(0f, 500)
                bin.root.enabled = false
                bin.root.setOpacity(1f)
            }
        }
    }

    companion object {
        /**
         * The first stage: the light, the pile (Know it needs it first) and the parents for items and
         * effects. Call [loadRest] next for the rest.
         */
        suspend fun start(context: Context): Room {
            val root = Entity()
            root.addChild(keyLight())
            val pile = PileModel.load(context.assets)?.also {
                it.root.enabled = false
                root.addChild(it.root)
                // Grounds the pile on the real floor; a child of its root, so it builds and goes with it.
                contactShadow(PILE_SHADOW / PILE_SCALE)?.let(it.root::addChild)
            }
            // The tiles stand at the spots the pile measured, facing the player.
            val facts = if (pile == null) emptyMap() else makeFactTiles(context)
            for ((m, t) in facts) {
                val at = pile?.bubbleSpots?.get(m) ?: continue
                t.root.place(at)
                t.root.faceOrigin(at)
                root.addChild(t.root)
            }
            val items = Entity().also(root::addChild)
            val fx = Entity().also(root::addChild)
            return Room(root, pile, facts, items, fx)
        }

        /** How wide the pile's floor shadow is, in meters. */
        private const val PILE_SHADOW = 1.5f

        /** Between one bin's note and the next in Reuse it's glissando. */
        private const val GLISS_STEP_MS = 75L

        /** How long after its layer starts dropping a "?" tile pops in: as the layer lands. */
        private const val FACT_AFTER_LAYER_MS = 260L

        /** How far above its place a layer starts as the pile builds (model units). */
        private const val DROP_IN = 0.35f

        /** A warm key light from above and to the side, so the models read as solid. */
        private fun keyLight(): Entity =
            Entity().apply {
                components.set(DirectionalLightComponent(Color4(1f, 0.97f, 0.92f, 1f), 1500f, castsShadowEnabled = true))
                components[TransformComponent::class.java]?.setEulerAngles(EulerAngles(pitch = -50f, yaw = -30f, roll = 0f))
            }
    }
}

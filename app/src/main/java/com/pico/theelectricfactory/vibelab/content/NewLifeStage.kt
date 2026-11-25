package com.pico.theelectricfactory.vibelab.content

import kotlinx.coroutines.flow.first
import androidx.compose.runtime.snapshotFlow
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.pico.spatial.core.container.SpatialViewContent
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.animation.EaseType
import com.pico.spatial.core.math.Vector3
import com.pico.spatial.ui.foundation.content.SpatialView
import com.pico.spatial.ui.foundation.content.SpatialViewAttachments
import com.pico.spatial.ui.foundation.gesture.TargetEntity
import com.pico.spatial.ui.foundation.gesture.detectSpatialDragGesture
import com.pico.spatial.ui.foundation.gesture.detectSpatialTapGesture
import com.pico.spatial.ui.platform.LengthUnit
import com.pico.spatial.ui.platform.LocalPhysicalLengthConverter
import com.pico.theelectricfactory.vibelab.game.BECOMES
import com.pico.theelectricfactory.vibelab.game.Experience
import com.pico.theelectricfactory.vibelab.game.FACTS
import com.pico.theelectricfactory.vibelab.game.Feedback
import com.pico.theelectricfactory.vibelab.game.HomeRules
import com.pico.theelectricfactory.vibelab.game.LEVELS
import com.pico.theelectricfactory.vibelab.game.Lang
import com.pico.theelectricfactory.vibelab.game.Material
import com.pico.theelectricfactory.vibelab.game.SortRound
import com.pico.theelectricfactory.vibelab.game.Step
import com.pico.theelectricfactory.vibelab.game.Txt
import com.pico.theelectricfactory.vibelab.game.level
import com.pico.theelectricfactory.vibelab.theme.LocalLang
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * The whole experience, in the player's room.
 *
 * The rules are [Experience] (the flow) and `SortRound` (a level); this file turns them into the
 * room: which panels show where, what the 3D does at each step, and what taps and drags do. The 3D is
 * event-driven — choreographies start from `LaunchedEffect`s keyed on the step — except during a Sort
 * it round, when a frame loop moves the items (see [SortPlay]).
 *
 * The Stage's origin is at the player's feet, +Y up, −Z where they were facing: all positions are in
 * meters in the room (see Room.kt).
 */
@Composable
fun NewLifeStage() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = remember { context.getSharedPreferences(PREFS, Context.MODE_PRIVATE) }

    var exp by remember { mutableStateOf(Experience()) }
    val step = exp.step
    // Home rules belong to one playthrough: what this run got wrong. They start empty at the title —
    // at launch or after Restart — and are never stored.
    var homeRules by remember { mutableStateOf(HomeRules()) }
    LaunchedEffect(step == Step.Title) { if (step == Step.Title) homeRules = HomeRules() }
    // Builds before this change stored them across sessions; drop what they left behind.
    LaunchedEffect(Unit) { prefs.edit().remove(LEGACY_KEY_HOME_RULES).apply() }
    // Settings, each remembered once the player changes it. The language follows the device's until
    // the player picks one: Chinese on a device in Chinese, English otherwise.
    var musicOn by remember { mutableStateOf(prefs.getBoolean(KEY_MUSIC, true)) }
    var soundsOn by remember { mutableStateOf(prefs.getBoolean(KEY_SOUNDS, true)) }
    var skyOn by remember { mutableStateOf(prefs.getBoolean(KEY_SKY, false)) }
    var lang by remember {
        mutableStateOf(
            prefs.getString(KEY_LANG, null)?.let { saved -> Lang.entries.firstOrNull { it.name == saved } }
                ?: Lang.forDevice(context.resources.configuration.locales[0].toLanguageTag())
        )
    }
    /**
     * The settings panel, in the main panel's place. The title and the ending open it from their own
     * chip; everywhere else the settings orb beside the main panel does, and a round pauses under it.
     */
    var settingsOpen by remember { mutableStateOf(false) }

    val sfx = remember { Sfx(context).also { it.musicEnabled = musicOn; it.effectsEnabled = soundsOn } }
    LaunchedEffect(musicOn) { sfx.musicEnabled = musicOn }
    LaunchedEffect(soundsOn) { sfx.effectsEnabled = soundsOn }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(sfx, lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> sfx.pause()
                Lifecycle.Event.ON_RESUME -> sfx.resume()
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            sfx.release()
        }
    }

    var room by remember { mutableStateOf<Room?>(null) }
    var world by remember { mutableStateOf<Entity?>(null) }
    var titleFormed by remember { mutableStateOf(false) }
    var titleModel by remember { mutableStateOf<TitleModel?>(null) }
    /** The title has loaded (or failed to): only then does the title card come up, never empty. */
    var titleReady by remember { mutableStateOf(false) }
    /** Reuse it: the bins opened so far, and the openings under way, which a step change stops. */
    var opened by remember { mutableStateOf(emptySet<Material>()) }
    val openings = remember { mutableListOf<kotlinx.coroutines.Job>() }
    var mainHeightDp by remember { mutableStateOf(0f) }
    var panels by remember { mutableStateOf<Panels?>(null) }
    val fx = remember { Fx(scope) }

    // Sort it, while a round is on.
    var play by remember { mutableStateOf<SortPlay?>(null) }
    var hud by remember { mutableStateOf(HudState()) }
    val labels = remember { mutableStateListOf<Txt?>(null, null, null) }
    val explained = remember { mutableSetOf<String>() }
    var intro by remember { mutableStateOf(IntroPhase.None) }
    var feedback by remember { mutableStateOf<Feedback?>(null) }
    var feedbackSerial by remember { mutableIntStateOf(0) }
    var feedbackAt by remember { mutableStateOf(Vector3(0f, 0f, 0f)) }
    var pileBuilt by remember { mutableStateOf(false) }
    // Reuse it: whether the bins' entrance is over, so they can be opened and the hint shown.
    var reuseReady by remember { mutableStateOf(false) }


    // Panels are authored in dp but placed in meters; drags arrive in pixels.
    val converter = LocalPhysicalLengthConverter.current
    val metersPerDp = converter.dpToLength(1.dp, LengthUnit.Meters)

    // ---------------------------------------------------------------------------------------
    // Sound: music per chapter, a card sound for every chapter card.
    // ---------------------------------------------------------------------------------------
    // One background loop for the whole experience; the settings' music switch turns it, and only it, off.
    LaunchedEffect(Unit) { sfx.music() }
    LaunchedEffect(step) { if (step is Step.Chapter) sfx.play(Sound.ChapterCard) }

    // ---------------------------------------------------------------------------------------
    // Loading, in stages, in the order the experience needs things, so nobody waits on a model
    // they will not see for minutes: the title (on show now), the pile (Know it), then the bins
    // (Sort it) and the recycled objects (Reuse it) while the player is busy. Each joins the scene
    // as soon as it is in; a step that needs a later stage waits for it (Room.ready).
    // Nothing else loads while the title's intro plays, so it runs smooth: the room starts once the
    // title has formed (the title card and two more cards come before the pile is needed).
    // ---------------------------------------------------------------------------------------
    LaunchedEffect(world) {
        val w = world ?: return@LaunchedEffect
        // The shaders compile in the background while the title loads (see Shaders.warmUp).
        val shadersWarm = launch(kotlinx.coroutines.Dispatchers.Default) { Shaders.warmUp() }
        val t = TitleModel.load(context.assets)
        shadersWarm.join()
        if (t != null) {
            t.root.enabled = false
            w.addChild(t.root)
            titleModel = t
        } else {
            titleFormed = true // no model: the panel's elements come in anyway
        }
        titleReady = true
        snapshotFlow { titleFormed }.first { it }
        val r = Room.start(context)
        w.addChild(r.root)
        sfx.attach(r.fx)
        room = r
        r.loadRest()
    }

    // A panel over the room (the settings, the level picker) takes every click: nothing 3D does.
    LaunchedEffect(room, settingsOpen, exp.levelsOpen) { room?.covered = settingsOpen || exp.levelsOpen }

    // The immersive sky (Settings): made the first time it is wanted, then only shown and hidden.
    var sky by remember { mutableStateOf<Sky?>(null) }
    LaunchedEffect(world, skyOn) {
        val w = world ?: return@LaunchedEffect
        if (skyOn && sky == null) sky = Sky.create()?.also { w.addChild(it.root) }
        sky?.show(skyOn)
    }

    // ---------------------------------------------------------------------------------------
    // The 3D at each step.
    // ---------------------------------------------------------------------------------------
    LaunchedEffect(room, step) {
        val r = room ?: return@LaunchedEffect
        r.ready(step)
        // Every step starts from zero: whatever the last one left running or open is undone first.
        openings.forEach { it.cancel() }
        openings.clear()
        if (step != Step.ReuseIt) opened = emptySet()
        r.resetBins()
        // What each step shows, set outright rather than left over from the step before, so every
        // step lands on the same scene however it was reached. Only the exits animate: the pile
        // shrinks away as chapter 2 starts, and the bins fade out for the ending.
        val pileStays = step == Step.KnowIt || step == Step.Chapter(2)
        if (!pileStays) {
            r.hidePile()
            pileBuilt = false
        }
        val sortStep = step is Step.LevelCard || step is Step.LevelIntro || step is Step.Playing || step is Step.LevelResult
        if (!sortStep && step != Step.ReuseIt && step != Step.Ending) r.showBins(emptySet())
        if (step != Step.ReuseIt) reuseReady = false
        when (step) {
            Step.Title, Step.Purpose, is Step.Chapter -> {
                // Sort it has no pile: the items just appear. It goes as chapter 2's card comes up.
                // The stage's scope, not this effect's, so leaving the step does not cut it short.
                if (step is Step.Chapter && step.number == 2) r.clearPile(scope)
            }
            Step.KnowIt -> {
                if (!pileBuilt) {
                    pileBuilt = true
                    r.buildPile(sfx)
                }
                r.pileTappable(!exp.showMovingOn)
            }
            Step.HowToGrab -> r.showBins(emptySet())
            is Step.LevelCard -> {
                val before = if (step.level == 1) emptyList() else level(step.level - 1).bins
                r.showBins(before, scope = scope)
            }
            is Step.LevelIntro -> {
                val lvl = level(step.level)
                // The row re-centres for the new set: the bins already there slide over, and the new
                // ones pop in at their places.
                r.showBins(lvl.bins - lvl.newBins.toSet(), layoutFor = lvl.bins, scope = scope)
                intro = IntroPhase.Bins
                for (m in lvl.newBins) {
                    sfx.play(Sound.ItemSpawn, at = r.binSpot(m) + Vector3(0f, BIN_HEIGHT, 0f))
                    launch { r.popBin(m) }
                    delay(250)
                }
                delay(900)
                if (lvl.newBins.size == 1) {
                    intro = IntroPhase.Card
                    delay(3000)
                }
                intro = IntroPhase.Ready
                delay(900)
                intro = IntroPhase.Go
                sfx.play(Sound.Go)
                delay(800)
                intro = IntroPhase.None
                exp = exp.go()
            }
            is Step.Playing -> {
                val lvl = level(step.level)
                r.showBins(lvl.bins, scope = scope)
                val round = SortRound(lvl, explained = explained)
                val p =
                    SortPlay(r, fx, sfx, this, scope, round) { shown, at ->
                        feedback = shown
                        feedbackAt = at
                        feedbackSerial++
                    }
                play = p
                try {
                    var last = withFrameMillis { it }
                    var hidden = false
                    while (!round.isOver) {
                        val now = withFrameMillis { it }
                        // Under the level picker or the settings the round is paused and out of sight:
                        // the clock stops, and the items, their names and the bins are hidden until "Back".
                        val pausedNow = exp.levelsOpen || settingsOpen
                        if (pausedNow != hidden) {
                            if (pausedNow) play?.release()
                            hidden = pausedNow
                            r.items.enabled = !hidden
                            p.setPaused(hidden)
                            lvl.bins.forEach { m -> r.bins[m]?.root?.enabled = !hidden }
                            if (hidden) {
                                labels.indices.forEach { labels[it] = null }
                                panels?.labels?.forEach { it.enabled = false }
                            }
                        }
                        if (hidden) {
                            last = now
                            continue
                        }
                        p.frame((now - last).coerceAtMost(100))
                        last = now
                        hud = HudState(round.sorted, lvl.goal, ((round.remainingMs + 999) / 1000).toInt())
                        panels?.placeLabels(p, labels)
                    }
                    val result = round.result()
                    if (result.learned.isNotEmpty()) {
                        homeRules.record(result.learned)
                    }
                    sfx.play(if (result.passed) Sound.LevelPass else Sound.LevelMissed)
                    if (result.passed) fx.confetti(r.fx, Vector3(0f, 1.0f, -1.0f), 0.8f, lvl.bins.flatMap { it.fxColors().take(2) })
                    exp = exp.finishRound(result)
                } finally {
                    r.items.enabled = true
                    p.clear()
                    play = null
                    labels.indices.forEach { labels[it] = null }
                }
            }
            is Step.LevelResult -> r.showBins(level(step.result.level).bins, scope = scope)
            Step.ReuseIt -> {
                // The bins come back to their places and the recycling happens inside them; only then
                // can they be opened, and the hint says so.
                reuseReady = false
                r.reuseMagic(fx, sfx, scope)
                reuseReady = true
            }
            Step.Ending -> r.clearForEnding(scope)
            Step.HomeRules -> Unit
        }
    }


    // Know it: the open layer grows a little, and after a minute idle the moving-on panel offers itself.
    LaunchedEffect(room, exp.openFact) { room?.highlightLayer(exp.openFact) }
    LaunchedEffect(step, exp.factsRead, exp.openFact) {
        if (step == Step.KnowIt && exp.canMoveOn) {
            delay(Experience.IDLE_MS)
            exp = exp.idle()
        }
    }

    // Reuse it: a newly tapped bin opens. On the stage's scope, so tapping the next bin does not cut
    // the previous one's animation short.
    LaunchedEffect(room, exp.explored) {
        val r = room ?: return@LaunchedEffect
        if (exp.explored.isEmpty()) opened = emptySet()
        for (m in exp.explored - opened) {
            opened = opened + m
            openings += scope.launch { r.openBin(m, fx, sfx) }
        }
    }

    // A feedback banner rises a little and goes after 1.6 s, or 2.4 s when it has a reason line.
    LaunchedEffect(feedbackSerial) {
        val f = feedback ?: return@LaunchedEffect
        val entity = panels?.feedback ?: return@LaunchedEffect
        entity.place(feedbackAt)
        entity.faceOrigin()
        launch { entity.animate(0.4f) { position(feedbackAt + Vector3(0f, 0.06f, 0f), 0.4f, EaseType.EASE_OUT, from = feedbackAt) } }
        delay(if (f.line != null) 2400 else 1600)
        feedback = null
    }

    // ---------------------------------------------------------------------------------------
    // Which panels show.
    // ---------------------------------------------------------------------------------------
    // A step change closes the settings — they belong to the card they were opened over — except the
    // countdown turning into play: a round that starts under the settings simply waits, paused.
    LaunchedEffect(step) { if (step !is Step.Playing) settingsOpen = false }
    val main =
        if (settingsOpen) settingsContent()
        else if (exp.levelsOpen) levelPicker(exp)
        else mainContentFor(exp, intro).takeIf { step != Step.Title || titleReady }
    val headlineOn = step == Step.KnowIt
    val factOn = step == Step.KnowIt && exp.openFact != null
    val hudOn = step is Step.Playing && !exp.levelsOpen && !settingsOpen
    // The title and the ending carry their own settings chip; everywhere else, the orb.
    val orbOn = titleFormed && !settingsOpen && step != Step.Title && step != Step.Ending
    val binIntro = (step as? Step.LevelIntro)?.let { level(it.level).newBins.singleOrNull() }?.takeIf { intro == IntroPhase.Card }
    val reuseOn = step == Step.ReuseIt && reuseReady
    val becomesOpen = exp.openBin.takeIf { step == Step.ReuseIt }

    val mainStill = rememberStillOn(main != null)
    val headlineStill = rememberStillOn(headlineOn)
    val factStill = rememberStillOn(factOn)
    val hudStill = rememberStillOn(hudOn)
    val orbStill = rememberStillOn(orbOn)
    val feedbackStill = rememberStillOn(feedback != null)
    val binIntroStill = rememberStillOn(binIntro != null)
    val reuseStill = rememberStillOn(reuseOn)
    val becomesStill = rememberStillOn(becomesOpen != null)

    // The 3D title sits in the slot at the top of the title panel: once the panel has been measured,
    // its centre is half the panel's height up from the panel's centre, less the padding and half
    // the slot. The intro plays once, the first time the title is on show; then it idles.
    var titlePlayed by remember { mutableStateOf(false) }
    LaunchedEffect(titleModel, mainHeightDp, step == Step.Title, settingsOpen) {
        val t = titleModel ?: return@LaunchedEffect
        if (step != Step.Title || mainHeightDp <= 0f) return@LaunchedEffect
        val up = (mainHeightDp / 2 - BLEED.value - TITLE_SLOT_TOP.value - TITLE_SLOT_HEIGHT.value / 2) * metersPerDp
        // The settings panel takes the title panel's place, and has no slot for the title.
        if (settingsOpen) return@LaunchedEffect
        t.fitTo(MAIN_PANEL_AT + Vector3(0f, up, TITLE_IN_FRONT), TITLE_SLOT_WIDTH.value * metersPerDp)
        if (!titlePlayed) {
            titlePlayed = true
            // The panel pops in first (a squash-and-stretch spring); the letters only start once it
            // has opened to full size, so the title never shows outside a panel still growing.
            delay(TITLE_AFTER_PANEL_MS)
            // An animation started on an entity that is not yet on show does not play, so the
            // title is switched on here and given a couple of frames before its intro starts.
            t.root.enabled = true
            repeat(TITLE_WARMUP_FRAMES) { withFrameMillis { } }
            scope.launch {
                try { t.play() } finally { titleFormed = true }
            }
        }
    }

    // Know it's "?" tiles: on with the headline, and checked off as the facts are read.
    LaunchedEffect(headlineOn, room) { room?.showFacts(headlineOn) }
    LaunchedEffect(exp.factsRead, room) { room?.markRead(exp.factsRead) }
    // The open fact's card goes beside the pile at its layer's height.
    LaunchedEffect(panels, room, exp.openFact) {
        val m = exp.openFact ?: return@LaunchedEffect
        val at = room?.factCardAt(m) ?: return@LaunchedEffect
        panels?.fact?.apply {
            place(at)
            faceOrigin()
        }
    }
    // While "Now let's sort it" is up, it stands in front of the pile: only its buttons take taps, so a
    // tap on "Let's sort" cannot open a layer behind it. "Keep exploring" gives the pile back.
    LaunchedEffect(exp.showMovingOn, room) { if (step == Step.KnowIt) room?.pileTappable(!exp.showMovingOn) }

    // Place the cards that follow something: the open fact, the bin intro card, the becomes card.
    LaunchedEffect(panels, becomesOpen) {
        val m = becomesOpen ?: return@LaunchedEffect
        val spot = room?.binSpot(m) ?: return@LaunchedEffect
        // Over its bin, above what rose out of it, and a little toward the player.
        panels?.becomes?.apply {
            place(Vector3(spot.x * 0.8f, 1.25f, spot.z + 0.3f))
            faceOrigin()
        }
    }
    LaunchedEffect(panels, binIntro) {
        val m = binIntro ?: return@LaunchedEffect
        panels?.binIntro?.apply {
            place((room?.binSpot(m) ?: return@LaunchedEffect) * 0.85f + Vector3(0f, 0.95f, 0f))
            faceOrigin()
        }
    }

    // ---------------------------------------------------------------------------------------
    // Actions.
    // ---------------------------------------------------------------------------------------
    val actions =
        Actions(
            musicOn = musicOn,
            soundsOn = soundsOn,
            skyOn = skyOn,
            lang = lang,
            titleFormed = titleFormed,
            toggleMusic = {
                musicOn = !musicOn
                prefs.edit().putBoolean(KEY_MUSIC, musicOn).apply()
            },
            toggleSky = {
                skyOn = !skyOn
                prefs.edit().putBoolean(KEY_SKY, skyOn).apply()
            },
            toggleSounds = {
                soundsOn = !soundsOn
                // Applied now, not on the next frame, so the switch's own tap is heard turning on.
                sfx.effectsEnabled = soundsOn
                prefs.edit().putBoolean(KEY_SOUNDS, soundsOn).apply()
            },
            pickLang = { picked ->
                lang = picked
                prefs.edit().putString(KEY_LANG, picked.name).apply()
            },
            settings = { open -> settingsOpen = open },
            update = { exp = it(exp) },
            exit = { context.findActivity()?.finishAndRemoveTask() },
        )

    CompositionLocalProvider(LocalTapSound provides { sfx.play(Sound.Tap) }, LocalLang provides lang) {
        SpatialView(
            modifier =
                Modifier.fillMaxSize()
                    .pointerInput(Unit) {
                        // Taps on the pile's layers (Know it) and the bins (Reuse it).
                        detectSpatialTapGesture(context, TargetEntity.any { it.tappableMaterial() != null }) { tap ->
                            if (settingsOpen || exp.levelsOpen) return@detectSpatialTapGesture
                            val (kind, m) = tap.targetEntity?.tappableMaterial() ?: return@detectSpatialTapGesture
                            when (kind) {
                                TapKind.Layer -> {
                                    if (exp.showMovingOn) return@detectSpatialTapGesture
                                    if (exp.openFact != m) sfx.play(Sound.FactOpen, at = room?.pile?.bubbleSpots?.get(m))
                                    exp = exp.tapFact(m)
                                }
                                TapKind.Bin -> exp = exp.tapBin(m)
                            }
                        }
                    }
                    .pointerInput(metersPerDp) {
                        // Grabbing items in Sort it. Deltas come in pixels: px → dp → meters, and the
                        // view's Y points down where the room's points up.
                        val perPx = metersPerDp / density
                        detectSpatialDragGesture(
                            context,
                            TargetEntity.any { it.getName().startsWith("item_") || it.getParent()?.getName()?.startsWith("item_") == true },
                            // Never under a panel: the settings and the level picker take every click.
                            onDragStart = { _, value -> if (!exp.levelsOpen && !settingsOpen) value.targetEntity?.let { play?.grab(it) } },
                            onDragEnd = { play?.release() },
                            onDragCancel = { play?.release() },
                        ) { value ->
                            val d = value.dragAmount
                            play?.move(Vector3(d.x * perPx, -d.y * perPx, d.z * perPx * DRAG_DEPTH_SIGN))
                        }
                    },
            update = { _, _ ->
                // `this.` because main, hud, feedback and binIntro are also locals of the stage.
                panels?.apply {
                    this.main.enabled = mainStill.value
                    headline.enabled = headlineStill.value
                    fact.enabled = factStill.value
                    this.hud.enabled = hudStill.value
                    this.feedback.enabled = feedbackStill.value
                    this.binIntro.enabled = binIntroStill.value
                    orb.enabled = orbStill.value
                    reuse.enabled = reuseStill.value
                    becomes.enabled = becomesStill.value
                }
                // On only once the intro has placed it and started: never early, in the wrong place.
                titleModel?.root?.let { it.enabled = step == Step.Title && titlePlayed && !settingsOpen }
            },
            initial = { content, attachments ->
                // Panels first, so the title shows at once; the room builds behind it, a piece at a
                // time, and joins the scene when it is complete.
                panels = Panels.place(content, attachments)
                // Nothing 3D is loaded here, so the panels show at once: the 3D loads in stages
                // under this root (see the effect on `world`).
                world = Entity().also { content.addEntity(it) }
            },
            attachments = {
                AttachmentPanel(id = MAIN_ID) {
                    // Measured, so the 3D title can be placed in the title panel's slot.
                    val density = androidx.compose.ui.platform.LocalDensity.current
                    androidx.compose.foundation.layout.Box(
                        Modifier.onSizeChanged { mainHeightDp = with(density) { it.height.toDp().value } }
                    ) {
                        // Each new card fades in on its own; the key restarts the fade when the card changes.
                        key(main?.key) { PopInOut(main != null) { main?.content?.invoke(actions, exp, homeRules) } }
                    }
                }
                AttachmentPanel(id = HEADLINE_ID) {
                    PopInOut(headlineOn) { HeadlinePanel(exp.factsRead.size, exp.canMoveOn) { exp = exp.toSorting() } }
                }
                AttachmentPanel(id = FACT_ID) {
                    val m = exp.openFact
                    // Keyed by the fact, so a new one pops in afresh at its own height.
                    key(m) { PopInOut(factOn) { if (m != null) FactCard(m, FACTS.getValue(m).text) { exp = exp.closeFact() } } }
                }
                AttachmentPanel(id = HUD_ID) {
                    PopInOut(hudOn) { Hud(hud.level(step), hud.sorted, hud.goal, hud.seconds) {
                            // Whatever is in hand drops back into the air before the round pauses.
                            play?.release()
                            exp = exp.openLevels()
                        } }
                }
                AttachmentPanel(id = FEEDBACK_ID) {
                    feedback?.let { f -> key(feedbackSerial) { PopInOut(true) { FeedbackBanner(f) } } }
                }
                AttachmentPanel(id = BIN_INTRO_ID) {
                    val m = binIntro
                    PopInOut(m != null) {
                        if (m != null) BinIntroCard(m, level((step as? Step.LevelIntro)?.level ?: 1).binHint?.text.orEmpty())
                    }
                }
                for (slot in ITEM_SLOTS.indices) {
                    AttachmentPanel(id = labelId(slot)) { labels[slot]?.let { ItemLabel(it.text) } }
                }
                AttachmentPanel(id = REUSE_ID) {
                    PopInOut(reuseOn && !exp.allExplored) { ReuseProgressPanel(exp.explored.size, showHint = exp.explored.isEmpty()) }
                }
                AttachmentPanel(id = BECOMES_ID) {
                    val m = becomesOpen
                    PopInOut(m != null) {
                        if (m != null) BECOMES.getValue(m).let { BecomesCard(m, it.title.text, it.body.text) }
                    }
                }
                AttachmentPanel(id = ORB_ID) {
                    PopInOut(orbOn) { SettingsOrb { settingsOpen = true } }
                }
            },
        )
    }
}

// -------------------------------------------------------------------------------------------
// The main panel: one attachment whose content follows the step.
// -------------------------------------------------------------------------------------------

/** The settings and callbacks the main panel's cards need, in one place. */
private class Actions(
    val musicOn: Boolean,
    val soundsOn: Boolean,
    val skyOn: Boolean,
    val lang: Lang,
    val titleFormed: Boolean,
    val toggleMusic: () -> Unit,
    val toggleSounds: () -> Unit,
    val toggleSky: () -> Unit,
    val pickLang: (Lang) -> Unit,
    val settings: (open: Boolean) -> Unit,
    val update: ((Experience) -> Experience) -> Unit,
    val exit: () -> Unit,
)

private class MainContent(val key: Any, val content: @Composable (Actions, Experience, HomeRules) -> Unit)

/** The settings, over the title or the ending. */
private fun settingsContent(): MainContent =
    MainContent("settings") { a, _, _ ->
        SettingsPanel(a.musicOn, a.soundsOn, a.skyOn, a.lang, a.toggleMusic, a.toggleSounds, a.toggleSky, a.pickLang, a.exit) { a.settings(false) }
    }

/** The level picker, over a paused round. */
private fun levelPicker(exp: Experience): MainContent {
    val current = (exp.step as? Step.Playing)?.level ?: 1
    return MainContent("levels") { a, e, _ ->
        LevelSelectPanel(current, e.stars, e.unlockedThrough, { n -> a.update { it.chooseLevel(n) } }, { a.update { it.closeLevels() } })
    }
}

private fun mainContentFor(exp: Experience, intro: IntroPhase): MainContent? =
    when (val step = exp.step) {
        Step.Title -> MainContent(step) { a, _, _ -> TitlePanel(a.titleFormed, { a.settings(true) }) { a.update { it.start() } } }
        Step.Purpose -> MainContent(step) { a, _, _ -> PurposePanel { a.update { it.begin() } } }
        is Step.Chapter -> MainContent(step) { a, _, _ -> ChapterPanel(step.number) { a.update { it.enterChapter() } } }
        Step.KnowIt ->
            if (exp.showMovingOn) {
                MainContent("moving_on") { a, e, _ -> MovingOnPanel(e.factsRead.size, { a.update { it.toSorting() } }, { a.update { it.keepExploring() } }) }
            } else null
        Step.HowToGrab -> MainContent(step) { a, _, _ -> HowToGrabPanel { a.update { it.understoodGrab() } } }
        is Step.LevelCard -> MainContent(step) { a, e, _ -> LevelCardPanel(level(step.level), e.stars, e.unlockedThrough, { a.update { it.startLevel() } }, { n -> a.update { it.chooseLevel(n) } }) }
        is Step.LevelIntro ->
            when (intro) {
                IntroPhase.Ready -> MainContent("ready") { _, _, _ -> ReadyGoPanel(go = false) }
                IntroPhase.Go -> MainContent("go") { _, _, _ -> ReadyGoPanel(go = true) }
                else -> null
            }
        is Step.Playing -> null
        is Step.LevelResult ->
            MainContent(step) { a, _, _ ->
                ResultPanel(step.result, step.result.level == LEVELS.size, { a.update { it.continueAfterResult() } }, { a.update { it.replayLevel() } })
            }
        Step.ReuseIt -> if (exp.allExplored) MainContent("reuse_done") { a, _, _ -> ReuseFinishPanel { a.update { it.finishReuse() } } } else null
        Step.Ending -> MainContent(step) { a, _, _ -> EndingPanel({ a.update { it.showHomeRules() } }, { a.update { it.restart() } }, a.exit, { a.settings(true) }) }
        Step.HomeRules -> MainContent(step) { a, _, rules -> LearningsNote(rules.top()) { a.update { it.closeHomeRules() } } }
    }

// -------------------------------------------------------------------------------------------
// Attachments: ids, placement and the per-frame item labels.
// -------------------------------------------------------------------------------------------

/** Every attachment's entity, placed once when the Stage opens. */
private class Panels(
    val main: Entity,
    val headline: Entity,
    val fact: Entity,
    val hud: Entity,
    val feedback: Entity,
    val binIntro: Entity,
    val reuse: Entity,
    val becomes: Entity,
    val orb: Entity,
    val labels: List<Entity>,
) {
    /** Puts each slot's name label over its item, and sets the label's text. */
    fun placeLabels(play: SortPlay, texts: MutableList<Txt?>) {
        for (slot in labels.indices) {
            val a = play.inSlot(slot)
            val text = a?.takeIf { !it.busy }?.item?.name
            if (texts[slot] != text) texts[slot] = text
            labels[slot].enabled = text != null
            if (a != null) {
                labels[slot].place(a.entity.position + Vector3(0f, 0.17f, 0f))
                labels[slot].faceOrigin()
            }
        }
    }

    companion object {
        fun place(content: SpatialViewContent, attachments: SpatialViewAttachments): Panels {
            fun add(id: String, at: Vector3, pitch: Float = 0f): Entity {
                val e = checkNotNull(attachments.entity(id = id)) { "attachment panel '$id' is missing" }
                e.place(at)
                e.faceOrigin(pitch = pitch)
                e.enabled = false
                content.addEntity(e)
                return e
            }
            return Panels(
                main = add(MAIN_ID, MAIN_PANEL_AT),
                headline = add(HEADLINE_ID, HEADLINE_AT),
                fact = add(FACT_ID, FACT_CARD_AT),
                hud = add(HUD_ID, HUD_AT, pitch = HUD_PITCH),
                feedback = add(FEEDBACK_ID, LAST_TEN_AT),
                binIntro = add(BIN_INTRO_ID, MAIN_PANEL_AT),
                reuse = add(REUSE_ID, REUSE_PILL_AT),
                becomes = add(BECOMES_ID, MAIN_PANEL_AT),
                orb = add(ORB_ID, SETTINGS_ORB_AT),
                labels = ITEM_SLOTS.indices.map { add(labelId(it), ITEM_SLOTS[it]) },
            )
        }
    }
}

private const val MAIN_ID = "main"
private const val HEADLINE_ID = "headline"
private const val FACT_ID = "fact"
private const val HUD_ID = "hud"
private const val FEEDBACK_ID = "feedback"
private const val BIN_INTRO_ID = "bin_intro"
private const val REUSE_ID = "reuse_progress"
private const val BECOMES_ID = "becomes"
private const val ORB_ID = "settings_orb"

/**
 * The settings orb: low beside the main panel's left edge, where a hand finds it without reaching,
 * and clear of the column the Sort it items fall through (|x| < 0.35 m behind the bins).
 */
private val SETTINGS_ORB_AT = Vector3(-0.66f, 1.08f, -1.24f)

/** How far the 3D title's middle stands in front of the title panel: half its depth (~2 cm) and a little more, so its back clears the panel. */
private const val TITLE_IN_FRONT = 0.034f

/** How long the title panel's own entrance takes to reach full size, before the letters come in. */
private const val TITLE_AFTER_PANEL_MS = 450L

/** Frames the title is on show, its letters still specks, before the intro starts: time to settle. */
private const val TITLE_WARMUP_FRAMES = 8




private fun labelId(slot: Int) = "item_label_$slot"

// -------------------------------------------------------------------------------------------
// Small pieces.
// -------------------------------------------------------------------------------------------

private enum class IntroPhase { None, Bins, Card, Ready, Go }

private data class HudState(val sorted: Int = 0, val goal: Int = 1, val seconds: Int = 0) {
    fun level(step: Step): Int = (step as? Step.Playing)?.level ?: 1
}

private enum class TapKind { Layer, Bin }

/** What a tapped entity stands for: a pile layer or a bin, by its node name or a parent's. */
private fun Entity.tappableMaterial(): Pair<TapKind, Material>? {
    var e: Entity? = this
    repeat(3) {
        val name = e?.getName().orEmpty()
        materialAfter(name, "pile_layer_")?.let { return TapKind.Layer to it }
        materialAfter(name, "fact_")?.let { return TapKind.Layer to it }
        materialAfter(name, "bin_")?.let { return TapKind.Bin to it }
        e = e?.getParent()
    }
    return null
}

private fun materialAfter(name: String, prefix: String): Material? =
    if (name.startsWith(prefix)) Material.entries.firstOrNull { it.name.lowercase() == name.removePrefix(prefix) } else null

/**
 * True while a panel is on show *or* still fading out, so its entity is not switched off in the middle
 * of the fade. Turning on is immediate; turning off waits [PANEL_FADE_MS].
 */
@Composable
private fun rememberStillOn(visible: Boolean): State<Boolean> {
    val on = remember { mutableStateOf(visible) }
    LaunchedEffect(visible) {
        if (visible) on.value = true
        else {
            delay(PANEL_FADE_MS.toLong())
            on.value = false
        }
    }
    return on
}

private tailrec fun Context.findActivity(): Activity? =
    when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.findActivity()
        else -> null
    }

/**
 * Which way a drag's depth runs. Compose's Z points out of the view toward the player, which is the
 * room's +Z for content in front of them (−1 would invert it: pulling an item toward you would
 * push it away).
 */
private const val DRAG_DEPTH_SIGN = 1f

private const val PREFS = "new_life"
private const val LEGACY_KEY_HOME_RULES = "home_rules"
/** Off by default; the settings remember the player's choice. */
private const val KEY_MUSIC = "music_on"

/** On by default: every sound but the music. */
private const val KEY_SOUNDS = "sounds_on"

/** The immersive sky; off by default, since it hides the player's room. */
private const val KEY_SKY = "sky_on"

/** The language the player picked, by [Lang] name; absent until they pick one. */
private const val KEY_LANG = "language"

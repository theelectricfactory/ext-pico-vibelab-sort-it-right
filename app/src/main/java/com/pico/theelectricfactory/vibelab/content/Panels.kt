package com.pico.theelectricfactory.vibelab.content

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.style.TextAlign
import com.pico.theelectricfactory.vibelab.R
import com.pico.theelectricfactory.vibelab.game.Copy
import com.pico.theelectricfactory.vibelab.game.LEVELS
import com.pico.theelectricfactory.vibelab.game.Lang
import com.pico.theelectricfactory.vibelab.game.Level
import com.pico.theelectricfactory.vibelab.game.Material
import com.pico.theelectricfactory.vibelab.game.PILE_KG
import com.pico.theelectricfactory.vibelab.game.RoundResult

/*
 * The panels' content, one composable per screen of the design (numbered in the comments). Nothing here sets a
 * colour, a size or a modifier chain: that all comes from PanelStyle.kt.
 */

/**
 * 01 · Title. The 3D title forms in the slot first; once it has ([titleFormed]), the tagline, the
 * button and the way into the settings pop in one after the other.
 */
@Composable
internal fun TitlePanel(titleFormed: Boolean, onSettings: () -> Unit, onStart: () -> Unit) {
    SlPanel {
        TitleSlot()
        PopInOut(titleFormed, contained = true) { Body(Copy.tagline.text) }
        PopInOut(titleFormed, delayMs = TITLE_ELEMENT_STAGGER_MS, contained = true) { SlButton(Copy.letsBegin.text, onStart) }
        PopInOut(titleFormed, delayMs = 2 * TITLE_ELEMENT_STAGGER_MS, contained = true) { SettingsChip(onSettings) }
    }
}

/**
 * Settings, from the title or the ending, in the main panel's place: the music, the sound effects and
 * the language. Every change applies at once and is remembered.
 */
@Composable
internal fun SettingsPanel(
    musicOn: Boolean,
    soundsOn: Boolean,
    skyOn: Boolean,
    lang: Lang,
    onToggleMusic: () -> Unit,
    onToggleSounds: () -> Unit,
    onToggleSky: () -> Unit,
    onLang: (Lang) -> Unit,
    onQuit: () -> Unit,
    onBack: () -> Unit,
) {
    SlPanel(width = fig(820f), gap = fig(24f)) {
        Headline(Copy.settings.text)
        SettingSwitch(R.drawable.ic_sl_music, Copy.music.text, musicOn, onToggleMusic)
        SettingSwitch(R.drawable.ic_sl_sound, Copy.sounds.text, soundsOn, onToggleSounds)
        SettingSwitch(R.drawable.ic_sl_sky, Copy.sky.text, skyOn, onToggleSky)
        LanguagePicker(Copy.language.text, Copy.languageNames, lang, onLang)
        SlButton(Copy.back.text, onBack)
        QuitGameRow(Copy.quitGame.text, Copy.quitConfirm.text, onQuit)
    }
}

/** How far apart the title panel's elements pop in. */
private const val TITLE_ELEMENT_STAGGER_MS = 140

/** 02 · Purpose. */
@Composable
internal fun PurposePanel(onContinue: () -> Unit) {
    SlPanel(horizontalAlignment = Alignment.Start) {
        Eyebrow(Copy.beforeWeStart.text)
        Headline(Copy.whyWeAreHere.text, TextAlign.Start)
        Body(Copy.purpose.text, TextAlign.Start)
        SlButton(Copy.letsGo.text, onContinue)
    }
}

/** 04 · Chapter cards: one component, three instances. */
@Composable
internal fun ChapterPanel(number: Int, onGo: () -> Unit) {
    when (number) {
        1 -> ChapterCard(1, Copy.chapter1.text, Copy.chapter1Body.text, Copy.showMe.text, onGo)
        2 -> ChapterCard(2, Copy.chapter2.text, Copy.chapter2Body.text, Copy.letsSort.text, onGo)
        else -> ChapterCard(3, Copy.chapter3.text, Copy.chapter3Body.text, Copy.showMeHow.text, onGo)
    }
}

/** 05 · Headline card, floating over the pile. Offers "Let's sort" once three facts are read. */
@Composable
internal fun HeadlinePanel(factsRead: Int, canMoveOn: Boolean, onSort: () -> Unit) {
    SlPanel(gap = fig(24f)) {
        Eyebrow(Copy.chapter1.text)
        Headline(Copy.oneYear.text)
        BigWord(Copy.aboutKg(PILE_KG).text)
        Row(horizontalArrangement = Arrangement.spacedBy(fig(16f)), verticalAlignment = Alignment.CenterVertically) {
            SlIcon(R.drawable.ic_sl_hand, fig(48f), RIM_MINT)
            SmallText(Copy.tapThePile.text, INK)
        }
        SlPill(Copy.factsRead(factsRead, Material.entries.size).text)
        if (canMoveOn) SlButton(Copy.letsSort.text, onSort, style = ButtonStyle.Secondary)
    }
}

/** 07 · Moving on. */
@Composable
internal fun MovingOnPanel(factsRead: Int, onSort: () -> Unit, onKeepExploring: () -> Unit) {
    SlPanel(width = fig(820f)) {
        SlPill(Copy.factsRead(factsRead, Material.entries.size).text)
        Headline(Copy.nowLetsSort.text)
        ButtonRow {
            SlButton(Copy.letsSort.text, onSort)
            SlButton(Copy.keepExploring.text, onKeepExploring, style = ButtonStyle.Secondary)
        }
    }
}

/** 09 · How to grab. Both rows, since the active input is not known up front. */
@Composable
internal fun HowToGrabPanel(onReady: () -> Unit) {
    SlPanel(horizontalAlignment = Alignment.Start) {
        Headline(Copy.howToGrab.text, TextAlign.Start)
        GrabRow(R.drawable.ic_sl_hand, Copy.hands.text, Copy.handsHow.text)
        GrabRow(R.drawable.ic_sl_controller, Copy.controllers.text, Copy.controllersHow.text)
        Body(Copy.itemsSink.text, TextAlign.Start, MUTED)
        SlButton(Copy.gotIt.text, onReady)
    }
}

@Composable
private fun GrabRow(icon: Int, title: String, text: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(fig(28f)), verticalAlignment = Alignment.CenterVertically) {
        SlIcon(icon, fig(60f), RIM_MINT)
        Column(verticalArrangement = Arrangement.spacedBy(fig(4f))) {
            Eyebrow(title)
            Body(text, TextAlign.Start, INK)
        }
    }
}

/** 08 · Level card: the new bin, the goal, and every level's tile. */
@Composable
internal fun LevelCardPanel(level: Level, stars: Map<Int, Int>, unlockedThrough: Int, onStart: () -> Unit, onPick: (Int) -> Unit) {
    SlPanel {
        Eyebrow(Copy.level(level.number).text)
        if (level.newBins.isNotEmpty()) {
            Row(horizontalArrangement = Arrangement.spacedBy(fig(16f)), verticalAlignment = Alignment.CenterVertically) {
                level.newBins.forEach { MaterialTile(it, fig(112f)) }
            }
        } else {
            SlIcon(R.drawable.ic_sl_sparkle, fig(96f), STREAK)
        }
        Body(level.intro.text, color = INK)
        Row(horizontalArrangement = Arrangement.spacedBy(fig(16f)), verticalAlignment = Alignment.CenterVertically) {
            SlIcon(R.drawable.ic_sl_timer, fig(44f), RIM_MINT)
            SmallText(Copy.goal(level.goal, level.seconds).text, INK)
        }
        SlButton(Copy.start.text, onStart)
        // The card is its own level picker: any unlocked level in the row can be tapped.
        LevelRow(level.number, stars, unlockedThrough, onPick)
    }
}

/** The six levels in a row: the current one lit, the unlocked ones tappable, the rest locked. */
@Composable
private fun LevelRow(current: Int, stars: Map<Int, Int>, unlockedThrough: Int, onPick: (Int) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(fig(12f))) {
        LEVELS.forEach { l ->
            val state =
                when {
                    l.number == current -> TileState.Current
                    l.number <= unlockedThrough -> TileState.Done
                    else -> TileState.Locked
                }
            LevelTile(l.number, state, stars[l.number] ?: 0) { onPick(l.number) }
        }
    }
}

/** 12b - The level picker, over a paused round: every level, its stars, and which can be played. */
@Composable
internal fun LevelSelectPanel(current: Int, stars: Map<Int, Int>, unlockedThrough: Int, onPick: (Int) -> Unit, onBack: () -> Unit) {
    SlPanel {
        Eyebrow(Copy.chapter2.text)
        Headline(Copy.chooseLevel.text)
        LevelRow(current, stars, unlockedThrough, onPick)
        SmallText(Copy.clearToUnlock.text, MUTED)
        SlButton(Copy.back.text, onBack, style = ButtonStyle.Secondary)
    }
}

/** 10 · Level introduction: the small card beside the new bin. */
@Composable
internal fun BinIntroCard(material: Material, line: String) {
    SlPanel(width = fig(560f), padding = fig(30f), gap = fig(12f), horizontalAlignment = Alignment.Start) {
        Row(horizontalArrangement = Arrangement.spacedBy(fig(20f)), verticalAlignment = Alignment.CenterVertically) {
            MaterialTile(material, fig(80f))
            Column {
                Headline(Copy.newBin(material.label).text, TextAlign.Start)
                SmallText(line, INK, TextAlign.Start)
            }
        }
    }
}

/** 10b · Ready? Go! */
@Composable
internal fun ReadyGoPanel(go: Boolean) {
    CountdownWord((if (go) Copy.go else Copy.ready).text)
}

/** 13 · Result card, passed or missed. */
@Composable
internal fun ResultPanel(result: RoundResult, isLastLevel: Boolean, onNext: () -> Unit, onReplay: () -> Unit) {
    SlPanel {
        Headline((if (result.passed) Copy.levelComplete(result.level) else Copy.nearlyThere).text)
        Stars(result.stars)
        Row(horizontalArrangement = Arrangement.spacedBy(fig(20f))) {
            StatBlock("${result.sorted} / ${result.goal}", Copy.sortedCorrectly.text)
            StatBlock("${result.rightFirstTime}%", Copy.rightFirstTime.text)
        }
        if (result.learned.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(fig(12f))) {
                Eyebrow(Copy.whatYouLearned.text)
                result.learned.forEach { LearnRow(it) }
            }
        }
        ButtonRow {
            if (result.passed) {
                SlButton((if (isLastLevel) Copy.continueOn else Copy.nextLevel).text, onNext)
                SlButton(Copy.replay.text, onReplay, style = ButtonStyle.Secondary)
            } else {
                SlButton(Copy.tryAgain.text, onReplay)
                SlButton(Copy.skip.text, onNext, style = ButtonStyle.Secondary)
            }
        }
    }
}

/** 18a · Progress pill and the first-time hint, over the bins. */
@Composable
internal fun ReuseProgressPanel(explored: Int, showHint: Boolean) = HudScale {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(fig(16f))) {
        FloatingPill(Copy.explored(explored, Material.entries.size).text)
        if (showHint) {
            SlPanel(width = fig(780f), padding = fig(24f), rim = rimOf(RIM_MINT)) {
                Row(horizontalArrangement = Arrangement.spacedBy(fig(16f)), verticalAlignment = Alignment.CenterVertically) {
                    SlIcon(R.drawable.ic_sl_hand, fig(52f), RIM_MINT)
                    SmallText(Copy.tapAGlowingBin.text, INK)
                }
            }
        }
    }
}

/** 18b · Finish. */
@Composable
internal fun ReuseFinishPanel(onFinish: () -> Unit) {
    SlPanel(width = fig(760f)) {
        SlIcon(R.drawable.ic_sl_check, fig(68f), RIGHT)
        SlPill(Copy.explored(Material.entries.size, Material.entries.size).text)
        Headline(Copy.seenWhatItBecomes.text)
        SlButton(Copy.finish.text, onFinish)
    }
}

/** 19 · Ending, in front of the small heap. */
@Composable
internal fun EndingPanel(onHomeRules: () -> Unit, onRestart: () -> Unit, onExit: () -> Unit, onSettings: () -> Unit) {
    SlPanel(width = fig(960f)) {
        SlIcon(R.drawable.ic_sl_recycle, fig(66f), RIM_MINT)
        Headline(Copy.wholeJourney.text)
        Body(Copy.smallHeap.text, color = INK)
        Body(Copy.atHome.text)
        SlButton(Copy.seeLearnings.text, onHomeRules)
        ButtonRow {
            SlButton(Copy.restart.text, onRestart, style = ButtonStyle.Secondary)
            SlButton(Copy.exit.text, onExit, style = ButtonStyle.Secondary)
        }
        SettingsChip(onSettings)
    }
}


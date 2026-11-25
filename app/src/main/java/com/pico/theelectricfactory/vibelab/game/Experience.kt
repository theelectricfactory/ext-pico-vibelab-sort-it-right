package com.pico.theelectricfactory.vibelab.game

/** Where the player is in the experience. Each step is one moment of the flow. */
sealed interface Step {
    data object Title : Step

    data object Purpose : Step

    /** The card that opens chapter 1 (Know it), 2 (Sort it) or 3 (Reuse it). */
    data class Chapter(val number: Int) : Step

    data object KnowIt : Step

    data object HowToGrab : Step

    data class LevelCard(val level: Int) : Step

    /** The new bins pop in and the "Ready? Go!" countdown plays. */
    data class LevelIntro(val level: Int) : Step

    data class Playing(val level: Int) : Step

    data class LevelResult(val result: RoundResult) : Step

    data object ReuseIt : Step

    data object Ending : Step

    data object HomeRules : Step
}

/**
 * The whole experience as one immutable value; every player action is a function returning the next
 * one. No time, no 3D, no Compose — the stage reads it and reacts.
 */
data class Experience(
    val step: Step = Step.Title,
    /** Know it: the layers whose fact has been read, and the one open now, if any. */
    val factsRead: Set<Material> = emptySet(),
    val openFact: Material? = null,
    /** Know it: whether "Now let's sort it" has been put away with "Keep exploring". */
    val movingOnDismissed: Boolean = false,
    /** Know it: set once the player has idled long enough with enough facts read. */
    val idledOut: Boolean = false,
    /** Sort it: the best stars per level, and the highest level the pile has been cleared through. */
    val stars: Map<Int, Int> = emptyMap(),
    val clearedThrough: Int = 0,
    /** Reuse it: the bins opened so far, and the one whose card is open. */
    val explored: Set<Material> = emptySet(),
    val openBin: Material? = null,
    /**
     * Sort it: the level picker is open over a round, which is paused under it — "Back" picks it up
     * where it was. (The level card needs no picker: its own row of levels can be tapped.)
     */
    val levelsOpen: Boolean = false,
) {
    /** "Let's sort" is on offer once three facts are read. */
    val canMoveOn: Boolean
        get() = factsRead.size >= MIN_FACTS

    /** The "Now let's sort it" panel: all seven read, or idled out with enough read. */
    val showMovingOn: Boolean
        get() = step == Step.KnowIt && !movingOnDismissed &&
            (factsRead.size == Material.entries.size || (idledOut && canMoveOn))

    fun start() = to(Step.Purpose, from = Step.Title)

    fun begin() = to(Step.Chapter(1), from = Step.Purpose)

    /** The chapter card's button. */
    fun enterChapter(): Experience =
        when ((step as? Step.Chapter)?.number) {
            1 -> copy(step = Step.KnowIt)
            2 -> copy(step = Step.HowToGrab)
            3 -> copy(step = Step.ReuseIt)
            else -> this
        }

    /** Taps a layer of the pile: opens its fact, or closes it if it is the one open. */
    fun tapFact(material: Material): Experience {
        if (step != Step.KnowIt) return this
        return if (openFact == material) copy(openFact = null)
        else copy(openFact = material, factsRead = factsRead + material)
    }

    fun closeFact() = copy(openFact = null)

    fun idle() = if (step == Step.KnowIt) copy(idledOut = true) else this

    fun keepExploring() = copy(movingOnDismissed = true)

    fun toSorting(): Experience = if (step == Step.KnowIt && canMoveOn) copy(step = Step.Chapter(2), openFact = null) else this

    fun understoodGrab() = to(Step.LevelCard(nextLevel()), from = Step.HowToGrab)

    fun startLevel(): Experience = (step as? Step.LevelCard)?.let { copy(step = Step.LevelIntro(it.level)) } ?: this

    fun go(): Experience = (step as? Step.LevelIntro)?.let { copy(step = Step.Playing(it.level)) } ?: this

    fun finishRound(result: RoundResult): Experience {
        if (step !is Step.Playing) return this
        val best = maxOf(stars[result.level] ?: 0, result.stars)
        return copy(
            step = Step.LevelResult(result),
            stars = stars + (result.level to best),
            clearedThrough = if (result.passed) maxOf(clearedThrough, result.level) else clearedThrough,
        )
    }

    /** From the result card: on to the next level, or to chapter 3 after the last one. */
    fun nextLevel(): Int = (clearedThrough + 1).coerceAtMost(LEVELS.size)

    fun continueAfterResult(): Experience {
        val result = (step as? Step.LevelResult)?.result ?: return this
        // A missed level can be skipped: the pile still moves on, so the story keeps going.
        val cleared = maxOf(clearedThrough, result.level)
        return if (cleared >= LEVELS.size) copy(step = Step.Chapter(3), clearedThrough = cleared)
        else copy(step = Step.LevelCard(cleared + 1), clearedThrough = cleared)
    }

    /** The highest level that can be played: every one up to the first not yet cleared. */
    val unlockedThrough: Int
        get() = nextLevel()

    /** Opens the level picker over a round, which pauses until it closes. */
    fun openLevels(): Experience = if (step is Step.Playing) copy(levelsOpen = true) else this

    /**
     * Picks [level] from the picker or the level card's row, if it is unlocked: its card comes up. A
     * round paused under the picker ends there, unscored.
     */
    fun chooseLevel(level: Int): Experience {
        if (step !is Step.LevelCard && !(step is Step.Playing && levelsOpen)) return this
        if (level !in 1..unlockedThrough) return this
        return copy(step = Step.LevelCard(level), levelsOpen = false)
    }

    /** "Back": the picker closes, and a paused round carries on. */
    fun closeLevels(): Experience = copy(levelsOpen = false)

    fun replayLevel(): Experience = (step as? Step.LevelResult)?.let { copy(step = Step.LevelIntro(it.result.level)) } ?: this

    /** Taps a bin: opens it for good and shows its card, or closes the card if it is the one open. */
    fun tapBin(material: Material): Experience {
        if (step != Step.ReuseIt) return this
        return if (openBin == material) copy(openBin = null)
        else copy(openBin = material, explored = explored + material)
    }

    val allExplored: Boolean
        get() = explored.size == Material.entries.size

    fun finishReuse() = if (step == Step.ReuseIt && allExplored) copy(step = Step.Ending, openBin = null) else this

    fun showHomeRules() = to(Step.HomeRules, from = Step.Ending)

    fun closeHomeRules() = to(Step.Ending, from = Step.HomeRules)

    fun restart() = Experience()

    private fun to(next: Step, from: Step) = if (step == from) copy(step = next) else this

    companion object {
        const val MIN_FACTS = 3

        /** Know it: how long without a tap, with enough facts read, before "Now let's sort it". */
        const val IDLE_MS = 60_000L
    }
}

package com.pico.theelectricfactory.vibelab.game

import kotlin.random.Random

/** The kinds of feedback banner, as in the design's `SL / Feedback`. */
enum class FeedbackKind { Right, Tricky, Wrong, SecondTry, Streak, LastTenSeconds }

/** What the player is told after a drop, or when the clock enters its last ten seconds. */
data class Feedback(
    val kind: FeedbackKind,
    val title: Txt,
    /** The educational line, when there is one to show. */
    val line: Txt? = null,
)

/** The outcome of dropping an item over a bin. */
data class DropResult(val correct: Boolean, val feedback: Feedback)

/** An item in the air, by the token the round handed out when it spawned. */
data class Airborne(val token: Int, val item: Item)

/** The end of a round, as the result card shows it. */
data class RoundResult(
    val level: Int,
    /** Items sorted into the right bin; never more than [goal], since the round ends there. */
    val sorted: Int,
    val goal: Int,
    /** Of the items sorted, the share got right the first time, 0–100. */
    val rightFirstTime: Int,
    val stars: Int,
    /** Items got wrong first, most recent first, at most five. */
    val learned: List<Item>,
) {
    val passed: Boolean
        get() = sorted >= goal
}

/**
 * One round of Sort it: the rules only, no time source and no 3D.
 *
 * The round is won by sorting [Level.goal] items right before the clock runs out; it ends the moment
 * the goal is reached. Right and wrong drops never touch the clock — a right one counts towards the
 * goal, a wrong one sends the item back to try again — and a streak is only celebrated, not scored.
 *
 * The caller drives the clock with [advance], asks for items with [spawn] while [canSpawn], and
 * reports what happens to them with [drop] and [lost]. Items come from a shuffled bag of everything
 * that belongs in this level's bins, refilled when it runs out.
 *
 * [explained] is shared across rounds: the educational line shows on a right answer only the first
 * time each item is sorted in the whole game.
 */
class SortRound(
    val level: Level,
    private val random: Random = Random.Default,
    private val explained: MutableSet<String> = mutableSetOf(),
) {
    var remainingMs: Long = level.seconds * 1000L
        private set

    var sorted: Int = 0
        private set

    var streak: Int = 0
        private set

    /** Over when the goal is reached, or when the time runs out first. */
    val isOver: Boolean
        get() = sorted >= level.goal || remainingMs <= 0

    private val inAir = mutableMapOf<Int, Item>()
    private val secondTry = mutableSetOf<String>()
    private val mistakes = mutableListOf<Item>()
    private var rightFirstTime = 0
    private var nextToken = 0
    private var rightPhrase = 0
    private val bag = ArrayDeque<Item>()

    fun canSpawn(): Boolean = !isOver && inAir.size < level.maxInAir

    /** Takes the next item off the pile, or null when no more may be in the air right now. */
    fun spawn(): Airborne? {
        if (!canSpawn()) return null
        if (bag.isEmpty()) refill()
        // Never two of the same thing in the air at once.
        val index = bag.indexOfFirst { candidate -> inAir.values.none { it.id == candidate.id } }
        if (index < 0) return null
        val item = bag.removeAt(index)
        val token = nextToken++
        inAir[token] = item
        return Airborne(token, item)
    }

    /**
     * Moves the clock on by [ms]. Returns the "10 seconds left" feedback on the call that crosses
     * into the last ten seconds, and null otherwise.
     */
    fun advance(ms: Long): Feedback? {
        if (isOver) return null
        val before = remainingMs
        remainingMs = (remainingMs - ms).coerceAtLeast(0)
        return if (before > LAST_SECONDS_MS && remainingMs <= LAST_SECONDS_MS && remainingMs > 0) {
            Feedback(FeedbackKind.LastTenSeconds, Txt("10 seconds left", "还剩 10 秒"))
        } else {
            null
        }
    }

    /** The item [token] was dropped in the [bin]. A wrong bin sends it back into the air. */
    fun drop(token: Int, bin: Material): DropResult? {
        val item = inAir[token] ?: return null
        if (isOver) return null
        return if (item.material == bin) right(token, item) else wrong(item)
    }

    /** The item [token] reached the floor: it goes back into the pile and turns up again later. */
    fun lost(token: Int) {
        val item = inAir.remove(token) ?: return
        streak = 0
        bag.addLast(item)
    }

    fun result(): RoundResult {
        val pct = if (sorted == 0) 0 else (rightFirstTime * 100 + sorted / 2) / sorted
        val stars =
            when {
                sorted < level.goal -> 0
                pct >= 95 -> 3
                pct >= 80 -> 2
                else -> 1
            }
        return RoundResult(
            level = level.number,
            sorted = sorted,
            goal = level.goal,
            rightFirstTime = pct,
            stars = stars,
            learned = mistakes.asReversed().distinctBy { it.id }.take(MAX_LEARNED),
        )
    }

    private fun right(token: Int, item: Item): DropResult {
        inAir.remove(token)
        sorted++
        val wasSecondTry = secondTry.remove(item.id)
        if (!wasSecondTry) rightFirstTime++
        streak++
        val firstTime = explained.add(item.id)
        if (streak % STREAK_STEP == 0) {
            return DropResult(true, Feedback(FeedbackKind.Streak, Txt("Streak! $streak in a row", "连对 $streak 个！")))
        }
        val feedback =
            when {
                wasSecondTry -> Feedback(FeedbackKind.SecondTry, Txt("Got it this time!", "这次对了！"), item.reason)
                item.tricky -> Feedback(FeedbackKind.Tricky, Txt("Tricky one, well done!", "这个有点难，干得好！"), item.reason)
                else -> Feedback(FeedbackKind.Right, nextRightPhrase(), item.reason.takeIf { firstTime })
            }
        return DropResult(true, feedback)
    }

    private fun wrong(item: Item): DropResult {
        streak = 0
        if (secondTry.add(item.id)) mistakes += item
        explained.add(item.id)
        return DropResult(false, Feedback(FeedbackKind.Wrong, Txt("Not this one.", "不是这个桶。"), item.reason))
    }

    private fun nextRightPhrase(): Txt = RIGHT_PHRASES[rightPhrase++ % RIGHT_PHRASES.size]

    private fun refill() {
        val pool = ITEMS.filter { it.material in level.bins }
        // From level 2, look-alikes go in twice so they come up more often.
        val weighted = if (level.favoursTricky) pool + pool.filter { it.tricky } else pool
        bag.addAll(weighted.shuffled(random))
    }

    companion object {
        const val STREAK_STEP = 5
        const val LAST_SECONDS_MS = 10_000L
        const val MAX_LEARNED = 5
        val RIGHT_PHRASES =
            listOf(Txt("That was the right choice!", "选对了！"), Txt("Spot on!", "完全正确！"), Txt("Right bin!", "放对桶了！"))
    }
}

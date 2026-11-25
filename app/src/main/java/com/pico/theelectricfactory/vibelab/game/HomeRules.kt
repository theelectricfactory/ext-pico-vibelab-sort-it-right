package com.pico.theelectricfactory.vibelab.game

/**
 * The items the player got wrong first in this playthrough, across its levels, so the ending can
 * show the five worth remembering at home. A new playthrough starts a new, empty one: they are what
 * *this* run got wrong, so they are neither kept through Restart nor stored between sessions.
 *
 * Each entry keeps how many times the item was got wrong and when it last was, as an ever-growing
 * sequence number; [top] ranks by count, then by most recent.
 */
class HomeRules {
    private data class Entry(val count: Int, val last: Long)

    private val entries = mutableMapOf<String, Entry>()
    private var seq = 0L

    /** Records one level's learned items, given most recent first as `RoundResult.learned` has them. */
    fun record(items: List<Item>) {
        // Oldest first, so the most recent ends up with the highest sequence number.
        for (item in items.asReversed()) {
            seq++
            val old = entries[item.id]
            entries[item.id] = Entry((old?.count ?: 0) + 1, seq)
        }
    }

    fun top(limit: Int = 5): List<Item> =
        entries.entries
            .sortedWith(compareByDescending<Map.Entry<String, Entry>> { it.value.count }.thenByDescending { it.value.last })
            .mapNotNull { (id, _) -> ITEMS.firstOrNull { it.id == id } }
            .take(limit)
}

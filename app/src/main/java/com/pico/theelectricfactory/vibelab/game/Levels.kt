package com.pico.theelectricfactory.vibelab.game

/**
 * One level of Sort it.
 *
 * Level 1 already has "Everything else" as a trap, so there is a real choice from the start; each
 * level after that adds one bin, and level 6 adds none — it is the final round, with everything at
 * once. [maxInAir] items float at the same time and fall at [fallSpeed] meters per second: any that
 * reach the floor are lost and come back later. Every level falls a little faster than the one
 * before (about 16% each), so it is not only the extra bins that make it harder.
 */
data class Level(
    val number: Int,
    val bins: List<Material>,
    val newBins: List<Material>,
    val goal: Int,
    val seconds: Int,
    val maxInAir: Int,
    val fallSpeed: Float,
    /** The level card's line. */
    val intro: Txt,
    /** What goes in the one new bin, on the card that introduces it; null when no single bin is new. */
    val binHint: Txt? = null,
) {
    /** Look-alikes start turning up more often from level 2 on. */
    val favoursTricky: Boolean
        get() = number >= 2
}

val LEVELS: List<Level> =
    listOf(
        Level(
            1,
            bins = listOf(Material.Paper, Material.Plastics, Material.Other),
            newBins = listOf(Material.Paper, Material.Plastics, Material.Other),
            goal = 10,
            seconds = 60,
            maxInAir = 2,
            fallSpeed = 0.035f,
            intro = Txt("Three bins to start: paper, plastics — and everything else.", "先从三个垃圾桶开始：纸类、塑料——还有其他垃圾。"),
        ),
        Level(2, bins(4), listOf(Material.Glass), goal = 12, seconds = 65, maxInAir = 2, fallSpeed = 0.041f,
            intro = Txt("New bin: Glass. Bottles and jars only.", "新垃圾桶：玻璃。只放瓶子和罐子。"),
            binHint = Txt("Bottles and jars only.", "只放瓶子和罐子。")),
        Level(3, bins(5), listOf(Material.Metal), goal = 15, seconds = 70, maxInAir = 2, fallSpeed = 0.048f,
            intro = Txt("New bin: Metal. Cans, tins and clean foil.", "新垃圾桶：金属。易拉罐、罐头盒和干净的铝箔。"),
            binHint = Txt("Cans, tins and clean foil.", "易拉罐、罐头盒和干净的铝箔。")),
        Level(4, bins(6), listOf(Material.Food), goal = 18, seconds = 75, maxInAir = 3, fallSpeed = 0.056f,
            intro = Txt("New bin: Food. Peels, scraps and tea bags.", "新垃圾桶：厨余。果皮、剩菜和茶包。"),
            binHint = Txt("Peels, scraps and tea bags.", "果皮、剩菜和茶包。")),
        Level(5, bins(7), listOf(Material.Textiles), goal = 21, seconds = 80, maxInAir = 3, fallSpeed = 0.065f,
            intro = Txt("New bin: Textiles. Clothes, shoes and bags.", "新垃圾桶：纺织品。衣服、鞋子和包。"),
            binHint = Txt("Clothes, shoes and bags.", "衣服、鞋子和包。")),
        Level(6, bins(7), emptyList(), goal = 24, seconds = 85, maxInAir = 3, fallSpeed = 0.075f,
            intro = Txt("Final round: everything at once.", "最后一轮：所有垃圾一起来！")),
    )

/** The bins of a level: "Everything else" plus the first [count] − 1 recyclable streams in bin order. */
private fun bins(count: Int): List<Material> {
    val recyclable = listOf(Material.Paper, Material.Plastics, Material.Glass, Material.Metal, Material.Food, Material.Textiles)
    return (recyclable.take(count - 1) + Material.Other).sortedBy { it.ordinal }
}

fun level(number: Int): Level = LEVELS[number - 1]

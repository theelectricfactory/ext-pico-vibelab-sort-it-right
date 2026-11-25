package com.pico.theelectricfactory.vibelab.game

/**
 * The seven waste streams, in the order the bins and pedestals stand from left to right.
 *
 * [share] is the material's slice of one person's yearly rubbish, in whole percent; the shares add
 * up to 100.
 */
enum class Material(val label: Txt, val share: Int) {
    Paper(Txt("Paper and card", "纸类"), 22),
    Plastics(Txt("Plastics", "塑料"), 12),
    Glass(Txt("Glass", "玻璃"), 7),
    Metal(Txt("Metal", "金属"), 4),
    Food(Txt("Food and garden", "厨余与园林"), 34),
    Textiles(Txt("Textiles", "纺织品"), 5),
    Other(Txt("Everything else", "其他垃圾"), 16),
}

/** About how much one person throws away in a year, in kilograms. */
const val PILE_KG = 400

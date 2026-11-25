package com.pico.theelectricfactory.vibelab.game

/*
 * The copy of Know it and Reuse it, per material.
 */

/** The "Did you know?" fact each layer of the pile carries in Know it. */
val FACTS: Map<Material, Txt> =
    mapOf(
        Material.Paper to
            Txt(
                "Did you know? A cardboard box can be recycled and back as a new box in about two weeks.",
                "你知道吗？一个纸箱回收后，大约两周就能变成新的纸箱。",
            ),
        Material.Plastics to
            Txt(
                "Did you know? Only about one plastic bottle in ten ever becomes a new bottle.",
                "你知道吗？大约十个塑料瓶里，只有一个能再变成新瓶子。",
            ),
        Material.Glass to
            Txt(
                "Did you know? Glass can be melted and made again forever without losing quality.",
                "你知道吗？玻璃可以一次又一次熔化再造，品质丝毫不减。",
            ),
        Material.Metal to
            Txt(
                "Did you know? A recycled can can be back on the shelf in as little as six weeks.",
                "你知道吗？一个回收的易拉罐，最快六周就能重新回到货架上。",
            ),
        Material.Food to
            Txt(
                "Did you know? Food scraps are the biggest part of most bins — and they can all become compost.",
                "你知道吗？厨余是大多数垃圾桶里最多的东西——而它们都能变成堆肥。",
            ),
        Material.Textiles to
            Txt(
                "Did you know? The average person throws away around 11 kg of clothes every year.",
                "你知道吗？平均每人每年要扔掉大约 11 公斤衣物。",
            ),
        Material.Other to
            Txt(
                "Did you know? This is the only part that truly has to be thrown away.",
                "你知道吗？只有这一部分是真正不得不扔掉的。",
            ),
    )

/** What a material becomes in Reuse it: the card's title and its two sentences. */
data class Becomes(val title: Txt, val body: Txt)

val BECOMES: Map<Material, Becomes> =
    mapOf(
        Material.Paper to
            Becomes(
                Txt("New paper", "新纸张"),
                Txt(
                    "At the mill, paper and card are soaked and stirred into a soft pulp. The fibres are cleaned, pressed and dried into new sheets.",
                    "在造纸厂，纸和纸板被浸泡、搅拌成柔软的纸浆。纤维经过清洗、压制和烘干，变成新的纸张。",
                ),
            ),
        Material.Plastics to
            Becomes(
                Txt("New bottles", "新瓶子"),
                Txt(
                    "Plastics are sorted by type, washed and shredded into flakes. The flakes are melted into pellets for new bottles and pots.",
                    "塑料按种类分拣、清洗，再粉碎成碎片。碎片熔化成颗粒，用来制造新的瓶子和罐子。",
                ),
            ),
        Material.Glass to
            Becomes(
                Txt("New jars", "新玻璃罐"),
                Txt(
                    "Glass is crushed into small pieces called cullet and melted down. It comes out as new bottles and jars, as good as before.",
                    "玻璃被压碎成小块的碎玻璃，再熔化。它会变成新的瓶子和罐子，和原来一样好。",
                ),
            ),
        Material.Metal to
            Becomes(
                Txt("New cans", "新罐头"),
                Txt(
                    "A strong magnet lifts out steel, and a spinning field flicks aluminium away. Both are melted into new metal.",
                    "强力磁铁把钢吸出来，旋转的磁场把铝弹开。两者都会熔化成新的金属。",
                ),
            ),
        Material.Food to
            Becomes(
                Txt("Compost", "堆肥"),
                Txt(
                    "Food and garden waste is kept warm, damp and turned over. In a few weeks it becomes rich compost for new plants.",
                    "厨余和园林垃圾保持温暖、湿润，并不时翻动。几周后，它就变成滋养新植物的肥沃堆肥。",
                ),
            ),
        Material.Textiles to
            Becomes(
                Txt("New clothes", "新衣服"),
                Txt(
                    "Clothes in good shape are worn again. The rest are shredded into fibres for new yarn, stuffing and cloths.",
                    "完好的衣服会被再次穿上。其余的被粉碎成纤维，做成新的纱线、填充物和抹布。",
                ),
            ),
        Material.Other to
            Becomes(
                Txt("Nothing", "什么也变不成"),
                Txt(
                    "This can’t be recycled: it goes to landfill or is burned. That’s why the best waste is the waste we never make.",
                    "这些无法回收：它们会被填埋或焚烧。所以，最好的垃圾就是我们从不制造的垃圾。",
                ),
            ),
    )

package com.pico.theelectricfactory.vibelab.game

/**
 * One thing the player sorts in Sort it.
 *
 * Every item is one of the objects of Know it's pile, cloned by its [node]: its `nombre` in
 * `PilaBasura_instancias.json`. Its [material] is the tray it sits on in the pile. [reason] is the educational line: shown the first
 * time the player sorts it right, and every time they get it wrong. [tricky] marks the look-alikes —
 * things that seem to belong somewhere they do not — which get their own "Tricky one" feedback and
 * turn up more from level 2 on.
 */
data class Item(
    val id: String,
    val name: Txt,
    val material: Material,
    val reason: Txt,
    val node: String,
    val tricky: Boolean = false,
)

/** Every item in the game: at least three per material, so a level never runs short. */
val ITEMS: List<Item> =
    listOf(
        // Everything else — the bottom tray.
        Item("crisp_packet", Txt("Crisp packet", "薯片袋"), Material.Other, Txt("Crisp packets are mixed plastic and foil — everything else.", "薯片袋是塑料和铝箔的混合物——属于其他垃圾。"), "P1_Residuos_bolsa_papas_01", tricky = true),
        Item("pizza_box", Txt("Greasy pizza box", "沾油的披萨盒"), Material.Other, Txt("Food-soaked card can’t be recycled — everything else.", "浸了食物油的纸板不能回收——属于其他垃圾。"), "P1_Residuos_caja_pizza_01", tricky = true),
        Item("toothbrush", Txt("Toothbrush", "牙刷"), Material.Other, Txt("Toothbrushes mix plastics and bristles — everything else.", "牙刷混合了塑料和刷毛——属于其他垃圾。"), "P1_Residuos_cepillo_dientes_01"),
        Item("sponge", Txt("Sponge", "海绵"), Material.Other, Txt("Kitchen sponges can’t be recycled — everything else.", "厨房海绵不能回收——属于其他垃圾。"), "P1_Residuos_esponja_01"),
        Item("mug", Txt("Mug", "马克杯"), Material.Other, Txt("Ceramics aren’t glass — everything else.", "陶瓷不是玻璃——属于其他垃圾。"), "P1_Residuos_taza_01", tricky = true),
        Item("takeaway_cup", Txt("Takeaway cup", "外带杯"), Material.Other, Txt("Paper cups have a plastic lining — everything else.", "纸杯内有塑料涂层——属于其他垃圾。"), "P1_Residuos_vaso_cafe_tapa_01", tricky = true),
        Item("paper_cup", Txt("Paper cup", "纸杯"), Material.Other, Txt("Paper cups are lined with plastic — everything else.", "纸杯内衬一层塑料——属于其他垃圾。"), "P1_Residuos_vaso_papel_01", tricky = true),
        // Textiles.
        Item("shirt", Txt("Shirt", "衬衫"), Material.Textiles, Txt("Clothes go in textiles, even worn out.", "衣服放进纺织品，哪怕已经穿旧了。"), "P2_Textil_camisa_01"),
        Item("t_shirt", Txt("T-shirt", "T恤"), Material.Textiles, Txt("Old T-shirts become new fibre.", "旧T恤会变成新的纤维。"), "P2_Textil_camiseta_01"),
        Item("blanket", Txt("Blanket", "毯子"), Material.Textiles, Txt("Blankets and sheets go in textiles.", "毯子和床单放进纺织品。"), "P2_Textil_frazada_enrollada_01"),
        Item("jeans", Txt("Jeans", "牛仔裤"), Material.Textiles, Txt("Old jeans become new fibre.", "旧牛仔裤会变成新的纤维。"), "P2_Textil_pantalon_jean_01"),
        Item("sneaker", Txt("Sneaker", "运动鞋"), Material.Textiles, Txt("Shoes go in textiles — tie the pair together.", "鞋子放进纺织品——记得把一双系在一起。"), "P2_Textil_zapatilla_01", tricky = true),
        // Metal.
        Item("drink_can", Txt("Drink can", "易拉罐"), Material.Metal, Txt("Cans go in metal — no need to crush them.", "易拉罐放进金属——不用压扁。"), "P3_Metal_lata_bebida_01"),
        Item("food_tin", Txt("Food tin", "罐头盒"), Material.Metal, Txt("Rinse tins before they go in metal.", "罐头盒冲洗干净后再放进金属。"), "P3_Metal_lata_conserva_01"),
        Item("large_tin", Txt("Large tin", "大铁罐"), Material.Metal, Txt("Metal tins of any size go in metal.", "任何大小的金属罐都放进金属。"), "P3_Metal_lata_grande_01"),
        // Glass.
        Item("ketchup_bottle", Txt("Ketchup bottle", "番茄酱瓶"), Material.Glass, Txt("Glass sauce bottles go in glass — the cap goes in plastics.", "玻璃酱料瓶放进玻璃——瓶盖放进塑料。"), "P4_Vidrio_botella_ketchup_01", tricky = true),
        Item("wine_bottle", Txt("Wine bottle", "葡萄酒瓶"), Material.Glass, Txt("Bottles go in glass, any colour.", "瓶子放进玻璃，什么颜色都可以。"), "P4_Vidrio_botella_vino_01"),
        Item("jam_jar", Txt("Jam jar", "果酱瓶"), Material.Glass, Txt("Jars and bottles only in glass — lids go in metal.", "玻璃里只放瓶和罐——盖子放进金属。"), "P4_Vidrio_frasco_mermelada_01"),
        // Plastics.
        Item("water_bottle", Txt("Water bottle", "矿泉水瓶"), Material.Plastics, Txt("Squash it and put the cap back on.", "把瓶子压扁，再拧上瓶盖。"), "P5_Plastico_botella_agua_01"),
        Item("crushed_bottle", Txt("Crushed bottle", "压扁的瓶子"), Material.Plastics, Txt("Crushed bottles take less room — still plastics.", "压扁的瓶子更省空间——仍属于塑料。"), "P5_Plastico_botella_aplastada_01"),
        Item("milk_bottle", Txt("Milk bottle", "牛奶瓶"), Material.Plastics, Txt("Plastic milk bottles are easy to recycle.", "塑料牛奶瓶很容易回收。"), "P5_Plastico_botella_leche_01"),
        Item("shampoo_bottle", Txt("Shampoo bottle", "洗发水瓶"), Material.Plastics, Txt("Bathroom bottles count too — rinse them out.", "浴室里的瓶子也算——冲洗干净就好。"), "P5_Plastico_botella_shampoo_01"),
        Item("cream_jar", Txt("Cream jar", "面霜罐"), Material.Plastics, Txt("It looks like glass, but it’s plastic.", "它看起来像玻璃，其实是塑料。"), "P5_Plastico_frasco_crema_01", tricky = true),
        // Food and garden.
        Item("banana_peel", Txt("Banana peel", "香蕉皮"), Material.Food, Txt("Peels and scraps become compost.", "果皮和剩菜会变成堆肥。"), "P6_Organico_cascara_banana_01"),
        Item("eggshells", Txt("Eggshells", "蛋壳"), Material.Food, Txt("Eggshells go in food.", "蛋壳放进厨余。"), "P6_Organico_cascara_huevo_01"),
        Item("apple_core", Txt("Apple core", "苹果核"), Material.Food, Txt("Fruit leftovers go in food.", "吃剩的水果放进厨余。"), "P6_Organico_corazon_manzana_01"),
        Item("rotten_apple", Txt("Rotten apple", "烂苹果"), Material.Food, Txt("Spoiled food goes in food, not with the rest.", "变质的食物放进厨余，不要和其他垃圾混在一起。"), "P6_Organico_manzana_01"),
        Item("grass", Txt("Grass clippings", "割下的草"), Material.Food, Txt("Garden waste goes in food and garden.", "园林垃圾放进厨余与园林。"), "P6_Organico_pasto_01"),
        // Paper and card — the top tray.
        Item("cardboard_box", Txt("Cardboard box", "纸箱"), Material.Paper, Txt("Flatten boxes so the bin holds more.", "把纸箱压平，垃圾桶能装更多。"), "P7_Papel_caja_carton_01"),
        Item("cereal_box", Txt("Cereal box", "麦片盒"), Material.Paper, Txt("Cereal boxes go in paper — the inner bag doesn’t.", "麦片盒放进纸类——里面的袋子不行。"), "P7_Papel_caja_cereal_01"),
        Item("egg_box", Txt("Egg box", "鸡蛋盒"), Material.Paper, Txt("Cardboard egg boxes are paper fibre.", "纸板鸡蛋盒是纸纤维做的。"), "P7_Papel_caja_huevos_01"),
        Item("juice_carton", Txt("Juice carton", "果汁盒"), Material.Paper, Txt("Juice cartons are mostly card — they go in paper here.", "果汁盒大部分是纸板——在这里放进纸类。"), "P7_Papel_caja_jugo_01", tricky = true),
        Item("egg_tray", Txt("Egg tray", "蛋托"), Material.Paper, Txt("Egg trays are pulped paper.", "蛋托是纸浆做的。"), "P7_Papel_maple_huevos_01"),
        Item("crumpled_paper", Txt("Crumpled paper", "揉皱的纸"), Material.Paper, Txt("Paper goes in paper, even crumpled.", "纸放进纸类，揉皱了也一样。"), "P7_Papel_papel_arrugado_01"),
        Item("newspapers", Txt("Newspapers", "旧报纸"), Material.Paper, Txt("Newspapers and magazines go in paper.", "报纸和杂志放进纸类。"), "P7_Papel_pila_diarios_01"),
    )

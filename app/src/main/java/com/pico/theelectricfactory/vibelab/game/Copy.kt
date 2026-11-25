package com.pico.theelectricfactory.vibelab.game

/**
 * The interface's copy, in every [Lang]: the panels' words, kept here together so both languages
 * can be read side by side. The rules' own copy (facts, items, levels, feedback) stays with them.
 *
 * Chinese here and everywhere else is drawn in a subset of Resource Han Rounded that holds only the
 * characters the app uses: copy with a new Chinese character needs the font subset regenerated to
 * include it, or that character will not render.
 */
object Copy {
    // Title and settings.
    val tagline = Txt("Know your waste. Sort it right. See how it’s reused.", "认识你的垃圾，正确分类，看看它们如何重获新生。")
    val letsBegin = Txt("Let’s begin", "开始吧")
    val settings = Txt("Settings", "设置")
    val music = Txt("Music", "音乐")
    val sounds = Txt("Sounds", "音效")
    val sky = Txt("Immersive sky", "沉浸天空")
    val language = Txt("Language", "语言")
    val back = Txt("Back", "返回")
    val quitGame = Txt("Quit game", "退出游戏")
    val quitConfirm = Txt("Tap again to quit the game", "再按一次退出游戏")

    /** Each language's name, written in that language: the picker shows them the same in both. */
    val languageNames: Map<Lang, String> = mapOf(Lang.En to "English", Lang.Zh to "中文")

    // Purpose.
    val beforeWeStart = Txt("Before we start", "开始之前")
    val whyWeAreHere = Txt("Why we’re here", "我们为什么在这里")
    val purpose =
        Txt(
            "In the next few minutes you’ll see how much one person throws away in a year, what can be recycled and how, and what it all becomes.",
            "接下来的几分钟里，你会看到一个人一年扔掉多少东西、哪些可以回收、怎样回收，以及它们最后会变成什么。",
        )
    val letsGo = Txt("Let’s go", "出发")

    // Chapter cards.
    val chapter1 = Txt("Chapter 1 · Know it", "第 1 章 · 认识它")
    val chapter1Body = Txt("Meet a year of one person’s rubbish and find out what it’s made of.", "看看一个人一年的垃圾，了解它们的组成。")
    val showMe = Txt("Show me", "看看吧")
    val chapter2 = Txt("Chapter 2 · Sort it", "第 2 章 · 分类它")
    val chapter2Body = Txt("Grab each item and drop it in the right bin.", "抓起每件物品，把它放进正确的垃圾桶。")
    val letsSort = Txt("Let’s sort", "开始分类")
    val chapter3 = Txt("Chapter 3 · Reuse it", "第 3 章 · 再利用")
    val chapter3Body = Txt("Watch the waste turn into something new.", "看看垃圾如何变成新东西。")
    val showMeHow = Txt("Show me how", "怎么变的？")

    // Know it.
    val oneYear = Txt("One person’s rubbish for a year.", "一个人一年的垃圾。")

    fun aboutKg(kg: Int) = Txt("About $kg kg", "约 $kg 公斤")

    val tapThePile = Txt("Tap the pile to find out what it’s made of.", "点击垃圾堆，看看它由什么组成。")

    fun factsRead(read: Int, total: Int) = Txt("$read of $total facts", "已了解 $read / $total 条")

    fun shareOfPile(percent: Int) = Txt("$percent% of the pile", "占垃圾堆的 $percent%")

    val nowLetsSort = Txt("Now let’s sort it.", "现在来分类吧。")
    val keepExploring = Txt("Keep exploring", "继续探索")

    // How to grab.
    val howToGrab = Txt("How to grab", "如何抓取")
    val hands = Txt("Hands", "手势")
    val handsHow = Txt("Point at an item and pinch to grab it. Move it over a bin and let go.", "指向物品，捏合手指抓起，移到桶上方松开。")
    val controllers = Txt("Controllers", "手柄")
    val controllersHow = Txt("Point at an item and hold the trigger. Move it over a bin and let go.", "指向物品，按住扳机键抓起，移到桶上方松开。")
    val itemsSink = Txt("Items appear behind the bins and sink slowly — catch them before they reach the floor!", "物品会在垃圾桶后方出现并缓缓下落，要在它们落到地面之前接住！")
    val gotIt = Txt("Got it", "明白了")

    // Sort it.
    fun level(n: Int) = Txt("Level $n", "第 $n 关")

    fun goal(items: Int, seconds: Int) = Txt("Sort $items correctly in $seconds seconds", "在 $seconds 秒内正确分类 $items 件")

    val start = Txt("Start", "开始")
    val chooseLevel = Txt("Choose a level", "选择关卡")
    val clearToUnlock = Txt("Clear a level to unlock the next one.", "通过一关即可解锁下一关。")
    val levels = Txt("Levels", "关卡")
    val sorted = Txt("sorted", "已分类")

    /** In Chinese the bin's name gets its own line: the card is narrow, and a name must not break. */
    fun newBin(bin: Txt) = Txt("New bin: ${bin.en}.", "新垃圾桶：\n${bin.zh}")

    val ready = Txt("Ready?", "准备好了吗？")
    val go = Txt("Go!", "开始！")

    fun levelComplete(n: Int) = Txt("Level $n complete!", "第 $n 关完成！")

    val nearlyThere = Txt("Nearly there!", "就差一点！")
    val sortedCorrectly = Txt("Sorted correctly", "正确分类")
    val rightFirstTime = Txt("Right first time", "一次就对")
    val whatYouLearned = Txt("What you learned", "你学到了")
    val continueOn = Txt("Continue", "继续")
    val nextLevel = Txt("Next level", "下一关")
    val replay = Txt("Replay", "重玩")
    val tryAgain = Txt("Try again", "再试一次")
    val skip = Txt("Skip", "跳过")

    // Reuse it.
    fun explored(n: Int, total: Int) = Txt("$n of $total explored", "已探索 $n / $total")

    val tapAGlowingBin = Txt("Tap a glowing bin to see what it becomes.", "点击发光的垃圾桶，看看它会变成什么。")
    val seenWhatItBecomes = Txt("You’ve seen what it all becomes.", "你已经看到它们都变成了什么。")
    val finish = Txt("Finish", "完成")
    val becomes = Txt("Becomes", "变成")
    val cantBeRecycled = Txt("Can’t be recycled", "无法回收")

    // Ending and learnings.
    val wholeJourney = Txt("You’ve seen the whole journey", "你已经走完了整个旅程")
    val smallHeap = Txt("That small heap is all that really had to be thrown away.", "那一小堆，才是真正不得不扔掉的。")
    val atHome =
        Txt(
            "Reuse what you can, refill instead of rebuying, repair before you replace — and sort the rest with care.",
            "能再用的就再用，能续装就不买新，能修就先别换——剩下的，用心分类。",
        )
    val seeLearnings = Txt("See your learnings", "查看你的收获")
    val restart = Txt("Restart", "重新开始")
    val exit = Txt("Exit", "退出")
    val yourLearnings = Txt("Your learnings", "你的收获")
    val learningsIntro = Txt("What you put in the wrong bin — and where it really goes.", "你放错桶的东西——以及它们真正该去的地方。")
    val allRight = Txt("You sorted everything right the first time. Keep it up at home!", "你每一件都一次分对了。回到家也要继续保持！")
    val done = Txt("Done", "完成")
}

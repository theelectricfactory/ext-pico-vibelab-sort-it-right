package com.pico.theelectricfactory.vibelab.game

/**
 * The languages the interface is written in. English is the default; Chinese is Simplified Chinese.
 *
 * Only the interface's words change with it: the 3D title, the models, the bins' labels and the
 * sounds are the same in both.
 */
enum class Lang {
    En,
    Zh;

    companion object {
        /**
         * The language to start in when the player has not chosen one: Chinese if the device is in
         * Chinese ([languageTag] such as `zh`, `zh-CN`, `zh-Hans-CN`), English otherwise.
         */
        fun forDevice(languageTag: String): Lang = if (languageTag.lowercase().startsWith("zh")) Zh else En
    }
}

/** One piece of interface copy in every [Lang]. */
data class Txt(val en: String, val zh: String) {
    operator fun get(lang: Lang): String =
        when (lang) {
            Lang.En -> en
            Lang.Zh -> zh
        }
}

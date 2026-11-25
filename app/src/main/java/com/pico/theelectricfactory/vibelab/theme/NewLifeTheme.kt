package com.pico.theelectricfactory.vibelab.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.Typography
import com.pico.theelectricfactory.vibelab.R
import com.pico.theelectricfactory.vibelab.game.Lang

/** The design's display face: titles, big numbers and button labels ("Fredoka"). */
val FredokaFontFamily =
    FontFamily(
        weightVariant(FontWeight.Medium, 500, R.font.fredoka),
        weightVariant(FontWeight.SemiBold, 600, R.font.fredoka),
        weightVariant(FontWeight.Bold, 700, R.font.fredoka),
    )

/** The design's UI face: body copy, eyebrows, counters and meta ("Nunito"). */
val NunitoFontFamily =
    FontFamily(
        weightVariant(FontWeight.Normal, 400, R.font.nunito),
        weightVariant(FontWeight.SemiBold, 600, R.font.nunito),
        weightVariant(FontWeight.Bold, 700, R.font.nunito),
        weightVariant(FontWeight.ExtraBold, 800, R.font.nunito),
        weightVariant(FontWeight.Black, 900, R.font.nunito),
    )

/**
 * The Chinese faces: Resource Han Rounded, whose round strokes sit with Fredoka and Nunito. Neither
 * Latin face has Chinese glyphs, so in Chinese every style swaps to these. Two weights only, each
 * cut down to the characters the app uses, so they weigh little.
 *
 * Display text (titles, buttons) is always the bold cut; UI text takes the medium one up to SemiBold.
 */
val HanRoundedDisplayFontFamily =
    FontFamily(
        Font(R.font.han_rounded_bold, FontWeight.Medium),
        Font(R.font.han_rounded_bold, FontWeight.SemiBold),
        Font(R.font.han_rounded_bold, FontWeight.Bold),
    )

val HanRoundedFontFamily =
    FontFamily(
        Font(R.font.han_rounded_medium, FontWeight.Normal),
        Font(R.font.han_rounded_medium, FontWeight.SemiBold),
        Font(R.font.han_rounded_bold, FontWeight.Bold),
        Font(R.font.han_rounded_bold, FontWeight.ExtraBold),
        Font(R.font.han_rounded_bold, FontWeight.Black),
    )

/** The interface's language. The Stage provides the player's; the styles and the copy read it. */
val LocalLang = staticCompositionLocalOf { Lang.En }

/** Both fonts are variable: one file each, with the weight picked by its `wght` axis. */
@OptIn(ExperimentalTextApi::class)
private fun weightVariant(weight: FontWeight, wght: Int, resId: Int): Font =
    Font(
        resId = resId,
        weight = weight,
        variationSettings = FontVariation.Settings(FontVariation.weight(wght)),
    )

/**
 * PicoTheme with the New Life faces. The panels set their own text styles from `PanelStyle.kt`; this
 * makes anything that falls back to the theme's typography use Nunito too.
 */
@Composable
fun NewLifeTheme(content: @Composable () -> Unit) {
    PicoTheme(
        colorScheme =
            PicoTheme.colorScheme.copy(
                labelPrimary = PicoTheme.colorScheme.labelPrimaryLight,
                labelSecondary = PicoTheme.colorScheme.labelPrimaryLight.copy(alpha = 0.80f),
            ),
        typography = PicoTheme.typography.withFontFamily(NunitoFontFamily),
        content = content,
    )
}

private fun Typography.withFontFamily(fontFamily: FontFamily): Typography =
    copy(
        bodyLarge = bodyLarge.copy(fontFamily = fontFamily),
        bodyLargeMultiline = bodyLargeMultiline.copy(fontFamily = fontFamily),
        bodyMedium = bodyMedium.copy(fontFamily = fontFamily),
        bodyMediumMultiline = bodyMediumMultiline.copy(fontFamily = fontFamily),
        bodySmall = bodySmall.copy(fontFamily = fontFamily),
        bodyTiny = bodyTiny.copy(fontFamily = fontFamily),
        displayLarge = displayLarge.copy(fontFamily = fontFamily),
        displayMedium = displayMedium.copy(fontFamily = fontFamily),
        displaySmall = displaySmall.copy(fontFamily = fontFamily),
        headlineLarge = headlineLarge.copy(fontFamily = fontFamily),
        headlineMedium = headlineMedium.copy(fontFamily = fontFamily),
        headlineSmall = headlineSmall.copy(fontFamily = fontFamily),
        labelLarge = labelLarge.copy(fontFamily = fontFamily),
        labelMedium = labelMedium.copy(fontFamily = fontFamily),
        labelSmall = labelSmall.copy(fontFamily = fontFamily),
        titleLarge = titleLarge.copy(fontFamily = fontFamily),
        titleMedium = titleMedium.copy(fontFamily = fontFamily),
        titleSmall = titleSmall.copy(fontFamily = fontFamily),
    )

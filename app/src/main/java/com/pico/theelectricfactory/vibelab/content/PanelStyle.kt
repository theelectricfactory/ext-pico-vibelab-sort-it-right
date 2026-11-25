package com.pico.theelectricfactory.vibelab.content

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pico.spatial.ui.design.Icon
import com.pico.spatial.ui.design.Text
import com.pico.spatial.ui.foundation.haptic.controllerHapticFeedback
import com.pico.spatial.ui.foundation.hover.spatialHoverEffect
import com.pico.spatial.ui.foundation.layout.offset as offset3d
import com.pico.theelectricfactory.vibelab.R
import com.pico.theelectricfactory.vibelab.game.Feedback
import com.pico.theelectricfactory.vibelab.game.FeedbackKind
import com.pico.theelectricfactory.vibelab.game.Copy
import com.pico.theelectricfactory.vibelab.game.Item
import com.pico.theelectricfactory.vibelab.game.Lang
import com.pico.theelectricfactory.vibelab.game.Material
import com.pico.theelectricfactory.vibelab.game.Txt
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlin.math.PI
import kotlin.math.ln
import kotlin.math.sqrt
import kotlinx.coroutines.launch
import com.pico.theelectricfactory.vibelab.theme.FredokaFontFamily
import com.pico.theelectricfactory.vibelab.theme.HanRoundedDisplayFontFamily
import com.pico.theelectricfactory.vibelab.theme.HanRoundedFontFamily
import com.pico.theelectricfactory.vibelab.theme.LocalLang
import com.pico.theelectricfactory.vibelab.theme.NunitoFontFamily

/*
 * The single place the panels' look is defined.
 *
 * Every component of the design system (`SL / *`) is a composable here, and the
 * panel files only put them together with their copy. Change a token or a recipe in this file and
 * every panel in the app follows. Panel files hold content and nothing else.
 *
 * The design is drawn in its own pixels; [fig] turns them into dp so the numbers below read straight
 * off the design.
 */

// ---------------------------------------------------------------------------------------------
// Tokens
// ---------------------------------------------------------------------------------------------

/** One design pixel in dp. The design's 880 px panels come out at 528 dp, about 0.5 m wide. */
private const val DESIGN_SCALE = 0.6f

internal fun fig(px: Float): Dp = (px * DESIGN_SCALE).dp

private fun figSp(px: Float) = (px * DESIGN_SCALE).sp

/**
 * How much bigger the heads-up panels are than the design: the Sort it HUD and Reuse it's progress pill
 * and hint hang above the bins, over a metre away, where design size reads too small.
 */
private const val HUD_SCALE = 1.6f

/**
 * Draws [content] [HUD_SCALE] times bigger — type, icons, padding and all — by scaling the density
 * it lays out with. The panel wraps its content, so it grows with it, and the text is rasterised at
 * the bigger size, so it stays sharp.
 */
@Composable
internal fun HudScale(content: @Composable () -> Unit) {
    val d = LocalDensity.current
    CompositionLocalProvider(LocalDensity provides Density(d.density * HUD_SCALE, d.fontScale), content = content)
}

/** How long a panel takes to fade in or out. The Stage keeps a panel on until this has passed. */
internal const val PANEL_FADE_MS = 300

/** The standard panel width (880 design px). */
internal val PANEL_WIDTH = fig(880f)

/**
 * The transparent margin around every panel and card. Glows and shadows are drawn outside an
 * element's bounds, and an attachment panel is only as big as its content, so without this margin
 * they would be cut off square at its edge.
 */
internal val BLEED = 28.dp

/** How far a button stands off its panel: just enough to read as lifted. */
private val FLOATING_Z = 8.dp

// Palette — "00 · Foundations / COLOUR".
internal val PANEL_TOP = Color(0xFF1B5A4E)
internal val PANEL_BOTTOM = Color(0xFF0E3530)
internal val RIM_MINT = Color(0xFF7CF0B5)
internal val RIM_CYAN = Color(0xFF3FC7D9)
internal val RIM_SUN = Color(0xFFFFD24D)
private val PRIMARY_START = Color(0xFFC6F76A)
private val PRIMARY_END = Color(0xFF6FE3A4)
private val PRIMARY_LIP = Color(0xFF2E8F66)
internal val INK = Color(0xFFF4FBF6)
private val BODY_INK = Color(0xFFE3F2EC)
internal val MUTED = Color(0xFFA9CFC3)
internal val DEEP_INK = Color(0xFF0B2B25)
internal val RIGHT = Color(0xFF3DDC84)
internal val NOT_THIS_ONE = Color(0xFFFFB547)
internal val STREAK = Color(0xFFFFD24D)
private val SHADOW = Color(0xFF04140F)

private val PANEL_FILL = Brush.verticalGradient(listOf(PANEL_TOP, PANEL_BOTTOM))
private val PANEL_RIM = Brush.linearGradient(listOf(RIM_MINT, RIM_CYAN, RIM_SUN))
private val PRIMARY_FILL = Brush.horizontalGradient(listOf(PRIMARY_START, PRIMARY_END))
private val PRIMARY_PRESSED = Brush.horizontalGradient(listOf(Color(0xFFA9E04F), Color(0xFF56C98B)))

/** A material's colours: the bin colour, the lighter top of its tile gradient and its lip. */
internal class MaterialLook(val base: Color, val top: Color, val lip: Color, val icon: Int)

internal val Material.look: MaterialLook
    get() =
        when (this) {
            // The design spells out paper's and glass's tile colours; the rest follow the same recipe.
            Material.Paper -> MaterialLook(Color(0xFF4C7DFF), Color(0xFF799DFF), Color(0xFF3558B2), R.drawable.ic_sl_paper)
            Material.Glass -> MaterialLook(Color(0xFF34C6D9), Color(0xFF67D4E2), Color(0xFF248B98), R.drawable.ic_sl_glass)
            Material.Food -> derived(Color(0xFFB9824F), R.drawable.ic_sl_food)
            Material.Plastics -> derived(Color(0xFFFFC53D), R.drawable.ic_sl_plastic)
            Material.Metal -> derived(Color(0xFFA8B6C6), R.drawable.ic_sl_metal)
            Material.Textiles -> derived(Color(0xFFB48CFF), R.drawable.ic_sl_textiles)
            Material.Other -> derived(Color(0xFF7A848E), R.drawable.ic_sl_other)
        }

private fun derived(base: Color, icon: Int) =
    MaterialLook(base, lerp(base, Color.White, 0.22f), lerp(base, Color.Black, 0.3f), icon)

// Type — "00 · Foundations / TYPE": Fredoka for display, Nunito for UI. Neither has Chinese, so in
// Chinese each style takes Resource Han Rounded instead, at the same size and line height.

/** The interface's words in the player's language. */
internal val Txt.text: String
    @Composable get() = this[LocalLang.current]

/**
 * A display style. [lang] is the language of the words it will draw: the player's by default; figures
 * alone (a chapter's number, a score, the clock) pass [Lang.En] to keep Fredoka's in both.
 */
@Composable
private fun fredoka(px: Float, weight: FontWeight = FontWeight.SemiBold, line: Float = px * 1.15f, lang: Lang = LocalLang.current) =
    TextStyle(
        fontFamily = if (lang == Lang.Zh) HanRoundedDisplayFontFamily else FredokaFontFamily,
        fontWeight = weight,
        fontSize = figSp(px),
        lineHeight = figSp(line),
        lineBreak = lineBreakFor(lang),
    )

@Composable
private fun nunito(px: Float, weight: FontWeight, line: Float, spacing: Float = 0f, lang: Lang = LocalLang.current) =
    TextStyle(
        fontFamily = if (lang == Lang.Zh) HanRoundedFontFamily else NunitoFontFamily,
        fontWeight = weight,
        fontSize = figSp(px),
        lineHeight = figSp(line),
        letterSpacing = figSp(spacing),
        lineBreak = lineBreakFor(lang),
    )

/**
 * Chinese may break between any two characters, so a paragraph that only just overflows leaves one
 * or two of them alone on its last line. Balanced breaking evens the lines out instead. English keeps
 * the default it always had.
 */
private fun lineBreakFor(lang: Lang): LineBreak =
    if (lang == Lang.Zh) LineBreak(LineBreak.Strategy.Balanced, LineBreak.Strictness.Strict, LineBreak.WordBreak.Default)
    else LineBreak.Unspecified

private val H1 @Composable get() = fredoka(56f, line = 64f)
private val H2 @Composable get() = fredoka(40f, line = 48f)
private val BUTTON @Composable get() = fredoka(34f, line = 40f)
private val EYEBROW @Composable get() = nunito(24f, FontWeight.ExtraBold, 32f, spacing = 1.92f)
private val BODY @Composable get() = nunito(30f, FontWeight.SemiBold, 42f)
private val BODY_BOLD @Composable get() = nunito(30f, FontWeight.ExtraBold, 42f)
private val SMALL @Composable get() = nunito(24f, FontWeight.Bold, 32f)

/** The same styles for figures alone: Fredoka's and Nunito's numerals in both languages. */
private val H1_FIGURES @Composable get() = fredoka(56f, line = 64f, lang = Lang.En)
private val BUTTON_FIGURES @Composable get() = fredoka(34f, line = 40f, lang = Lang.En)
private val BODY_BOLD_FIGURES @Composable get() = nunito(30f, FontWeight.ExtraBold, 42f, lang = Lang.En)

// ---------------------------------------------------------------------------------------------
// Panel, text and fades
// ---------------------------------------------------------------------------------------------

/**
 * The surface every panel is built on (the design's panels and cards): the deep green gradient with
 * the mint-cyan-sun rim, 56 px corners and a soft drop shadow.
 *
 * The recipe, in this order: the shadow first, outside the clip; then `clip` so the fill and the rim
 * follow the rounded corners; then the fill, the rim, and `padding` so the content clears the edge.
 */
@Composable
internal fun SlPanel(
    modifier: Modifier = Modifier,
    width: Dp = PANEL_WIDTH,
    rim: Brush = PANEL_RIM,
    padding: Dp = fig(56f),
    gap: Dp = fig(32f),
    horizontalAlignment: Alignment.Horizontal = Alignment.CenterHorizontally,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(fig(56f))
    Column(
        modifier =
            modifier
                .padding(BLEED)
                .width(width)
                .softShadow(fig(56f))
                .clip(shape)
                .background(PANEL_FILL)
                .border(fig(4f), rim, shape)
                .padding(padding),
        verticalArrangement = Arrangement.spacedBy(gap),
        horizontalAlignment = horizontalAlignment,
        content = content,
    )
}

/** The rim colour of a card that belongs to one material, such as an open fact card. */
internal fun rimOf(color: Color): Brush = Brush.linearGradient(listOf(color, color))

@Composable
internal fun Eyebrow(text: String, color: Color = RIM_MINT) =
    Text(text = text.uppercase(), style = EYEBROW, color = color)

@Composable
internal fun Headline(text: String, align: TextAlign = TextAlign.Center) =
    Text(text = text, style = H1, color = INK, textAlign = align, modifier = Modifier.fillMaxWidth())

@Composable
internal fun Body(text: String, align: TextAlign = TextAlign.Center, color: Color = BODY_INK) =
    Text(text = text, style = BODY, color = color, textAlign = align, modifier = Modifier.fillMaxWidth())

@Composable
internal fun SmallText(text: String, color: Color = MUTED, align: TextAlign = TextAlign.Center) =
    Text(text = text, style = SMALL, color = color, textAlign = align)

/** The display-size "Ready? Go!" and similar one-word moments: gradient fill and a hard lip. */
@Composable
internal fun BigWord(text: String) {
    Text(
        text = text,
        textAlign = TextAlign.Center,
        style =
            fredoka(128f, FontWeight.Bold, 136f)
                .copy(
                    brush = Brush.verticalGradient(listOf(PRIMARY_START, PRIMARY_END)),
                    shadow = Shadow(PRIMARY_LIP, Offset(0f, 8f), blurRadius = 0f),
                ),
    )
}

/**
 * Pops [content] in when [visible] turns true and out when it turns false, cartoon style: it springs
 * up from nothing, its height overshooting first and its width catching up a beat later, so it
 * stretches tall, squashes wide and wobbles to rest. Going out, it puffs up a touch and shrinks away.
 * It always enters from nothing, so a panel on show from the start pops in too. [delayMs] holds the
 * entrance back, to stagger the elements of one panel.
 *
 * A panel draws nothing past its own edge, so the overshoot is sized to fit: a whole panel ([contained]
 * false) only grows as far as its [BLEED] margin allows, measured on each axis; an element inside a
 * panel ([contained] true) has the panel around it and bounces fully.
 *
 * Only the content animates: the Stage must keep the panel's entity enabled for [PANEL_FADE_MS]
 * after [visible] goes false, or the exit never gets seen.
 */
@Composable
internal fun PopInOut(visible: Boolean, delayMs: Int = 0, contained: Boolean = false, content: @Composable () -> Unit) {
    val sx = remember { Animatable(0f) }
    val sy = remember { Animatable(0f) }
    val alpha = remember { Animatable(0f) }
    var size by remember { mutableStateOf(IntSize.Zero) }
    val bleedPx = with(LocalDensity.current) { BLEED.toPx() }
    LaunchedEffect(visible) {
        // The overshoot each axis can afford: up to the bleed for a whole panel, the full bounce inside one.
        fun room(px: Int): Float {
            val half = px / 2f
            return if (contained || half <= bleedPx) POP_OVERSHOOT else (bleedPx / (half - bleedPx)).coerceAtMost(POP_OVERSHOOT)
        }
        coroutineScope {
            if (visible) {
                delay(delayMs.toLong())
                if (!contained) snapshotFlow { size }.first { it.width > 0 }
                val fy = room(size.height)
                val fx = room(size.width)
                launch { alpha.animateTo(1f, tween(POP_FADE_MS)) }
                launch { sy.animateTo(1f, spring(dampingRatio = dampingFor(fy), stiffness = 260f)) }
                launch {
                    delay(POP_WIDTH_LAG_MS)
                    sx.animateTo(1f, spring(dampingRatio = dampingFor(fx * 0.7f), stiffness = 220f))
                }
            } else {
                val puff = 1f + room(size.width).coerceAtMost(0.08f)
                launch { sx.animateTo(0f, keyframes { durationMillis = PANEL_FADE_MS - 40; puff at 90 }) }
                launch { sy.animateTo(0f, keyframes { durationMillis = PANEL_FADE_MS - 40; 0.94f at 90 }) }
                launch { alpha.animateTo(0f, tween(120, delayMillis = PANEL_FADE_MS - 160)) }
            }
        }
    }
    Box(Modifier.onSizeChanged { size = it }.graphicsLayer { scaleX = sx.value; scaleY = sy.value; this.alpha = alpha.value }) { content() }
}

/** The damping ratio of a spring that overshoots by [overshoot] (0.3 = 30 % past its target). */
private fun dampingFor(overshoot: Float): Float {
    val l = ln(overshoot.coerceIn(0.005f, 0.9f))
    return (-l / sqrt(PI.toFloat() * PI.toFloat() + l * l))
}

/** The most a pop overshoots: 30 %, bouncy without going rubbery. */
private const val POP_OVERSHOOT = 0.3f

/** How long a pop takes to become opaque, and how far its width lags its height. */
private const val POP_FADE_MS = 140
private const val POP_WIDTH_LAG_MS = 50L

// ---------------------------------------------------------------------------------------------
// SL / Button
// ---------------------------------------------------------------------------------------------

internal enum class ButtonStyle { Primary, Secondary }

/** Plays the tap sound; the Stage provides it. Silent by default, so previews need nothing. */
internal val LocalTapSound = staticCompositionLocalOf<() -> Unit> { {} }

/**
 * `SL / Button`: the pill button, at least 96 px tall so a ray or a pinch finds it.
 *
 * Primary is the lime-to-mint gradient sitting on a 6 px green lip; pressed, the lip collapses to 2 px
 * and the fill darkens. Secondary is a light frosted pill with a thin white rim. Hover is drawn by PICO
 * OS ([spatialHoverEffect]), which the design calls "glow + rim".
 *
 */
@Composable
internal fun SlButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: ButtonStyle = ButtonStyle.Primary,
    enabled: Boolean = true,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val tap = LocalTapSound.current
    val shape = RoundedCornerShape(fig(48f))
    val primary = style == ButtonStyle.Primary
    val lip = if (pressed) fig(2f) else fig(6f)
    Box(
        modifier =
            modifier
                .defaultMinSize(minWidth = fig(280f))
                .height(fig(96f))
                .offset3d(z = FLOATING_Z)
                .then(if (primary && enabled) Modifier.offset(y = fig(6f) - lip).depthShadow(fig(48f), PRIMARY_LIP, lip) else Modifier)
                .clip(shape)
                .background(
                    when {
                        !enabled -> Brush.linearGradient(listOf(Color.White.copy(alpha = 0.08f), Color.White.copy(alpha = 0.08f)))
                        primary && pressed -> PRIMARY_PRESSED
                        primary -> PRIMARY_FILL
                        else -> Brush.linearGradient(listOf(Color.White.copy(alpha = 0.08f), Color.White.copy(alpha = 0.08f)))
                    }
                )
                .then(
                    if (!primary) Modifier.border(fig(3f), if (pressed) RIM_MINT.copy(alpha = 0.6f) else Color.White.copy(alpha = if (enabled) 0.3f else 0.12f), shape)
                    else Modifier
                )
                .then(
                    if (enabled) {
                        Modifier.spatialHoverEffect()
                            .clickable(
                                interactionSource = interaction,
                                indication = LocalIndication.current,
                                role = Role.Button,
                                onClick = {
                                    tap()
                                    onClick()
                                },
                            )
                            .controllerHapticFeedback(interactionSource = interaction)
                    } else Modifier
                )
                .padding(horizontal = fig(52f)),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = BUTTON,
            color = when {
                !enabled -> INK.copy(alpha = 0.4f)
                primary -> DEEP_INK
                else -> INK
            },
            maxLines = 1,
        )
    }
}

/**
 * Quitting the game, set apart at the foot of a panel so it never reads as part of the card it sits
 * on: a hairline above it, then a quiet row with the exit icon and [label] ("Quit game"). Quitting
 * loses the playthrough, so it asks twice — the way a phone asks before deleting: the first tap
 * turns the row warm and its text into [confirm] for a few seconds, and only a second tap inside
 * that window calls [onQuit]. No dialog over the card; left alone, it quietly goes back.
 */
@Composable
internal fun QuitGameRow(label: String, confirm: String, onQuit: () -> Unit) {
    var armed by remember { mutableStateOf(false) }
    LaunchedEffect(armed) {
        if (armed) {
            delay(QUIT_CONFIRM_MS)
            armed = false
        }
    }
    val tap = LocalTapSound.current
    val tint = if (armed) QUIT_WARM else INK.copy(alpha = 0.72f)
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(fig(20f))) {
        Box(Modifier.width(fig(560f)).height(fig(2f)).background(Color.White.copy(alpha = 0.12f)))
        Row(
            modifier =
                Modifier.clip(RoundedCornerShape(fig(32f)))
                    .background(if (armed) QUIT_WARM.copy(alpha = 0.14f) else Color.Transparent)
                    .tappable { tap(); if (armed) onQuit() else armed = true }
                    .padding(horizontal = fig(28f), vertical = fig(14f)),
            horizontalArrangement = Arrangement.spacedBy(fig(14f)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SlIcon(R.drawable.ic_sl_exit, fig(40f), tint)
            Text(if (armed) confirm else label, style = SMALL, color = tint)
        }
    }
}

/** The armed Quit's colour: a warm coral, a gentle "are you sure", not an alarm. */
private val QUIT_WARM = Color(0xFFFFB199)

/** How long a first tap on Quit waits for the second. */
private const val QUIT_CONFIRM_MS = 3000L

/** Two buttons side by side, as on the result card and the moving-on panel. */
@Composable
internal fun ButtonRow(content: @Composable () -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(fig(24f)), verticalAlignment = Alignment.CenterVertically) { content() }
}

// ---------------------------------------------------------------------------------------------
// Small pieces: icons, pill, material tile, stars
// ---------------------------------------------------------------------------------------------

/** An `SL / Icon / *` glyph. They are drawn in Ink; [tint] recolours them. */
@Composable
internal fun SlIcon(resId: Int, size: Dp, tint: Color = INK) {
    Icon(painter = painterResource(resId), contentDescription = null, modifier = Modifier.size(size), tint = tint)
}

/** `SL / Pill`: a counter or status, with a sparkle. */
@Composable
internal fun SlPill(text: String, icon: Int = R.drawable.ic_sl_sparkle, iconTint: Color = RIM_MINT) {
    Row(
        modifier =
            Modifier.clip(RoundedCornerShape(fig(32f)))
                .background(Color.White.copy(alpha = 0.1f))
                .border(fig(2f), Color.White.copy(alpha = 0.16f), RoundedCornerShape(fig(32f)))
                .padding(horizontal = fig(24f), vertical = fig(12f)),
        horizontalArrangement = Arrangement.spacedBy(fig(12f)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SlIcon(icon, fig(32f), iconTint)
        Text(text = text, style = SMALL, color = INK)
    }
}

/**
 * A pill that floats on its own over the room (not on a panel): the panel's own green, solid, with a
 * mint rim and a shadow, so it reads against anything behind it.
 */
@Composable
internal fun FloatingPill(text: String, icon: Int = R.drawable.ic_sl_sparkle) {
    val shape = RoundedCornerShape(fig(36f))
    Row(
        modifier =
            Modifier.padding(BLEED)
                .softShadow(fig(36f))
                .clip(shape)
                .background(PANEL_FILL)
                .border(fig(3f), RIM_MINT.copy(alpha = 0.7f), shape)
                .padding(horizontal = fig(28f), vertical = fig(14f)),
        horizontalArrangement = Arrangement.spacedBy(fig(12f)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SlIcon(icon, fig(34f), RIM_MINT)
        Text(text = text, style = BODY_BOLD, color = INK)
    }
}

/**
 * The name floating over an item in the air, so every object reads at a glance: a plain `SL / Pill`
 * without the icon, which would give the answer away.
 */
@Composable
internal fun ItemLabel(text: String) {
    Box(
        modifier =
            Modifier.clip(RoundedCornerShape(fig(32f)))
                .background(PANEL_BOTTOM.copy(alpha = 0.9f))
                .border(fig(2f), Color.White.copy(alpha = 0.2f), RoundedCornerShape(fig(32f)))
                .padding(horizontal = fig(24f), vertical = fig(10f)),
    ) {
        Text(text = text, style = BODY_BOLD, color = INK)
    }
}

/**
 * `SL / Material Tile`: the material's colour and glyph on a rounded tile with a lip. The same colour
 * is on the 3D bin, the fact card and the what-you-learned rows.
 */
@Composable
internal fun MaterialTile(material: Material, size: Dp = fig(112f)) {
    val look = material.look
    val radius = size * (32f / 112f)
    val shape = RoundedCornerShape(radius)
    Box(
        modifier =
            Modifier.offset3d(z = FLOATING_Z)
                .size(size)
                .tileShadow(radius)
                .depthShadow(radius, look.lip, size * (10f / 112f))
                .clip(shape)
                .background(Brush.verticalGradient(listOf(look.top, look.base)))
                .border(size * (3f / 112f), Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.55f), Color.Transparent)), shape),
        contentAlignment = Alignment.Center,
    ) {
        SlIcon(look.icon, size * (64f / 112f))
    }
}

/** `SL / Stars`: three stars, the middle one bigger; [count] of them lit. */
@Composable
internal fun Stars(count: Int, size: Dp = fig(72f)) {
    Row(horizontalArrangement = Arrangement.spacedBy(fig(16f)), verticalAlignment = Alignment.CenterVertically) {
        for (i in 0 until 3) {
            val lit = i < count
            SlIcon(R.drawable.ic_sl_star, if (i == 1) size * 1.25f else size, if (lit) STREAK else Color.White.copy(alpha = 0.18f))
        }
    }
}

// ---------------------------------------------------------------------------------------------
// SL / Chapter Card
// ---------------------------------------------------------------------------------------------

/**
 * `SL / Chapter Card`: the big number, the chapter's name, one line and the way in. There is no icon
 * beside the number: on its own it would read like a button.
 */
@Composable
internal fun ChapterCard(number: Int, title: String, body: String, button: String, onClick: () -> Unit) {
    SlPanel(width = fig(720f), gap = fig(24f)) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Text(
                text = number.toString(),
                style =
                    fredoka(160f, FontWeight.Bold, 160f, lang = Lang.En)
                        .copy(
                            brush = Brush.verticalGradient(listOf(PRIMARY_START, PRIMARY_END)),
                            shadow = Shadow(PRIMARY_LIP, Offset(0f, 8f), blurRadius = 0f),
                        ),
            )
        }
        Headline(title)
        Body(body)
        SlButton(button, onClick)
    }
}

// ---------------------------------------------------------------------------------------------
// SL / Fact Card
// ---------------------------------------------------------------------------------------------

/**
 * `SL / Fact Card`, Open: the material, its share of the pile and the fact. Larger than the design's
 * 780 px card, since it is read from over a metre away; tapping it closes it.
 */
@Composable
internal fun FactCard(material: Material, fact: String, onClose: () -> Unit) {
    val tap = LocalTapSound.current
    val shape = RoundedCornerShape(fig(48f))
    Row(
        modifier =
            Modifier.padding(BLEED)
                .width(fig(1040f))
                .glow(fig(48f), material.look.base.copy(alpha = 0.35f))
                .softShadow(fig(48f))
                .clip(shape)
                .background(PANEL_FILL)
                .border(fig(5f), material.look.base, shape)
                .tappable { tap(); onClose() }
                .padding(fig(40f)),
        horizontalArrangement = Arrangement.spacedBy(fig(32f)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MaterialTile(material, fig(150f))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(fig(12f))) {
            Text(material.label.text, style = H1, color = INK)
            Text(Copy.shareOfPile(material.share).text, style = BODY_BOLD, color = MUTED)
            Text(fact, style = nunito(36f, FontWeight.SemiBold, 50f), color = INK)
        }
    }
}

// ---------------------------------------------------------------------------------------------
// SL / HUD and SL / Feedback
// ---------------------------------------------------------------------------------------------

/**
 * `SL / HUD`: the level chip, the sorted-of-goal bar and the timer, which turns amber in the last ten
 * seconds.
 */
@Composable
internal fun Hud(level: Int, sorted: Int, goal: Int, secondsLeft: Int, onLevels: () -> Unit) = HudScale {
    val last = secondsLeft <= 10
    Row(
        modifier =
            Modifier.padding(BLEED)
                .width(fig(900f))
                .softShadow(fig(48f))
                // Not clipped: the timer's glow in the last ten seconds spills past the HUD's edge.
                .background(PANEL_BOTTOM.copy(alpha = 0.88f), RoundedCornerShape(fig(48f)))
                .border(fig(2f), Color.White.copy(alpha = 0.14f), RoundedCornerShape(fig(48f)))
                .padding(start = fig(12f), end = fig(16f), top = fig(12f), bottom = fig(12f)),
        horizontalArrangement = Arrangement.spacedBy(fig(24f)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.height(fig(72f)).clip(RoundedCornerShape(fig(36f))).background(Brush.verticalGradient(listOf(PRIMARY_START, PRIMARY_END))).padding(horizontal = fig(24f)),
            contentAlignment = Alignment.Center,
        ) {
            Text(Copy.level(level).text, style = BUTTON, color = DEEP_INK)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(fig(8f))) {
            Row(horizontalArrangement = Arrangement.spacedBy(fig(8f)), verticalAlignment = Alignment.Bottom) {
                Text("$sorted / $goal", style = BODY_BOLD_FIGURES, color = INK)
                Text(Copy.sorted.text, style = SMALL, color = MUTED)
            }
            Box(Modifier.fillMaxWidth().height(fig(16f)).clip(RoundedCornerShape(fig(8f))).background(Color.White.copy(alpha = 0.14f))) {
                Box(
                    Modifier.fillMaxWidth((sorted.toFloat() / goal).coerceIn(0f, 1f))
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(fig(8f)))
                        .background(Brush.horizontalGradient(listOf(PRIMARY_START, PRIMARY_END)))
                )
            }
        }
        Row(
            modifier =
                Modifier.height(fig(72f))
                    .then(if (last) Modifier.glow(fig(36f), NOT_THIS_ONE.copy(alpha = 0.6f)) else Modifier)
                    .clip(RoundedCornerShape(fig(36f)))
                    .background(if (last) NOT_THIS_ONE else Color.White.copy(alpha = 0.1f))
                    .padding(horizontal = fig(22f)),
            horizontalArrangement = Arrangement.spacedBy(fig(10f)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val ink = if (last) Color(0xFF3A2200) else INK
            SlIcon(R.drawable.ic_sl_timer, fig(40f), ink)
            Text(formatClock(secondsLeft), style = BUTTON_FIGURES, color = ink)
        }
        // A way out of the round: to the level picker.
        val tap = LocalTapSound.current
        Box(
            modifier =
                Modifier.height(fig(72f))
                    .clip(RoundedCornerShape(fig(36f)))
                    .background(Color.White.copy(alpha = 0.1f))
                    .border(fig(2f), Color.White.copy(alpha = 0.2f), RoundedCornerShape(fig(36f)))
                    .tappable { tap(); onLevels() }
                    .padding(horizontal = fig(24f)),
            contentAlignment = Alignment.Center,
        ) {
            Text(Copy.levels.text, style = BUTTON, color = INK)
        }
    }
}

/**
 * The countdown's word, alone on its panel: padded so the pop's overshoot and the glyphs' overhang
 * have room past the word.
 */
@Composable
internal fun CountdownWord(text: String) {
    Box(Modifier.padding(horizontal = BLEED * 3, vertical = BLEED)) { BigWord(text) }
}

internal fun formatClock(seconds: Int): String = "%d:%02d".format(seconds / 60, seconds % 60)

/**
 * `SL / Feedback`: the banner that rises over the bin after a drop. Colour is never the only cue: the
 * badge's icon and the wording change too.
 */
@Composable
internal fun FeedbackBanner(feedback: Feedback) {
    val (accent, icon) =
        when (feedback.kind) {
            FeedbackKind.Right, FeedbackKind.SecondTry -> RIGHT to R.drawable.ic_sl_check
            FeedbackKind.Tricky -> RIGHT to R.drawable.ic_sl_sparkle
            FeedbackKind.Wrong -> NOT_THIS_ONE to R.drawable.ic_sl_info
            FeedbackKind.Streak -> STREAK to R.drawable.ic_sl_sparkle
            FeedbackKind.LastTenSeconds -> NOT_THIS_ONE to R.drawable.ic_sl_timer
        }
    val shape = RoundedCornerShape(fig(44f))
    Row(
        modifier =
            Modifier.padding(BLEED)
                .glow(fig(44f), accent.copy(alpha = 0.35f))
                .softShadow(fig(44f))
                .clip(shape)
                .background(PANEL_BOTTOM.copy(alpha = 0.94f))
                .border(fig(4f), accent, shape)
                .padding(start = fig(22f), end = fig(32f), top = fig(18f), bottom = fig(18f)),
        horizontalArrangement = Arrangement.spacedBy(fig(20f)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(fig(72f)).clip(CircleShape).background(accent), contentAlignment = Alignment.Center) {
            SlIcon(icon, fig(44f), if (feedback.kind == FeedbackKind.Right || feedback.kind == FeedbackKind.SecondTry || feedback.kind == FeedbackKind.Tricky) INK else DEEP_INK)
        }
        Column(verticalArrangement = Arrangement.spacedBy(fig(2f))) {
            Text(feedback.title.text, style = H2, color = accent)
            feedback.line?.let { Text(it.text, style = BODY, color = INK, modifier = Modifier.width(fig(560f))) }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// SL / Learn Row, SL / Level Tile, Station card
// ---------------------------------------------------------------------------------------------

/**
 * `SL / Learn Row`: an item, the bin it belongs in and why. [onPaper] is the home-rules note's
 * printed version: dark ink on cream.
 */
@Composable
internal fun LearnRow(item: Item, onPaper: Boolean = false) {
    val nameInk = if (onPaper) Color(0xFF1F2A26) else INK
    val binInk = if (onPaper) Color(0xFF1E7A52) else RIM_MINT
    val reasonInk = if (onPaper) Color(0xFF55615C) else MUTED
    Row(
        modifier =
            Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(fig(28f)))
                .background(if (onPaper) Color.Black.copy(alpha = 0.04f) else Color.White.copy(alpha = 0.06f))
                .padding(horizontal = fig(20f), vertical = fig(16f)),
        horizontalArrangement = Arrangement.spacedBy(fig(24f)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MaterialTile(item.material, fig(72f))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(fig(2f))) {
            Row(horizontalArrangement = Arrangement.spacedBy(fig(12f)), verticalAlignment = Alignment.CenterVertically) {
                Text(item.name.text, style = BODY_BOLD, color = nameInk)
                SlIcon(R.drawable.ic_sl_arrow, fig(32f), reasonInk)
                Text(item.material.label.text, style = BODY_BOLD, color = binInk)
            }
            Text(item.reason.text, style = SMALL, color = reasonInk)
        }
    }
}

/** One figure on the result card: a big value over a small label, half the card wide. */
@Composable
internal fun StatBlock(value: String, label: String) {
    Column(
        modifier = Modifier.width(fig(370f)).clip(RoundedCornerShape(fig(28f))).background(Color.White.copy(alpha = 0.06f)).padding(vertical = fig(20f)),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(value, style = H1_FIGURES, color = INK)
        Text(label, style = SMALL, color = MUTED)
    }
}

internal enum class TileState { Done, Current, Locked }

/** `SL / Level Tile`: a level's number and stars; the current one is lit, locked ones show a lock. Sized so six fit across the level card. */
@Composable
internal fun LevelTile(level: Int, state: TileState, stars: Int, onClick: (() -> Unit)? = null) {
    val shape = RoundedCornerShape(fig(28f))
    val tap = LocalTapSound.current
    Column(
        modifier =
            Modifier.width(fig(112f))
                .height(fig(136f))
                .then(if (state == TileState.Current) Modifier.depthShadow(fig(28f), PRIMARY_LIP, fig(6f)) else Modifier)
                .clip(shape)
                .then(if (onClick != null && state != TileState.Locked) Modifier.tappable { tap(); onClick() } else Modifier)
                .background(
                    if (state == TileState.Current) Brush.verticalGradient(listOf(PRIMARY_START, PRIMARY_END))
                    else Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.08f), Color.White.copy(alpha = 0.08f)))
                )
                .border(fig(2f), Color.White.copy(alpha = if (state == TileState.Locked) 0.08f else 0.16f), shape),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        when (state) {
            TileState.Locked -> {
                SlIcon(R.drawable.ic_sl_lock, fig(44f), MUTED.copy(alpha = 0.6f))
                Text("$level", style = nunito(24f, FontWeight.Bold, 32f, lang = Lang.En), color = MUTED.copy(alpha = 0.6f))
            }
            else -> {
                val ink = if (state == TileState.Current) DEEP_INK else INK
                Text("$level", style = H1_FIGURES, color = ink)
                Row(horizontalArrangement = Arrangement.spacedBy(fig(2f))) {
                    for (i in 0 until 3) SlIcon(R.drawable.ic_sl_star, fig(22f), if (i < stars) STREAK else ink.copy(alpha = 0.25f))
                }
            }
        }
    }
}

/**
 * The card over an opened bin in Reuse it, after the design's `SL / Station Card`: the material's
 * tile, a "BECOMES" chip, what it turns into and two sentences. "Everything else" takes the amber of
 * "Not this one" instead of the material's colour, because nothing comes of it.
 */
@Composable
internal fun BecomesCard(material: Material, title: String, body: String) {
    val nothing = material == Material.Other
    val accent = if (nothing) NOT_THIS_ONE else RIM_MINT
    SlPanel(width = fig(640f), rim = rimOf(accent), padding = fig(40f), gap = fig(20f), horizontalAlignment = Alignment.Start) {
        Row(horizontalArrangement = Arrangement.spacedBy(fig(20f)), verticalAlignment = Alignment.CenterVertically) {
            MaterialTile(material, fig(104f))
            Column(verticalArrangement = Arrangement.spacedBy(fig(8f))) {
                Box(Modifier.clip(RoundedCornerShape(fig(20f))).background(accent).padding(horizontal = fig(16f), vertical = fig(6f))) {
                    Text((if (nothing) Copy.cantBeRecycled else Copy.becomes).text.uppercase(), style = EYEBROW, color = DEEP_INK)
                }
                Text(title, style = H2, color = INK)
            }
        }
        Body(body, align = TextAlign.Start)
    }
}

// ---------------------------------------------------------------------------------------------
// Logo and the home-rules note
// ---------------------------------------------------------------------------------------------

/** The slot at the top of the title panel where the 3D title stands: the panel's inner width, at the title's 1.6:1. */
internal val TITLE_SLOT_WIDTH = fig(768f)
internal val TITLE_SLOT_HEIGHT = fig(400f)

/** Where the slot's top edge is below the panel's: the panel's padding. */
internal val TITLE_SLOT_TOP = fig(56f)

/** Keeps the title panel's top free for the 3D title, which the Stage places over this slot. */
@Composable
internal fun TitleSlot() {
    Spacer(Modifier.width(TITLE_SLOT_WIDTH).height(TITLE_SLOT_HEIGHT))
}

private val PAPER = Color(0xFFFFF8E7)

/**
 * "Home rules", shown as "Your learnings": what this playthrough got wrong first, and where
 * each thing really goes. Styled like a printed note stuck to a fridge — cream paper, a magnet on top
 * and a soft paper shadow.
 */
@Composable
internal fun LearningsNote(items: List<Item>, onDone: () -> Unit) {
    Box(Modifier.padding(BLEED), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier =
                Modifier.padding(top = fig(20f))
                    .width(fig(820f))
                    .softShadow(fig(12f))
                    .clip(RoundedCornerShape(fig(12f)))
                    .background(PAPER)
                    .padding(start = fig(56f), end = fig(56f), top = fig(52f), bottom = fig(56f)),
            verticalArrangement = Arrangement.spacedBy(fig(20f)),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(Copy.yourLearnings.text, style = H1, color = Color(0xFF1F2A26), modifier = Modifier.fillMaxWidth())
            Text(
                Copy.learningsIntro.text,
                style = BODY,
                color = Color(0xFF55615C),
                modifier = Modifier.fillMaxWidth(),
            )
            Box(Modifier.fillMaxWidth().height(fig(3f)).background(Color(0xFF1F2A26).copy(alpha = 0.15f)))
            if (items.isEmpty()) {
                SlIcon(R.drawable.ic_sl_star, fig(120f), STREAK)
                Text(
                    Copy.allRight.text,
                    style = BODY,
                    color = Color(0xFF1F2A26),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                items.forEach { LearnRow(it, onPaper = true) }
            }
            SlButton(Copy.done.text, onDone)
        }
        // The magnet.
        Box(Modifier.size(fig(56f)).clip(CircleShape).background(Brush.verticalGradient(listOf(Color(0xFFFF7A6B), Color(0xFFD9473A)))))
    }
}

// ---------------------------------------------------------------------------------------------
// Settings: the way in, the switches and the language picker
// ---------------------------------------------------------------------------------------------

/** The frosted chip that opens the settings, on the title and the ending: the gear and the word. */
@Composable
internal fun SettingsChip(onClick: () -> Unit) {
    val tap = LocalTapSound.current
    Row(
        modifier =
            Modifier.clip(RoundedCornerShape(fig(32f)))
                .background(Color.White.copy(alpha = 0.06f))
                .border(fig(2f), Color.White.copy(alpha = 0.16f), RoundedCornerShape(fig(32f)))
                .tappable { tap(); onClick() }
                .padding(horizontal = fig(28f), vertical = fig(14f)),
        horizontalArrangement = Arrangement.spacedBy(fig(14f)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SlIcon(R.drawable.ic_sl_settings, fig(40f), INK)
        Text(Copy.settings.text, style = SMALL, color = INK)
    }
}

/**
 * The settings, reachable from anywhere in the game: a round glass button with the gear, standing on
 * its own beside the main panel — the ornament of the experience, like a window's controls. Small and
 * quiet, so it never competes with the card in front, but always where the hand expects it.
 */
@Composable
internal fun SettingsOrb(onClick: () -> Unit) {
    val tap = LocalTapSound.current
    Box(Modifier.padding(BLEED)) {
        Box(
            modifier =
                Modifier.size(fig(132f))
                    .softShadow(fig(66f))
                    .clip(CircleShape)
                    .background(PANEL_FILL)
                    .border(fig(4f), PANEL_RIM, CircleShape)
                    .tappable { tap(); onClick() },
            contentAlignment = Alignment.Center,
        ) {
            SlIcon(R.drawable.ic_sl_settings, fig(56f), INK)
        }
    }
}

/** One row of the settings panel: the setting's icon and name, and its control on the right. */
@Composable
private fun SettingRow(icon: Int, label: String, active: Boolean, modifier: Modifier = Modifier, control: @Composable () -> Unit) {
    Row(
        modifier =
            modifier.fillMaxWidth()
                .clip(RoundedCornerShape(fig(32f)))
                .background(Color.White.copy(alpha = 0.06f))
                .padding(start = fig(28f), end = fig(16f), top = fig(16f), bottom = fig(16f)),
        horizontalArrangement = Arrangement.spacedBy(fig(20f)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SlIcon(icon, fig(48f), if (active) RIM_MINT else MUTED)
        Text(label, style = BODY_BOLD, color = INK, modifier = Modifier.weight(1f))
        control()
    }
}

/** An on/off setting; the whole row is the switch. */
@Composable
internal fun SettingSwitch(icon: Int, label: String, on: Boolean, onToggle: () -> Unit) {
    val tap = LocalTapSound.current
    // The tap sound plays after the change, so switching the sounds on is heard and off is not.
    SettingRow(icon, label, on, Modifier.tappable { onToggle(); tap() }) {
        Box(
            Modifier.width(fig(112f)).height(fig(60f)).clip(RoundedCornerShape(fig(30f)))
                .background(if (on) Brush.horizontalGradient(listOf(PRIMARY_START, PRIMARY_END)) else Brush.linearGradient(listOf(Color.White.copy(alpha = 0.14f), Color.White.copy(alpha = 0.14f))))
                .padding(fig(6f)),
            contentAlignment = if (on) Alignment.CenterEnd else Alignment.CenterStart,
        ) {
            Box(Modifier.size(fig(48f)).clip(CircleShape).background(if (on) DEEP_INK else INK))
        }
    }
}

/**
 * The language setting: a segment per language, each named in its own language and in its own
 * face, so the player finds theirs whichever is on. The chosen one is lit like a primary button.
 */
@Composable
internal fun LanguagePicker(label: String, names: Map<Lang, String>, current: Lang, onPick: (Lang) -> Unit) {
    val tap = LocalTapSound.current
    SettingRow(R.drawable.ic_sl_language, label, active = true) {
        Row(
            Modifier.clip(RoundedCornerShape(fig(30f))).background(Color.White.copy(alpha = 0.1f)).padding(fig(6f)),
            horizontalArrangement = Arrangement.spacedBy(fig(6f)),
        ) {
            names.forEach { (lang, name) ->
                val chosen = lang == current
                Box(
                    Modifier.height(fig(60f))
                        .defaultMinSize(minWidth = fig(132f))
                        .clip(RoundedCornerShape(fig(26f)))
                        .then(if (chosen) Modifier.background(PRIMARY_FILL) else Modifier)
                        .tappable { tap(); onPick(lang) }
                        .padding(horizontal = fig(24f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(name, style = nunito(28f, FontWeight.ExtraBold, 36f, lang = lang), color = if (chosen) DEEP_INK else INK, maxLines = 1)
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Shared drawing
// ---------------------------------------------------------------------------------------------

/** The hard, unblurred lip under a chunky control: the shape again, [depth] lower, in [color]. */
private fun Modifier.depthShadow(radius: Dp, color: Color, depth: Dp): Modifier = drawBehind {
    drawRoundRect(color = color, topLeft = Offset(0f, depth.toPx()), size = size, cornerRadius = CornerRadius(radius.toPx()))
}

/**
 * A soft shadow around a tile, so it reads as standing off the surface. Centred on it, like every
 * soft shadow here: the tile's depth comes from its solid lip ([depthShadow]), not from the blur.
 */
private fun Modifier.tileShadow(radius: Dp): Modifier = drawBehind {
    for (i in 3 downTo 1) {
        val grow = 3.dp.toPx() * i
        drawRoundRect(
            color = SHADOW.copy(alpha = 0.14f),
            topLeft = Offset(-grow, -grow),
            size = Size(size.width + grow * 2, size.height + grow * 2),
            cornerRadius = CornerRadius(radius.toPx() + grow),
        )
    }
}

/** A soft halo around the shape, built from a few widening, fainter copies of it. */
internal fun Modifier.glow(radius: Dp, color: Color): Modifier = drawBehind {
    val steps = 4
    for (i in steps downTo 1) {
        val grow = 6.dp.toPx() * i
        drawRoundRect(
            color = color.copy(alpha = color.alpha * 0.22f),
            topLeft = Offset(-grow, -grow),
            size = Size(size.width + grow * 2, size.height + grow * 2),
            cornerRadius = CornerRadius(radius.toPx() + grow),
        )
    }
}

/**
 * The panels' soft shadow, as a few fading copies around the panel. Centred on it, not dropped below
 * as in the design (0 24 60): floating in the room, an offset halo reads as a misplaced blur.
 */
private fun Modifier.softShadow(radius: Dp): Modifier = drawBehind {
    for (i in 4 downTo 1) {
        val grow = 4.dp.toPx() * i
        drawRoundRect(
            color = SHADOW.copy(alpha = 0.12f),
            topLeft = Offset(-grow, -grow),
            size = Size(size.width + grow * 2, size.height + grow * 2),
            cornerRadius = CornerRadius(radius.toPx() + grow),
        )
    }
}

/**
 * Everything a tappable thing on a panel shares: the hover highlight, the press, and the rumble.
 * PICO OS delivers ray and pinch hits on a panel as ordinary pointer events, so this is plain Compose
 * click handling. [spatialHoverEffect] goes before `clickable` so it covers the same area.
 */
@Composable
private fun Modifier.tappable(onClick: () -> Unit): Modifier {
    val interaction = remember { MutableInteractionSource() }
    return spatialHoverEffect()
        .clickable(interactionSource = interaction, indication = LocalIndication.current, role = Role.Button, onClick = onClick)
        .controllerHapticFeedback(interactionSource = interaction)
}

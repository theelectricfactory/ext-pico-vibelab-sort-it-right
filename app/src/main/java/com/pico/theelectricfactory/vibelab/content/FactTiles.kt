package com.pico.theelectricfactory.vibelab.content

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.resource.BlendingMode
import com.pico.spatial.core.ecs.resource.MaterialCullingMode
import com.pico.spatial.core.ecs.resource.MeshResource
import com.pico.spatial.core.ecs.resource.TextureResource
import com.pico.spatial.core.ecs.resource.UnlitMaterial
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.Vector3
import com.pico.theelectricfactory.vibelab.R
import com.pico.theelectricfactory.vibelab.game.Material
import kotlinx.coroutines.yield

/*
 * Know it's "?" tiles: one per layer of the pile, standing in front of it. They are 3D, not panels, so
 * they are tapped like the layers themselves — a collider, the system's hover highlight, and the same
 * tap gesture — and never fight a layer's collider for the ray.
 *
 * Each is a rounded block in the material's colour with its icon on the front, and a badge on its
 * corner: a white "?" until the fact is read, a green check after. The entity is named
 * `fact_<material>`, which the stage's tap handler reads as a tap on that layer.
 */

/** The tile's face, its thickness and the rounding of its edges (metres). */
private const val TILE = 0.09f
private const val DEPTH = 0.03f
private const val ROUND = 0.016f

/** How much room around the tile the ray may hit: a little more than the tile, so it is easy to catch. */
private const val HIT = 0.13f

/** The tiles' breathing: how much they swell, and half a breath (seconds). */
private const val PULSE_SCALE = 1.1f
private const val PULSE_HALF_PERIOD = 0.65f

private const val ICON = TILE * 0.62f
private const val BADGE = 0.042f
private const val BITMAP = 256

/** One tile. [root] is placed and shown; [unread] and [read] are its two badges. */
internal class FactTile(val material: Material, val root: Entity, private val body: Entity, private val unread: Entity, private val read: Entity) {
    private var pulse: java.io.Closeable? = null

    /** Whether the ray can hover and tap it; off while a panel in front of the pile needs the taps. */
    fun setTappable(on: Boolean) = body.setInteractive(on)

    /**
     * The invitation to tap: the block swells and settles, over and over, [delay] seconds after the
     * others so the pile ripples. Off, it is back to its size. It must be on show to start.
     */
    fun setPulsing(on: Boolean, delay: Float = 0f) {
        pulse?.close()
        pulse = null
        body.setScale(1f)
        if (on) pulse = body.loop { pulse(1f, PULSE_SCALE, PULSE_HALF_PERIOD, delay = delay) }
    }

    fun setRead(done: Boolean) {
        unread.enabled = !done
        read.enabled = done
    }
}

/** Makes the seven tiles, hidden. Placed by [Room] at the pile's bubble spots. */
internal suspend fun makeFactTiles(context: Context): Map<Material, FactTile> {
    val fredoka = runCatching { context.resources.getFont(R.font.fredoka) }.getOrDefault(Typeface.DEFAULT_BOLD)
    val questionTex = texture(badgeBitmap(Color.White) { canvas, size -> glyph(canvas, size, "?", DEEP_INK, fredoka) })
    val checkTex = texture(badgeBitmap(RIGHT) { canvas, size -> icon(context, canvas, R.drawable.ic_sl_check, size * 0.62f, Color.White, size) })
    val iconMesh = MeshResource.createPlane(ICON, ICON).apply { toGlobal() }
    val badgeMesh = MeshResource.createPlane(BADGE, BADGE).apply { toGlobal() }

    val out = mutableMapOf<Material, FactTile>()
    for (m in Material.entries) {
        val look = m.look
        val root = group("fact_${m.name.lowercase()}_spot")
        // The block, which carries the collider and the hover highlight.
        val body = part(box(TILE, TILE, DEPTH, ROUND), pbr(look.base.toColor4(), roughness = 0.45f))
        body.setName("fact_${m.name.lowercase()}")
        body.makeInteractive(Vector3(HIT, HIT, DEPTH + 0.04f))
        root.addChild(body)

        val iconTex = texture(Bitmap.createBitmap(BITMAP, BITMAP, Bitmap.Config.ARGB_8888).also { icon(context, Canvas(it), look.icon, BITMAP.toFloat(), Color.White, BITMAP.toFloat()) })
        body.addChild(part(iconMesh, decal(iconTex), Vector3(0f, 0f, DEPTH / 2 + 0.001f)))

        val corner = Vector3(TILE / 2 - BADGE * 0.2f, TILE / 2 - BADGE * 0.2f, DEPTH / 2 + 0.006f)
        val unread = part(badgeMesh, decal(questionTex), corner)
        val read = part(badgeMesh, decal(checkTex), corner)
        body.addChild(unread)
        body.addChild(read)

        val tile = FactTile(m, root, body, unread, read)
        tile.setRead(false)
        root.enabled = false
        out[m] = tile
        yield()
    }
    return out
}

private fun texture(bitmap: Bitmap): TextureResource = TextureResource.create(bitmap).apply { toGlobal() }

/** A see-through, unlit material showing [tex]: icons and badges keep their colours whatever the light. */
private fun decal(tex: TextureResource) =
    UnlitMaterial.create(BlendingMode.TRANSPARENT).apply {
        setBaseColorTexture(tex)
        setBaseColor(Color4(1f, 1f, 1f, 1f))
        setCullingMode(MaterialCullingMode.NONE)
        toGlobal()
    }

/** A round badge filled with [fill], with whatever [draw] puts on it. */
private fun badgeBitmap(fill: Color, draw: (Canvas, Float) -> Unit): Bitmap {
    val bmp = Bitmap.createBitmap(BITMAP, BITMAP, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    val s = BITMAP.toFloat()
    canvas.drawCircle(s / 2, s / 2, s / 2 - 2f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = fill.toArgb() })
    draw(canvas, s)
    return bmp
}

private fun glyph(canvas: Canvas, size: Float, text: String, color: Color, face: Typeface) {
    val paint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color.toArgb()
            typeface = Typeface.create(face, Typeface.BOLD)
            textSize = size * 0.7f
            textAlign = Paint.Align.CENTER
        }
    val y = size / 2 - (paint.descent() + paint.ascent()) / 2
    canvas.drawText(text, size / 2, y, paint)
}

/** Draws the vector drawable [res] in [color], [size] across, centred in a [box] square. */
private fun icon(context: Context, canvas: Canvas, res: Int, size: Float, color: Color, box: Float) {
    val d = context.getDrawable(res)?.mutate() ?: return
    d.setTint(color.toArgb())
    val o = ((box - size) / 2).toInt()
    d.setBounds(o, o, o + size.toInt(), o + size.toInt())
    d.draw(canvas)
}

package com.pico.theelectricfactory.vibelab.content

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.ModelComponent
import com.pico.spatial.core.ecs.SortAsUIElementComponent
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.Vector3

/*
 * The immersive sky: a gradient dome all around the player, in the app's palette — the panels' deep
 * green overhead, a soft mint-cyan light at the horizon, the panels' darker green underfoot. It hides
 * the real room, so it is an option (Settings), off by default.
 *
 * It is the SkyGradient shader (in `assets/fx/Fx.bundle`) on a big sphere centred at eye height.
 * The colour depends only on how high the direction to each point is — no texture, no UVs — so there
 * is no seam anywhere on the sphere, and the colours meet through smoothstep curves, so no line marks
 * where one ends and the next begins. A whisper of noise dithers the gradient against 8-bit banding.
 *
 * Always opaque, and switched on and off at once (see [show]).
 */
internal class Sky private constructor(val root: Entity) {
    /** Shows or hides the sky, at once. */
    fun show(on: Boolean) {
        root.enabled = on
    }

    companion object {
        /** Far enough that nothing in the experience reaches it (the pile is 2.3 m out). */
        private const val RADIUS = 15f

        /** The horizon sits at about eye height, as a real one does. */
        private const val CENTRE_HEIGHT = 1.5f

        /** SortAsUIElementComponent's distance bias: negative draws earlier, behind the 2D UI. */
        private const val BEHIND_THE_PANELS = -1000f

        /**
         * A palette colour as the shader wants it: the engine brightens unlit colours by about 1.6x,
         * so they are scaled down to land on the palette's own values.
         */
        private fun linear(c: Color): Color4 = Color4(c.red * 0.64f, c.green * 0.64f, c.blue * 0.64f, 1f)

        /** The sky, hidden; null without shaders. */
        fun create(): Sky? {
            val material = Shaders.sky() ?: return null
            // Sorted with the panels (below), the sky would otherwise be drawn over the room's 3D — the
            // bins and the items vanished behind it. With depth, anything nearer still wins.
            material.setDepthTest(true)
            material.setDepthWrite(true)
            // A sunset in the app's palette: deep teal overhead, the rims' cyan, a warm peach-gold
            // horizon from the sun accent, the mint below it, and the panels' deep green underfoot.
            material.set("Zenith", linear(Color(0xFF17465A)))
            material.set("Sky", linear(RIM_CYAN))
            material.set("Horizon", linear(lerp(RIM_SUN, Color.White, 0.35f)))
            material.set("GroundNear", linear(RIM_MINT))
            material.set("Nadir", linear(PANEL_BOTTOM))
            material.set("GlowColor", linear(lerp(RIM_SUN, Color.White, 0.5f)))
            material.set("GlowStrength", 0.4f)
            val root = Entity().apply {
                setName("sky")
                components.set(ModelComponent(sphere(RADIUS), material))
                // Sorted with the panels (2D UI), far behind them. Without it the OS composites each panel
                // by cutting its whole layer out of the scene, so every transparent pixel of a panel —
                // its margin, its rounded corners — showed the real room instead of the sky.
                components.set(SortAsUIElementComponent(BEHIND_THE_PANELS))
                place(Vector3(0f, CENTRE_HEIGHT, 0f))
                enabled = false
            }
            return Sky(root)
        }
    }
}

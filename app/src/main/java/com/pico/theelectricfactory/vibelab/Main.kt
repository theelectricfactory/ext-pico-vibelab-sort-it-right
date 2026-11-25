package com.pico.theelectricfactory.vibelab

import com.pico.spatial.ui.foundation.dsl.DefaultStage
import com.pico.spatial.ui.foundation.dsl.SpatialAppScope
import com.pico.theelectricfactory.vibelab.content.NewLifeStage
import com.pico.theelectricfactory.vibelab.theme.NewLifeTheme

/**
 * The app is full space only: it plays in the player's own room, so its default container is a
 * Stage and launching opens it straight away; there is no shared-space mode.
 * The Stage's id and style (Mixed: the real room stays visible) live in the manifest.
 */
fun mainApp(scope: SpatialAppScope) =
    with(scope) { DefaultStage { NewLifeTheme { NewLifeStage() } } }

package com.localingo.ui

// StageCard.kt
//
// What this file does: it draws the card that holds one page on the living stage: the theme's stage card (Clay's
// cream tile with a hairline, on a sand ledge, with round corners), from the card's top edge to just above the
// bottom of the window, 12 dp from each side. Today's card starts lower (its top edge is the "hero" line, with room
// for a big Gallito above it); every other page's card starts higher. The page's content goes inside, with room at
// the sides, at the top and above the ledge; nothing in a card scrolls (a short step may draw its own content larger,
// see CardZoom.kt). Gallito stands on the card's top edge: the card marks its top edge as his perch, at the place
// along it that the page asks for, and marks it again for each new step of the page, so he hops in place (or along
// the edge) at every step change, as in the old app.
//
// How it fits: every page (Today, Settings, the three tasks) draws its content inside one StageCard. StageFrame draws
// the scene and the shelf behind it at the same top edge (stageCardTop), and the screen change (ScreenChange.kt) moves
// whole cards in and out. The perch mark is the gallito module's (gallitoPerch); a page that is leaving gets a stage
// nobody draws (MainActivity), so only the shown card is his perch.

import android.graphics.drawable.Drawable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.localingo.R
import com.localingo.gallito.GallitoStage
import com.localingo.gallito.gallitoPerch
import com.localingo.ui.theme.drawableBehind
import com.localingo.ui.theme.rememberThemeDrawable

/** Where along a card's top edge Gallito stands: in the middle (most pages) or near the left, by the header. */
const val PERCH_MIDDLE: Float = 0.5f
const val PERCH_TAB_CORNER: Float = 0.24f

/**
 * Takes [hero] (true for Today's card); gives back where the card's top edge is, from the top of the window: under
 * the status bar, the hero line (stage_tile_top_hero) for Today and the higher line (stage_tile_top) for every other
 * page.
 */
@Composable
fun stageCardTop(hero: Boolean): Dp {
    val statusBar: Dp = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    if (hero) {
        return statusBar + dimensionResource(R.dimen.stage_tile_top_hero)
    }
    return statusBar + dimensionResource(R.dimen.stage_tile_top)
}

/**
 * The card of one page, filling the window under its top edge. [gallito] is the stage Gallito's perch is marked on;
 * he stands on the card's top edge at [perchAlong] of its width (PERCH_MIDDLE or PERCH_TAB_CORNER), big on Today's
 * card ([hero] true) and smaller on the others. [step] is the page's step shown now (null for a page of one step):
 * when it changes, he hops. Draws [content] inside, top to bottom. Gives back nothing.
 */
@Composable
fun StageCard(
    gallito: GallitoStage,
    hero: Boolean = false,
    perchAlong: Float = PERCH_MIDDLE,
    step: Any? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val tile: Drawable = rememberThemeDrawable(R.attr.stageCardBackground)
    val margin: Dp = dimensionResource(R.dimen.stage_card_margin)
    // Under the card: the navigation bar, or the keyboard while it is open, then the margin.
    val bottomBar: Dp = WindowInsets.safeDrawing.asPaddingValues().calculateBottomPadding()
    var perchHeight: Dp = dimensionResource(R.dimen.gallito_height_card)
    if (hero) {
        perchHeight = dimensionResource(R.dimen.gallito_height_hero)
    }

    Box(
        modifier = Modifier
            // The card's place in the window: under its top edge, 12 dp from the sides and the bottom.
            .fillMaxSize()
            .padding(top = stageCardTop(hero), start = margin, end = margin, bottom = margin + bottomBar)
            // The tile and its ledge behind the content.
            .drawableBehind(tile),
    ) {
        // The perch: a line as wide as the card at its top edge, with no height (the gallito module finds such a line
        // where it is: its two ends). It is made again when the place along it or the step changes, so Gallito hops
        // to the new place (or in place, for a new step) instead of jumping there or standing still.
        key(perchAlong, step) {
            Spacer(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(0.dp)
                    .gallitoPerch(stage = gallito, along = perchAlong, height = perchHeight),
            )
        }
        // The content, with room at the sides, at the top and above the ledge.
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    start = dimensionResource(R.dimen.stage_card_padding),
                    end = dimensionResource(R.dimen.stage_card_padding),
                    top = dimensionResource(R.dimen.stage_card_padding_top),
                    bottom = dimensionResource(R.dimen.stage_card_padding_bottom) +
                        dimensionResource(R.dimen.stage_card_ledge),
                ),
            content = content,
        )
    }
}

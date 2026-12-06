package com.localingo.ui

// StageFrame.kt
//
// What this file does: it draws the frame every page shares, the living stage: the scene behind everything (the sky,
// the clouds, the sun, the shelf with its pot and books, the ground), then the cards of the pages, then the round keys
// over the sky (Today's Settings key at the top right, a task's terminate key at the top left). The scene never moves
// sideways; only its shelf moves, to the shown card's top edge, in the time a screen change takes (Today's card is
// lower than the others'). With the phone's animations removed, the shelf is there at once.
//
// How it fits: MainActivity draws one StageFrame for the whole window, inside the window's one Gallito
// (GallitoPage), and puts the screen change (ScreenChange.kt) with the shown page's card in it. The scene is
// StageScene.kt; the card's top edge is StageCard.kt's stageCardTop; the keys are RoundKeys.

import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.unit.Dp
import com.localingo.R
import com.localingo.animation.Motion

/**
 * The living stage. [hero] says whether the shown card is Today's (its top edge is lower; the shelf follows it).
 * [startKey] and [endKey] are the round keys over the sky at the top left and the top right (null: no key there).
 * [cards] draws the pages' cards. Gives back nothing.
 */
@Composable
fun StageFrame(
    hero: Boolean,
    startKey: (@Composable () -> Unit)?,
    endKey: (@Composable () -> Unit)?,
    cards: @Composable () -> Unit,
) {
    // The shelf moves to the shown card's top edge in the time of a screen change: down to Today's card as the card
    // that leaves lowers (fast at the end), up to a new card as it rises (gentle at the end).
    var shelfMove: AnimationSpec<Dp> = tween(
        durationMillis = Motion.SCREEN_CHANGE_MS,
        easing = Motion.emphasizedDecelerate,
    )
    if (hero) {
        shelfMove = tween(durationMillis = Motion.SCREEN_CHANGE_MS, easing = Motion.emphasizedAccelerate)
    }
    if (!Motion.animationsOn()) {
        shelfMove = snap()
    }
    val shelfTop: State<Dp> = animateDpAsState(
        targetValue = stageCardTop(hero),
        animationSpec = shelfMove,
        label = "shelf",
    )

    Box(modifier = Modifier.fillMaxSize()) {
        // The scene, behind everything.
        StageScene(shelfTop = shelfTop.value)
        // The cards of the pages.
        cards()
        // The round keys over the sky, under the status bar.
        if (startKey != null) {
            SkyKeyPlace(alignment = Alignment.TopStart) {
                startKey()
            }
        }
        if (endKey != null) {
            SkyKeyPlace(alignment = Alignment.TopEnd) {
                endKey()
            }
        }
    }
}

// The place of one round key over the sky: at [alignment] (the top left or the top right corner), under the status
// bar, 12 dp from the side. Draws [key] there.
@Composable
private fun BoxScope.SkyKeyPlace(alignment: Alignment, key: @Composable () -> Unit) {
    val statusBar: Dp = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val margin: Dp = dimensionResource(R.dimen.stage_card_margin)
    Box(
        modifier = Modifier
            .align(alignment)
            .padding(top = statusBar + dimensionResource(R.dimen.stage_sky_key_top), start = margin, end = margin),
    ) {
        key()
    }
}

package com.localingo.animation

// ScreenChange.kt
//
// What this file does: it moves one page's card in and the other out when the shown page changes, the old app's
// screen change on the living stage:
//  - into a page (from Today): the new card rises from below the window over the old card in SCREEN_CHANGE_MS
//    (fast at first, then a long gentle stop), while the old card stays where it is under it until the new one is up;
//  - back to Today: the shown card lowers and slides off the bottom of the window in SCREEN_CHANGE_MS (slow at first,
//    then fast), showing Today's card under it;
//  - between the two pages of the check-in (Task 1's Tell and Task 3's page, which goes on with a moment the learner
//    could not say): no card moves; the old content fades out and the new one fades in, inside the same card.
// The scene behind the cards never slides (StageFrame moves only its shelf). With the phone's "Remove animations" on,
// the new page simply replaces the old one.
//
// How it fits: MainActivity calls ScreenChange with the shown page and a function that draws a page (its card).
// Compose's AnimatedContent keeps the old page on screen while it leaves and draws the new one at the same time; the
// "z index" says which of the two is drawn on top.

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.runtime.Composable
import com.localingo.Page

/**
 * Draws [page] with [content], and moves the old page's card out and the new one in each time [page] changes. The
 * first page appears without a movement.
 */
@Composable
fun ScreenChange(page: Page, content: @Composable (Page) -> Unit) {
    AnimatedContent(
        targetState = page,
        // For each change, the movement from the page that leaves (initialState) to the one that comes (targetState).
        transitionSpec = { screenMovement(this) },
        label = "screen change",
    ) { shown: Page ->
        content(shown)
    }
}

// The movement of one screen change in [scope] (which knows the leaving and the coming page): a fade between the two
// check-in pages, the card lowering when going back to Today, else the new card rising.
private fun screenMovement(scope: AnimatedContentTransitionScope<Page>): ContentTransform {
    if (!Motion.animationsOn()) {
        return noMovement()
    }
    if (isCheckInSwitch(scope.initialState, scope.targetState)) {
        return fadeMovement()
    }
    if (scope.targetState == Page.TODAY) {
        return cardLowers()
    }
    return cardRises()
}

// Whether a change from [from] to [to] goes between the two pages of the check-in (Task 1's and Task 3's).
private fun isCheckInSwitch(from: Page, to: Page): Boolean {
    val toMoment: Boolean = from == Page.TASK1 && to == Page.TASK3
    val backToTell: Boolean = from == Page.TASK3 && to == Page.TASK1
    return toMoment || backToTell
}

// Into a page: the new card rises from one whole window height below to its place, drawn on top (z index 1); the
// old card stays as it is until the new one is up, then goes at once.
private fun cardRises(): ContentTransform {
    val enter: EnterTransition = slideInVertically(
        animationSpec = tween(durationMillis = Motion.SCREEN_CHANGE_MS, easing = Motion.emphasizedDecelerate),
        // Where the new card starts, given the page's height: one whole height lower, out of the window.
        initialOffsetY = { height: Int -> height },
    )
    val exit: ExitTransition = fadeOut(animationSpec = snap(delayMillis = Motion.SCREEN_CHANGE_MS))
    return ContentTransform(
        targetContentEnter = enter,
        initialContentExit = exit,
        targetContentZIndex = 1f,
        sizeTransform = null,
    )
}

// Back to Today: Today's card is there at once, drawn under the leaving card (z index -1); the leaving card lowers by
// one whole window height, out of the window.
private fun cardLowers(): ContentTransform {
    val exit: ExitTransition = slideOutVertically(
        animationSpec = tween(durationMillis = Motion.SCREEN_CHANGE_MS, easing = Motion.emphasizedAccelerate),
        // Where the leaving card ends, given the page's height: one whole height lower.
        targetOffsetY = { height: Int -> height },
    )
    return ContentTransform(
        targetContentEnter = EnterTransition.None,
        initialContentExit = exit,
        targetContentZIndex = -1f,
        sizeTransform = null,
    )
}

// Between the two check-in pages: the old content fades out within PAGE_OUT_MS; the new one waits PAGE_IN_DELAY_MS,
// then fades in over PAGE_IN_MS (the step change's numbers).
private fun fadeMovement(): ContentTransform {
    val enter: EnterTransition = fadeIn(
        animationSpec = tween(
            durationMillis = Motion.PAGE_IN_MS,
            delayMillis = Motion.PAGE_IN_DELAY_MS,
            easing = Motion.standard,
        ),
    )
    val exit: ExitTransition = fadeOut(
        animationSpec = tween(durationMillis = Motion.PAGE_OUT_MS, easing = Motion.standard),
    )
    return ContentTransform(targetContentEnter = enter, initialContentExit = exit, sizeTransform = null)
}

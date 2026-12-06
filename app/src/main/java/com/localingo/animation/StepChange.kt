package com.localingo.animation

// StepChange.kt
//
// What this file does: it moves one step of a page out and the next step in, the way a page change moves whole pages:
// the old step fades out quickly and slides a little to the start side; the new step slides in from the end side (the
// right) and fades in. A step back slides the other way: the new step comes from the start side (the left). With the
// phone's "Remove animations" on, the new step simply replaces the old one. The numbers are in Motion.kt.
//
// How it fits: every page with steps draws its steps inside a StepChange: Task 1 (task1/Task1Page.kt), Task 2
// (task2/Task2Page.kt), Task 3 (task3/Task3Page.kt) and Settings (settings/SettingsPage.kt). The page says which step
// is shown and whether the last change was a step back. A part that stays over the steps but changes with them (the
// item at the end of a header) fades with the same timing (stepFade). ScreenChange.kt moves whole cards between pages
// (the new card rises, or the old card lowers). Compose's AnimatedContent keeps the old step on screen while it leaves and draws the
// new one at the same time.

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import kotlin.math.roundToInt

/**
 * Draws [step] with [content], placed by [modifier], and moves the old step out and the new one in each time [step]
 * changes. [back] says whether the last change was a step back (the new step then comes from the left). [T] is the
 * page's own kind of step, for example an enum: any value that is not equal to the shown one is a new step. The first
 * step appears without a movement. Gives back nothing.
 */
@Composable
fun <T> StepChange(step: T, back: Boolean, modifier: Modifier = Modifier, content: @Composable (T) -> Unit) {
    val slidePixels: Int = slideDistance()

    AnimatedContent(
        targetState = step,
        modifier = modifier,
        // For each change, the movement from the step that leaves to the one that comes.
        transitionSpec = { slideMovement(back = back, slidePixels = slidePixels) },
        label = "step change",
    ) { shown: T ->
        content(shown)
    }
}

/** Takes nothing; gives back how far a step or a page slides in pixels: PAGE_SLIDE_DP times the pixels per dp. */
@Composable
fun slideDistance(): Int {
    val pixelsPerDp: Float = LocalDensity.current.density
    return (Motion.PAGE_SLIDE_DP * pixelsPerDp).roundToInt()
}

/**
 * The movement of one step or page change, with a slide of [slidePixels]. Forward, the new one comes from the end side
 * (the right); when [back] is true, from the start side (the left). Gives back the movement, or no movement at all when
 * the phone's animations are removed.
 */
fun slideMovement(back: Boolean, slidePixels: Int): ContentTransform {
    if (!Motion.animationsOn()) {
        return noMovement()
    }

    // Forward (1): the new one comes from the end side (the right). Back (-1): from the start side.
    var direction: Int = 1
    if (back) {
        direction = -1
    }

    // The new one: it waits PAGE_IN_DELAY_MS, then fades in over PAGE_IN_MS; meanwhile it slides to its place over the
    // whole PAGE_CHANGE_MS. "+" joins two movements into one.
    val fadeInNew: EnterTransition = fadeIn(
        animationSpec = tween(
            durationMillis = Motion.PAGE_IN_MS,
            delayMillis = Motion.PAGE_IN_DELAY_MS,
            easing = Motion.standard,
        ),
    )
    val slideInNew: EnterTransition = slideInHorizontally(
        animationSpec = tween(durationMillis = Motion.PAGE_CHANGE_MS, easing = Motion.emphasizedDecelerate),
        // Where the new one starts, given its width (not needed): slidePixels to the side it comes from.
        initialOffsetX = { width: Int -> direction * slidePixels },
    )
    val enter: EnterTransition = fadeInNew + slideInNew

    // The old one: it fades out and slides to the other side, both within PAGE_OUT_MS.
    val fadeOutOld: ExitTransition = fadeOut(
        animationSpec = tween(durationMillis = Motion.PAGE_OUT_MS, easing = Motion.standard),
    )
    val slideOutOld: ExitTransition = slideOutHorizontally(
        animationSpec = tween(durationMillis = Motion.PAGE_OUT_MS, easing = Motion.standard),
        // Where the old one ends, given its width (not needed): slidePixels to the side away from the new one.
        targetOffsetX = { width: Int -> -direction * slidePixels },
    )
    val exit: ExitTransition = fadeOutOld + slideOutOld

    // Steps and pages fill the room they are given, so their size never changes (no size movement).
    return ContentTransform(targetContentEnter = enter, initialContentExit = exit, sizeTransform = null)
}

/**
 * Takes nothing; gives back the change of a part that stays in place while the steps change under it (the item at
 * the end of a header, ui/AppHeader.kt): the old one fades out as a leaving step does (within PAGE_OUT_MS), and the
 * new one fades in when a new step does (it waits PAGE_IN_DELAY_MS, then fades in over PAGE_IN_MS), with no slide.
 * Gives back no movement at all when the phone's animations are removed.
 */
fun stepFade(): ContentTransform {
    if (!Motion.animationsOn()) {
        return noMovement()
    }

    // The new one: it waits while the old one leaves, then fades in, at the same time as the new step.
    val enter: EnterTransition = fadeIn(
        animationSpec = tween(
            durationMillis = Motion.PAGE_IN_MS,
            delayMillis = Motion.PAGE_IN_DELAY_MS,
            easing = Motion.standard,
        ),
    )

    // The old one: it fades out at the same time as the old step.
    val exit: ExitTransition = fadeOut(
        animationSpec = tween(durationMillis = Motion.PAGE_OUT_MS, easing = Motion.standard),
    )

    // No size movement: the part takes the size of the larger one while both are drawn, then the new one's.
    return ContentTransform(targetContentEnter = enter, initialContentExit = exit, sizeTransform = null)
}

/**
 * Takes nothing; gives back a change with no movement at all: the new step or page simply replaces the old one. Used
 * when the phone's animations are removed.
 */
fun noMovement(): ContentTransform {
    return ContentTransform(
        targetContentEnter = EnterTransition.None,
        initialContentExit = ExitTransition.None,
        sizeTransform = null,
    )
}

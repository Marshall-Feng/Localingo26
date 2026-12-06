package com.localingo.ui

// StepBar.kt
//
// What this file does: it draws the bar of steps under a page's title (the three parts of a check-in, for example):
// rounded parts side by side with a small gap. A part that is done is a little terracotta key, lighter at the top, on
// a darker line. A part still to come is pressed into the page: the pale track color with a darker band along its top.
// When the number of done parts changes, the fill moves to its new end (Motion.STEP_FILL_MS); the first appearance
// does not move, and nothing moves when the phone's animations are removed. The bar itself is decoration: the page
// says the same in words, so a screen reader skips it. A bar may have a label under each part ("Tell", "Focus", ...),
// the current part's in terracotta (and its words are read). Each label keeps one line: a long one (the bold "Your
// phrases" on a step drawn larger) is drawn a little smaller instead, down to SMALLEST_LABEL of its size.
//
// How it fits: a task page draws StepBar(steps, done) under its header, with labels and the current part when the
// steps have names. It is the old app's step bar, drawn the same.

import com.localingo.ui.theme.rememberAppText
import com.localingo.ui.theme.AppTextStyles
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.text.TextStyle
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.ui.unit.TextUnit
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Column
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import com.localingo.R
import com.localingo.animation.Motion

// How small a label may get to keep its one line, and the steps it gets smaller by, both against its own size.
private const val SMALLEST_LABEL: Float = 0.8f
private const val LABEL_SIZE_STEP: Float = 0.02f

/** The colors and sizes of the bar, in the page's theme; the sizes in pixels. */
private class BarLook(
    val doneLedge: Color,
    val doneFaceTop: Color,
    val doneFaceBottom: Color,
    val trackBand: Color,
    val trackFace: Color,
    val gap: Float,
    val band: Float,
)

/**
 * A bar of [steps] parts with the first [done] filled, as wide as [modifier] allows. [labels] are the parts' names,
 * one for each part, shown under them (null: no labels); [current] is the index of the current part (0 the first),
 * whose label is in terracotta.
 */
@Composable
fun StepBar(
    steps: Int,
    done: Int,
    modifier: Modifier = Modifier,
    labels: List<String>? = null,
    current: Int = -1,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        StepBarParts(steps = steps, done = done)
        if (labels != null) {
            Spacer(modifier = Modifier.height(dimensionResource(R.dimen.gap_s)))
            StepBarLabels(labels = labels, current = current)
        }
    }
}

// The labels under the parts: each one starts where its part starts, on one line; the [current] one is in the
// accent's color for words. Gives back nothing.
@Composable
private fun StepBarLabels(labels: List<String>, current: Int) {
    val text: AppTextStyles = rememberAppText()
    val gap: Dp = dimensionResource(R.dimen.gap_s) * 0.75f
    Row(modifier = Modifier.fillMaxWidth()) {
        for (index in labels.indices) {
            if (index > 0) {
                Spacer(modifier = Modifier.width(gap))
            }
            var style: TextStyle = text.caption
            if (index == current) {
                style = text.captionBold.copy(color = colorResource(R.color.accent_strong))
            }
            // One line: a label too long for its part is drawn smaller, in small steps, until it fits.
            val largestSize: TextUnit = style.fontSize
            val smallestSize: TextUnit = largestSize * SMALLEST_LABEL
            val sizeStep: TextUnit = largestSize * LABEL_SIZE_STEP
            BasicText(
                text = labels[index],
                style = style,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                autoSize = TextAutoSize.StepBased(
                    minFontSize = smallestSize,
                    maxFontSize = largestSize,
                    stepSize = sizeStep,
                ),
            )
        }
    }
}

// The parts of the bar: [steps] of them with the first [done] filled. Gives back nothing.
@Composable
private fun StepBarParts(steps: Int, done: Int) {
    // How the fill moves to a new number of done parts: smoothly, or at once without animations.
    var movement: AnimationSpec<Float> = tween(
        durationMillis = Motion.STEP_FILL_MS,
        easing = Motion.emphasizedDecelerate,
    )
    if (!Motion.animationsOn()) {
        movement = snap()
    }
    // How full the bar is drawn now, in parts: 2.5 is two parts and half of the third, while the fill moves.
    val fill: State<Float> = animateFloatAsState(
        targetValue = done.toFloat(),
        animationSpec = movement,
        label = "step fill",
    )

    val look: BarLook = readBarLook()
    val drawnFill: Float = fill.value
    Canvas(
        modifier = Modifier
            // As wide as the page allows, as high as the bar's size.
            .fillMaxWidth()
            .height(dimensionResource(R.dimen.step_bar_height))
            // Nothing in it for a screen reader.
            .clearAndSetSemantics {},
    ) {
        paintBar(this, steps, drawnFill, look)
    }
}

// The bar's colors and sizes in the page's theme. The gap between two parts is three quarters of gap_s; the darker
// line or band is sunk_band deep.
@Composable
private fun readBarLook(): BarLook {
    val pixelsPerDp: Float = LocalDensity.current.density
    return BarLook(
        doneLedge = colorResource(R.color.key_main_ledge),
        doneFaceTop = colorResource(R.color.accent),
        doneFaceBottom = colorResource(R.color.key_main_top),
        trackBand = colorResource(R.color.track_sunk),
        trackFace = colorResource(R.color.track),
        gap = dimensionResource(R.dimen.gap_s).value * pixelsPerDp * 0.75f,
        band = dimensionResource(R.dimen.sunk_band).value * pixelsPerDp,
    )
}

// Paints [partCount] parts on [scope], the first [fill] of them done (a fraction fills a part from its start).
private fun paintBar(scope: DrawScope, partCount: Int, fill: Float, look: BarLook) {
    if (partCount <= 0) {
        return
    }
    val width: Float = scope.size.width
    val height: Float = scope.size.height
    // Each part has the same width: the free width minus the gaps, shared.
    val part: Float = (width - look.gap * (partCount - 1)) / partCount
    val corner: CornerRadius = CornerRadius(height / 2f, height / 2f)
    // The done face is lighter at the top and darker just above its line.
    val doneFace: Brush = Brush.verticalGradient(
        colors = listOf(look.doneFaceTop, look.doneFaceBottom),
        startY = 0f,
        endY = height - look.band,
    )
    for (index in 0 until partCount) {
        val left: Float = index * (part + look.gap)
        // Still to come: the darker band fills the part, and the face covers all of it but the band at the top.
        scope.drawRoundRect(
            color = look.trackBand,
            topLeft = Offset(left, 0f),
            size = Size(part, height),
            cornerRadius = corner,
        )
        scope.drawRoundRect(
            color = look.trackFace,
            topLeft = Offset(left, look.band),
            size = Size(part, height - look.band),
            cornerRadius = corner,
        )
        // How much of this part is done: all of it, none, or a share while the fill moves.
        var share: Float = fill - index
        if (share > 1f) {
            share = 1f
        }
        if (share <= 0f) {
            continue
        }
        // Done: the darker line fills the part, and the face covers all of it but the line at the bottom. Only the
        // done share is painted, from the part's start.
        scope.clipRect(left = left, top = 0f, right = left + part * share, bottom = height) {
            drawRoundRect(
                color = look.doneLedge,
                topLeft = Offset(left, 0f),
                size = Size(part, height),
                cornerRadius = corner,
            )
            drawRoundRect(
                brush = doneFace,
                topLeft = Offset(left, 0f),
                size = Size(part, height - look.band),
                cornerRadius = corner,
            )
        }
    }
}

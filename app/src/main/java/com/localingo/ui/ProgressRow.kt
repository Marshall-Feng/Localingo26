package com.localingo.ui

// ProgressRow.kt
//
// What this file does: it draws one row of a working page's card: what Gallito did, does or will do, with a mark at
// its start (the old app's progress rows):
//  - DONE: a filled terracotta disc with a white check, then the words;
//  - RUNNING: a terracotta arc that turns (once a second, never a flash), then the words in bold;
//  - WAITING: an empty gray ring, then the words in gray.
// The mark is decoration; the words say it (a screen reader reads them).
//
// How it fits: WorkingPage.kt shows ProgressRows in its card.

import androidx.compose.animation.core.InfiniteTransition
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import com.localingo.R
import com.localingo.animation.Motion
import com.localingo.ui.theme.AppTextStyles
import com.localingo.ui.theme.rememberAppText

// How long the running arc takes to turn once, in milliseconds.
private const val TURN_MS: Int = 1000

// How much of the circle the running arc covers, in degrees.
private const val ARC_DEGREES: Float = 270f

/** Where a part of Gallito's work is: done, running now, or waiting for its turn. */
enum class ProgressState {
    DONE,
    RUNNING,
    WAITING,
}

/** One row with the mark of [state] and [words], placed by [modifier]. Gives back nothing. */
@Composable
fun ProgressRow(state: ProgressState, words: String, modifier: Modifier = Modifier) {
    val text: AppTextStyles = rememberAppText()
    var style: TextStyle = text.body
    if (state == ProgressState.RUNNING) {
        style = text.bodyBold
    }
    if (state == ProgressState.WAITING) {
        style = text.body.copy(color = colorResource(R.color.off_text))
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = dimensionResource(R.dimen.size_touch)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        when (state) {
            ProgressState.DONE -> Icon(id = R.drawable.ic_check_circle_filled, color = colorResource(R.color.accent))
            ProgressState.RUNNING -> RunningArc()
            ProgressState.WAITING -> WaitingRing()
        }
        Spacer(modifier = Modifier.width(dimensionResource(R.dimen.gap_m)))
        BasicText(text = words, style = style, modifier = Modifier.weight(1f))
    }
}

// The turning terracotta arc of a running part, the size of an icon. It stands still when animations are removed.
@Composable
private fun RunningArc() {
    val color: Color = colorResource(R.color.accent)
    val lineWidth: Dp = dimensionResource(R.dimen.border_strong) * 2f
    // The arc's turn, from 0 to 360 degrees, again and again.
    val turning: InfiniteTransition = rememberInfiniteTransition(label = "running arc")
    val turn: State<Float> = turning.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = TURN_MS, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "turn",
    )
    var angle: Float = 0f
    if (Motion.animationsOn()) {
        angle = turn.value
    }
    Canvas(
        modifier = Modifier
            .size(dimensionResource(R.dimen.size_icon))
            .clearAndSetSemantics {},
    ) {
        val inset: Float = lineWidth.toPx()
        drawArc(
            color = color,
            startAngle = angle,
            sweepAngle = ARC_DEGREES,
            useCenter = false,
            topLeft = Offset(inset, inset),
            size = Size(size.width - 2f * inset, size.height - 2f * inset),
            style = Stroke(width = lineWidth.toPx(), cap = StrokeCap.Round),
        )
    }
}

// The empty gray ring of a waiting part, the size of an icon.
@Composable
private fun WaitingRing() {
    val color: Color = colorResource(R.color.off_fill)
    val lineWidth: Dp = dimensionResource(R.dimen.border_strong) * 2f
    Canvas(
        modifier = Modifier
            .size(dimensionResource(R.dimen.size_icon))
            .clearAndSetSemantics {},
    ) {
        val inset: Float = lineWidth.toPx()
        drawCircle(
            color = color,
            radius = size.width / 2f - inset,
            style = Stroke(width = lineWidth.toPx()),
        )
    }
}

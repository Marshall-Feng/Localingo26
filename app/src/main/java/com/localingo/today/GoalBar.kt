package com.localingo.today

// GoalBar.kt
//
// What this file does: it draws Today's real-use goal bar: how many of this week's goal uses are done, as a bar that
// fills from the start. The empty bar is pressed into the card (a darker band along its top); the filled part is goal
// yellow, lighter at its top, on a darker line. It never fills less than nothing or more than full, and nothing moves.
// It is decoration: the words next to it ("1 of 3 this week") say the same, so a screen reader skips it.
//
// How it fits: TodayPage draws it in the goal card. It is the old app's goal bar, drawn the same, painted on a Canvas
// the way StepBar (ui/) paints the step bar.

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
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

/** The colors of the bar in the page's theme, and the height of its darker band, in pixels. */
private class GoalLook(
    val emptyBand: Color,
    val emptyFace: Color,
    val fillLine: Color,
    val fillTop: Color,
    val fillBottom: Color,
    val band: Float,
)

/** The goal bar with [uses] of the week's [goal] uses filled, as wide as [modifier] allows. */
@Composable
fun GoalBar(uses: Int, goal: Int, modifier: Modifier = Modifier) {
    val look: GoalLook = readGoalLook()
    val share: Float = filledShare(uses, goal)
    Canvas(
        modifier = modifier
            // As wide as the card, as high as the goal bar's size.
            .fillMaxWidth()
            .height(dimensionResource(R.dimen.size_bar_goal))
            // Nothing in it for a screen reader.
            .clearAndSetSemantics {},
    ) {
        paintGoal(this, share, look)
    }
}

// The bar's colors in the page's theme, and its darker band (sunk_band) in pixels.
@Composable
private fun readGoalLook(): GoalLook {
    val pixelsPerDp: Float = LocalDensity.current.density
    return GoalLook(
        emptyBand = colorResource(R.color.sunk),
        emptyFace = colorResource(R.color.quote),
        fillLine = colorResource(R.color.goal_ledge),
        fillTop = colorResource(R.color.goal_top),
        fillBottom = colorResource(R.color.goal),
        band = dimensionResource(R.dimen.sunk_band).value * pixelsPerDp,
    )
}

// How much of the bar is filled, from 0 (nothing) to 1 (full): [uses] of [goal], never less than one part in all,
// never more than full.
private fun filledShare(uses: Int, goal: Int): Float {
    var parts: Int = goal
    if (parts < 1) {
        parts = 1
    }
    var done: Int = uses
    if (done > parts) {
        done = parts
    }
    if (done < 0) {
        done = 0
    }
    return done.toFloat() / parts
}

// Paints the bar on [scope] in the colors of [look], with the [share] of it from the start filled.
private fun paintGoal(scope: DrawScope, share: Float, look: GoalLook) {
    val width: Float = scope.size.width
    val height: Float = scope.size.height
    // Fully rounded ends: the corner is half the bar's height.
    val corner: CornerRadius = CornerRadius(height / 2f, height / 2f)

    // The empty bar: the darker band fills it, and the face covers all of it but the band at the top.
    scope.drawRoundRect(
        color = look.emptyBand,
        topLeft = Offset(0f, 0f),
        size = Size(width, height),
        cornerRadius = corner,
    )
    scope.drawRoundRect(
        color = look.emptyFace,
        topLeft = Offset(0f, look.band),
        size = Size(width, height - look.band),
        cornerRadius = corner,
    )
    if (share <= 0f) {
        return
    }

    // The filled part: the darker line fills the bar, and the yellow face, lighter at its top, covers all of it but
    // the line at the bottom. Only the filled share is painted, from the start.
    val fillFace: Brush = Brush.verticalGradient(
        colors = listOf(look.fillTop, look.fillBottom),
        startY = 0f,
        endY = height - look.band,
    )
    scope.clipRect(left = 0f, top = 0f, right = width * share, bottom = height) {
        drawRoundRect(
            color = look.fillLine,
            topLeft = Offset(0f, 0f),
            size = Size(width, height),
            cornerRadius = corner,
        )
        drawRoundRect(
            brush = fillFace,
            topLeft = Offset(0f, 0f),
            size = Size(width, height - look.band),
            cornerRadius = corner,
        )
    }
}

package com.localingo.ui

// CardZoom.kt
//
// What this file does: it draws a step of a card at the size the step asks for, but never larger than its card has
// room for, the old app's way (its CardZoom, which measured). The step asks for one of the old app's sizes (for
// example 145 percent for a short question, 120 percent for a short list, 100 percent for the others). When the step
// does not fit at that size (a long list, longer words in Spanish or Chinese), the next smaller one of the old sizes
// (130, 120, 110, 100 percent) is tried, and when even 100 percent does not fit, the step is drawn at 90 percent. So a
// key or a line is never pushed off the card. The step is laid out as if the card were narrower (its width divided by
// the zoom), then drawn scaled from its top left corner, so it is exactly as wide as the card again; taps follow the
// drawing (a key drawn larger is also larger to touch).
//
// How it fits: a step that wants it puts Modifier.cardZoom on its own column: Settings' short steps (LookStep,
// WhereYouAreStep, PlaceProfileStep) and every step of Task 2's visit (task2/ChooseStep.kt and the others).
// StepWithHeader.kt chooses its sizes with zoomThatFitsRoom, the same way.

import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import kotlin.math.roundToInt

// The sizes a step may be drawn at, from the largest down: the old app's sizes, and its 90 percent for a step that
// does not fit even at its normal size.
private val ZOOMS: List<Float> = listOf(1.45f, 1.3f, 1.2f, 1.1f, 1.0f)
private const val SMALLEST_ZOOM: Float = 0.9f

/**
 * Takes the [largest] size the step asks for (one of the old app's: 1.45, 1.3, 1.2, 1.1 or 1); gives back the modifier
 * that draws the step's content at the largest of the old app's sizes, up to [largest], at which it fits the room it
 * is given (at 90 percent when none fits).
 */
fun Modifier.cardZoom(largest: Float): Modifier {
    return this.layout({ measurable: Measurable, constraints: Constraints ->
        zoomedToFitLayout(this, measurable, constraints, largest)
    })
}

// Chooses the zoom, up to [largest], at which the content ([measurable]) fits the room of [constraints], then measures
// it in the room that zoom leaves and places it drawn at that zoom.
private fun zoomedToFitLayout(
    scope: MeasureScope,
    measurable: Measurable,
    constraints: Constraints,
    largest: Float,
): MeasureResult {
    val zoom: Float = zoomThatFits(measurable, constraints, largest)

    // At its normal size the content is measured and placed as it is.
    if (zoom == 1f) {
        val normal: Placeable = measurable.measure(constraints)
        return scope.layout(normal.width, normal.height) {
            normal.place(0, 0)
        }
    }

    // The room the content is laid out in: the card's width and height divided by the zoom.
    val innerWidth: Int = (constraints.maxWidth / zoom).toInt()
    var innerHeight: Int = Constraints.Infinity
    if (constraints.hasBoundedHeight) {
        innerHeight = (constraints.maxHeight / zoom).toInt()
    }
    var innerMinHeight: Int = (constraints.minHeight / zoom).toInt()
    if (innerMinHeight > innerHeight) {
        innerMinHeight = innerHeight
    }
    val inner: Constraints = Constraints(
        minWidth = innerWidth,
        maxWidth = innerWidth,
        minHeight = innerMinHeight,
        maxHeight = innerHeight,
    )
    val placeable: Placeable = measurable.measure(inner)

    // Drawn at the zoom, the content takes the whole width again, and its own height times the zoom (kept inside the
    // room it was given).
    var zoomedHeight: Int = (placeable.height * zoom).roundToInt()
    if (zoomedHeight < constraints.minHeight) {
        zoomedHeight = constraints.minHeight
    }
    if (constraints.hasBoundedHeight && zoomedHeight > constraints.maxHeight) {
        zoomedHeight = constraints.maxHeight
    }
    return scope.layout(constraints.maxWidth, zoomedHeight) {
        placeable.placeWithLayer(0, 0) {
            scaleX = zoom
            scaleY = zoom
            transformOrigin = TransformOrigin(0f, 0f)
        }
    }
}

// Takes the content ([measurable]), its room ([constraints]) and the largest size asked for ([largest]); gives back the
// largest of ZOOMS, up to [largest], at which the content fits the room's height, or SMALLEST_ZOOM when none does
// (zoomThatFitsRoom).
private fun zoomThatFits(measurable: Measurable, constraints: Constraints, largest: Float): Float {
    // Without a height limit (or a width to divide), any size fits: the content is drawn at its normal size.
    if (!constraints.hasBoundedHeight || !constraints.hasBoundedWidth) {
        return 1f
    }
    return zoomThatFitsRoom(
        width = constraints.maxWidth,
        height = constraints.maxHeight,
        largest = largest,
        neededHeight = { layoutWidth: Int -> measurable.minIntrinsicHeight(layoutWidth) },
    )
}

/**
 * Takes a room's [width] and [height] (pixels), the largest size asked for ([largest]) and [neededHeight], which takes
 * a width and gives back the height the content needs when laid out at that width (its keys, words and cards, without
 * the free room between them). Gives back the largest of the old app's sizes (ZOOMS), up to [largest], at which the
 * content fits the room: laid out at the width that size leaves (the room's width divided by it), its height times
 * the size is at most the room's height. When none fits, gives back SMALLEST_ZOOM (90 percent).
 */
fun zoomThatFitsRoom(width: Int, height: Int, largest: Float, neededHeight: (Int) -> Int): Float {
    for (zoom in ZOOMS) {
        // A size larger than the step asks for is not tried.
        if (zoom > largest) {
            continue
        }
        val narrowerWidth: Int = (width / zoom).toInt()
        if (neededHeight(narrowerWidth) * zoom <= height) {
            return zoom
        }
    }
    return SMALLEST_ZOOM
}

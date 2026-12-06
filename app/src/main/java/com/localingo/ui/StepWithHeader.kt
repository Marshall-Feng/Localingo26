package com.localingo.ui

// StepWithHeader.kt
//
// What this file does: it draws one step of a task's card as the old app drew a page: the header at the top (the
// back key, the caption and the title, and the step bar under them), then the step's own part in the room left under
// it. A short step (a working page, Check Notes, a practice) is drawn larger as a whole, its header too, at up to the
// size the page asks for, as the old app's CardZoom zoomed a whole short page; a full step is drawn at its normal
// size. The header keeps the size it was first drawn at while its step shows: when the step's own part grows taller
// inside the step (the practice's answer comes, with "Well done." and the learner's line), only that part is drawn
// smaller to fit the room under the header, and the header stays as it was (as in the old app). Since
// the header belongs to its step, it changes with the step: the old step leaves with its header and the new one
// comes with its own (animation/StepChange.kt), as the old app's page change did.
//
// How it fits: Task 1's page (task1/Task1Page.kt) and Task 3's page (task3/Task3Page.kt) draw each step inside a
// StepWithHeader, inside their StepChange. The sizes are the old app's, chosen as ui/CardZoom.kt chooses them
// (zoomThatFitsRoom). (Settings' steps and Task 2's steps draw their header inside their own zoomed column.)

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.unit.Constraints
import kotlin.math.roundToInt

/**
 * One step of a card: [header] at the top (with the room under it), then [content] in the room that is left, filling
 * the room it is given. With a [largest] size (for example 1.2: 120 percent), the header and the content are drawn at
 * the largest of the old app's sizes, up to that one, at which they fit together; the header keeps that size while the
 * step shows, and the content is drawn smaller when it no longer fits under it. Null: both at their normal size.
 * Gives back nothing.
 */
@Composable
fun StepWithHeader(
    largest: Float?,
    header: @Composable ColumnScope.() -> Unit,
    content: @Composable () -> Unit,
) {
    // A full step: the header at the top, the step's own part in all the room that is left, both at their normal size.
    if (largest == null) {
        Column(modifier = Modifier.fillMaxSize()) {
            header()
            Box(
                modifier = Modifier
                    // All the room that is left.
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                content()
            }
        }
        return
    }

    // A short step, drawn larger: the size its header was first drawn at, kept while the step shows. It is a plain
    // holder, not a Compose state: it is written while the step is measured, and changing it draws nothing again.
    val headerSize: KeptSize = remember({ KeptSize() })

    Layout(
        content = {
            // The header, as wide as the card.
            Column(modifier = Modifier.fillMaxWidth()) {
                header()
            }
            // The step's own part, in all the room it is given.
            Box(modifier = Modifier.fillMaxSize()) {
                content()
            }
        },
        modifier = Modifier.fillMaxSize(),
        measurePolicy = { parts: List<Measurable>, constraints: Constraints ->
            zoomedStepLayout(this, parts[0], parts[1], constraints, largest, headerSize)
        },
    )
}

// The size a step's header was first drawn at; 0 until the step is first measured.
private class KeptSize {
    var zoom: Float = 0f
}

// Measures and places a short step: the [header] at the size it was first drawn at (kept in [kept]; the first time,
// the largest size up to [largest] at which the header and the [content] fit [constraints] together), then the
// content under it at the largest size, up to the header's, at which it fits the room that is left. Each is laid out
// at the width its size leaves (the card's width divided by it), then drawn scaled from its top left corner, so it is
// exactly as wide as the card again.
private fun zoomedStepLayout(
    scope: MeasureScope,
    header: Measurable,
    content: Measurable,
    constraints: Constraints,
    largest: Float,
    kept: KeptSize,
): MeasureResult {
    val width: Int = constraints.maxWidth

    // Without a height limit (never in a card) both are drawn at their normal size, one under the other.
    if (!constraints.hasBoundedHeight || !constraints.hasBoundedWidth) {
        val normalHeader: Placeable = header.measure(Constraints.fixedWidth(width))
        val normalContent: Placeable = content.measure(Constraints(minWidth = width, maxWidth = width))
        return scope.layout(width, normalHeader.height + normalContent.height) {
            normalHeader.place(0, 0)
            normalContent.place(0, normalHeader.height)
        }
    }
    val height: Int = constraints.maxHeight

    // The first time: the largest size at which the header and the content fit together, kept for the header.
    if (kept.zoom == 0f) {
        kept.zoom = zoomThatFitsRoom(
            width = width,
            height = height,
            largest = largest,
            neededHeight = { layoutWidth: Int ->
                header.minIntrinsicHeight(layoutWidth) + content.minIntrinsicHeight(layoutWidth)
            },
        )
    }
    val headerZoom: Float = kept.zoom

    // The header at its kept size: laid out at the width that size leaves, at its own height.
    val headerPlaceable: Placeable = header.measure(Constraints.fixedWidth((width / headerZoom).toInt()))
    val headerHeight: Int = (headerPlaceable.height * headerZoom).roundToInt()

    // The content in the room under the header, at the largest size up to the header's at which it fits there.
    var room: Int = height - headerHeight
    if (room < 0) {
        room = 0
    }
    val contentZoom: Float = zoomThatFitsRoom(
        width = width,
        height = room,
        largest = headerZoom,
        neededHeight = { layoutWidth: Int -> content.minIntrinsicHeight(layoutWidth) },
    )
    val contentPlaceable: Placeable = content.measure(
        Constraints.fixed(
            width = (width / contentZoom).toInt(),
            height = (room / contentZoom).toInt(),
        ),
    )

    // Both drawn at their sizes from their top left corners: the header at the top, the content right under it.
    return scope.layout(width, height) {
        headerPlaceable.placeWithLayer(0, 0) {
            scaleX = headerZoom
            scaleY = headerZoom
            transformOrigin = TransformOrigin(0f, 0f)
        }
        contentPlaceable.placeWithLayer(0, headerHeight) {
            scaleX = contentZoom
            scaleY = contentZoom
            transformOrigin = TransformOrigin(0f, 0f)
        }
    }
}

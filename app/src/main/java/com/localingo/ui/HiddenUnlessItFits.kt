package com.localingo.ui

// HiddenUnlessItFits.kt
//
// What this file does: it gives a part of a card that is only wanted when there is room for it (for example the
// record key under Tell's box to type in, as in the old app). The part is measured at its whole height;
// when that height fits the room the card has left for it, it is drawn as usual; when it does not fit, it takes no
// room and draws nothing (and takes no tap), so it is never squeezed or cut and never pushes another part off the
// card.
//
// How it fits: a step puts Modifier.hiddenUnlessItFits() on the part in its column. A column gives each of its parts
// the room the parts above it left, so a part lower in the column has the room under the parts above it. It is a
// small layout of Compose's own (Modifier.layout), like CardZoom.kt.

import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints

/**
 * Takes nothing; gives back the modifier that draws the part only when its whole height fits the room it is given,
 * and otherwise makes it take no room and draw nothing.
 */
fun Modifier.hiddenUnlessItFits(): Modifier {
    return this.layout({ measurable: Measurable, constraints: Constraints ->
        hiddenUnlessItFitsLayout(this, measurable, constraints)
    })
}

// Measures the part ([measurable]) at the height it wants, and places it when that height fits the room of
// [constraints]; otherwise it gives back an empty place of no height.
private fun hiddenUnlessItFitsLayout(
    scope: MeasureScope,
    measurable: Measurable,
    constraints: Constraints,
): MeasureResult {
    // The part at the height it wants: as wide as it is allowed, as tall as it likes.
    val wanted: Constraints = Constraints(
        minWidth = constraints.minWidth,
        maxWidth = constraints.maxWidth,
        minHeight = 0,
        maxHeight = Constraints.Infinity,
    )
    val placeable: Placeable = measurable.measure(wanted)

    // It fits: drawn as usual, at its height.
    if (placeable.height <= constraints.maxHeight) {
        return scope.layout(placeable.width, placeable.height) {
            placeable.place(0, 0)
        }
    }

    // It does not fit: no room taken, nothing placed (a part that is not placed is not drawn and takes no tap).
    return scope.layout(placeable.width, 0) {}
}

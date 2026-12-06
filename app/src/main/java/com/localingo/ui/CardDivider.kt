package com.localingo.ui

// CardDivider.kt
//
// What this file does: it draws a thin line across a card, between two of its parts (the old app's divider), in the
// theme's line color.
//
// How it fits: Settings' place profile and "Where you are" put one between the parts of their card; any card may use
// it the same way.

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.dimensionResource
import com.localingo.R

/** A thin line across a card, between two of its parts. Gives back nothing. */
@Composable
fun CardDivider() {
    Spacer(
        modifier = Modifier
            // As wide as the card.
            .fillMaxWidth()
            // As thin as a border.
            .height(dimensionResource(R.dimen.border))
            // In the theme's line color.
            .background(colorResource(R.color.line)),
    )
}

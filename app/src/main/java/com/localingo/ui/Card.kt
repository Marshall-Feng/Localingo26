package com.localingo.ui

// Card.kt
//
// What this file does: it draws a card: a tile on a thin ledge (the theme's cardBackground: Clay's white tile on sand,
// Comic's black-lined tile, Notebook's sketched one), with room inside so nothing touches its edges and no words sit
// on its ledge. Its content is laid out top to bottom.
//
// How it fits: a page puts the things that belong together in one Card (Today: the week and the goal).

import android.graphics.drawable.Drawable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.dimensionResource
import com.localingo.R
import com.localingo.ui.theme.drawableBehind
import com.localingo.ui.theme.rememberThemeDrawable

/** A card placed by [modifier], with [content] inside, top to bottom. */
@Composable
fun Card(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val tile: Drawable = rememberThemeDrawable(R.attr.cardBackground)
    Column(
        modifier = modifier
            .drawableBehind(tile)
            // 16 dp inside, more at the bottom, over the ledge.
            .padding(
                start = dimensionResource(R.dimen.card_padding),
                end = dimensionResource(R.dimen.card_padding),
                top = dimensionResource(R.dimen.card_padding),
                bottom = dimensionResource(R.dimen.card_padding_bottom),
            ),
        content = content,
    )
}

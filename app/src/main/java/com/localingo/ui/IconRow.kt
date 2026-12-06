package com.localingo.ui

// IconRow.kt
//
// What this file does: it draws one row of a card with an icon in a disc (the rows of the old app's Focus): a 40 dp
// pale terracotta disc with a terracotta icon at the start, then a small caption ("You want to say") over the row's
// words. A row may have no caption: its words then sit beside the middle of the disc.
//
// How it fits: Task 1's Focus shows what Gallito understood in IconRows; Settings' "Where you are" shows the place.

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.text.TextStyle
import com.localingo.R
import com.localingo.ui.theme.AppTextStyles
import com.localingo.ui.theme.rememberAppText

/**
 * A row with the [icon] (a drawable resource) in a disc, then [caption] (null: none) over [words], placed by
 * [modifier]. [wordsStyle] is the words' text style (null: the body text, bold). Gives back nothing.
 */
@Composable
fun IconRow(
    icon: Int,
    words: String,
    modifier: Modifier = Modifier,
    caption: String? = null,
    wordsStyle: TextStyle? = null,
) {
    val text: AppTextStyles = rememberAppText()
    var style: TextStyle = text.bodyBold
    if (wordsStyle != null) {
        style = wordsStyle
    }
    Row(modifier = modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        // The disc with its icon.
        Box(
            modifier = Modifier
                .size(dimensionResource(R.dimen.size_disc))
                .background(color = colorResource(R.color.accent_soft), shape = CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(id = icon, color = colorResource(R.color.accent_strong))
        }
        Spacer(modifier = Modifier.width(dimensionResource(R.dimen.gap_l)))
        // The caption over the words; they take the rest of the row and wrap.
        Column(modifier = Modifier.weight(1f)) {
            if (caption != null) {
                BasicText(text = caption, style = text.caption)
            }
            BasicText(text = words, style = style)
        }
    }
}

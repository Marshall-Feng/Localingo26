package com.localingo.ui

// OptionRow.kt
//
// What this file does: it draws one choice as a row as wide as the card, in the old app's look (its place choice):
// the chip's raised tile on its ledge, 48 dp high at least, the choice's words in bold at the start and a chevron at
// the end. A row does not move when tapped: its tile shows it pressed in while a finger is on it, as a chip's does.
//
// How it fits: Task 2's Choose step shows the story's choices ("Chat with friends", "Ask about machines") as
// OptionRows, a small gap apart.

import android.graphics.drawable.Drawable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.semantics.Role
import com.localingo.R
import com.localingo.ui.theme.AppTextStyles
import com.localingo.ui.theme.drawableBehind
import com.localingo.ui.theme.rememberAppText
import com.localingo.ui.theme.rememberThemeDrawable

/** A choice row with [words], as wide as the card, placed by [modifier]. A tap runs [onTap]. Gives back nothing. */
@Composable
fun OptionRow(words: String, onTap: () -> Unit, modifier: Modifier = Modifier) {
    val text: AppTextStyles = rememberAppText()
    val touches: MutableInteractionSource = remember { MutableInteractionSource() }
    val pressed: Boolean = touches.collectIsPressedAsState().value
    val tile: Drawable = rememberThemeDrawable(R.attr.chipBackground)
    Row(
        modifier = modifier
            // As wide as the card.
            .fillMaxWidth()
            // 48 dp high at least: the smallest size a finger finds easily.
            .heightIn(min = dimensionResource(R.dimen.size_touch))
            // The chip's tile behind it, pressed in while a finger is on it.
            .drawableBehind(drawable = tile, pressed = pressed)
            // A tap chooses.
            .clickable(interactionSource = touches, indication = null, role = Role.Button, onClick = onTap)
            // The room inside, as a chip's: it keeps the words off the ledge.
            .padding(
                start = dimensionResource(R.dimen.gap_l),
                end = dimensionResource(R.dimen.gap_l),
                top = dimensionResource(R.dimen.chip_padding_top),
                bottom = dimensionResource(R.dimen.chip_padding_bottom),
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText(text = words, style = text.bodyBold, modifier = Modifier.weight(1f))
        Spacer(modifier = Modifier.width(dimensionResource(R.dimen.gap_s)))
        Icon(id = R.drawable.ic_chevron_right, color = colorResource(R.color.text_soft))
    }
}

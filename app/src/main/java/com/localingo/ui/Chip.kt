package com.localingo.ui

// Chip.kt
//
// What this file does: it draws the app's chips, small keys of words on a 3 dp ledge, 48 dp to touch. The kinds:
//  - Chip: a shortcut, such as Today's "At the gym" (with its pin icon before the words), or a small key such as
//    "Type instead" (with its keyboard icon). Its words are bold (the old app's icon chips).
//  - ChoiceChip: one answer of a choice. The chosen chip stays pressed in, pale terracotta with a terracotta edge and a
//    check mark before its words, and a screen reader hears that it is selected, so the choice never shows by color
//    alone.
//  - AddChip: the dashed chip that adds something ("Add a place"), in terracotta words.
//  - MoreKey: the chip "More" with its three dots after the words, in bold terracotta words; it opens a sheet.
// A chip does not move when tapped: its drawable shows it pressed in while a finger is on it.
//
// How it fits: Today shows the place chip or "Add a place" (the place profile shows "Add a place" too). The
// check-in's Tell shows "Coming up" and "Couldn't say it" as choice chips (checkin/) and the MoreKey; the microphone
// dock (MicDock.kt) has "Type instead"; Task 1's "Not quite" shows its two quick answers.

import android.graphics.drawable.Drawable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import com.localingo.R
import com.localingo.ui.theme.AppTextStyles
import com.localingo.ui.theme.drawableBehind
import com.localingo.ui.theme.rememberAppText
import com.localingo.ui.theme.rememberDrawable
import com.localingo.ui.theme.rememberThemeDrawable

/**
 * A shortcut chip with [words], placed by [modifier]. [icon] is an icon before the words (a drawable resource, in the
 * accent's color; null: none). A tap runs [onTap].
 */
@Composable
fun Chip(words: String, onTap: () -> Unit, modifier: Modifier = Modifier, icon: Int? = null) {
    val touches: MutableInteractionSource = remember { MutableInteractionSource() }
    val pressed: Boolean = touches.collectIsPressedAsState().value
    val background: Drawable = rememberThemeDrawable(R.attr.chipBackground)
    val tap: Modifier = Modifier.clickable(
        interactionSource = touches,
        indication = null,
        role = Role.Button,
        onClick = onTap,
    )
    ChipBox(
        words = words,
        wordsColor = colorResource(R.color.text),
        background = background,
        pressed = pressed,
        chosen = false,
        tap = tap,
        modifier = modifier,
        bold = true,
        iconBefore = icon,
        iconAfter = null,
        iconColor = colorResource(R.color.accent_strong),
    )
}

/**
 * One answer of a choice, with [words], placed by [modifier]. [chosen] says whether it is the chosen answer (it then
 * shows a check mark); a tap runs [onTap].
 */
@Composable
fun ChoiceChip(words: String, chosen: Boolean, onTap: () -> Unit, modifier: Modifier = Modifier) {
    val touches: MutableInteractionSource = remember { MutableInteractionSource() }
    val pressed: Boolean = touches.collectIsPressedAsState().value
    val background: Drawable = rememberThemeDrawable(R.attr.chipBackground)
    // selectable tells a screen reader that this is one answer of a choice, and whether it is the chosen one.
    val tap: Modifier = Modifier.selectable(
        selected = chosen,
        interactionSource = touches,
        indication = null,
        role = Role.RadioButton,
        onClick = onTap,
    )
    // The chosen chip shows a check mark before its words.
    var check: Int? = null
    if (chosen) {
        check = R.drawable.ic_check
    }
    ChipBox(
        words = words,
        wordsColor = colorResource(R.color.text),
        background = background,
        pressed = pressed,
        chosen = chosen,
        tap = tap,
        modifier = modifier,
        bold = false,
        iconBefore = check,
        iconAfter = null,
        iconColor = colorResource(R.color.accent_strong),
    )
}

/** The chip that adds something, with [words] (for example "Add a place"), placed by [modifier]. A tap runs [onTap]. */
@Composable
fun AddChip(words: String, onTap: () -> Unit, modifier: Modifier = Modifier) {
    val touches: MutableInteractionSource = remember { MutableInteractionSource() }
    val pressed: Boolean = touches.collectIsPressedAsState().value
    val background: Drawable = rememberDrawable(R.drawable.bg_chip_add)
    val tap: Modifier = Modifier.clickable(
        interactionSource = touches,
        indication = null,
        role = Role.Button,
        onClick = onTap,
    )
    ChipBox(
        words = words,
        wordsColor = colorResource(R.color.accent_strong),
        background = background,
        pressed = pressed,
        chosen = false,
        tap = tap,
        modifier = modifier,
        bold = false,
        iconBefore = null,
        iconAfter = null,
        iconColor = colorResource(R.color.accent_strong),
    )
}

/** The chip "More" with three dots after its words, placed by [modifier]. A tap runs [onTap] (it opens a sheet). */
@Composable
fun MoreKey(onTap: () -> Unit, modifier: Modifier = Modifier) {
    val touches: MutableInteractionSource = remember { MutableInteractionSource() }
    val pressed: Boolean = touches.collectIsPressedAsState().value
    val background: Drawable = rememberThemeDrawable(R.attr.chipBackground)
    val tap: Modifier = Modifier.clickable(
        interactionSource = touches,
        indication = null,
        role = Role.Button,
        onClick = onTap,
    )
    ChipBox(
        words = stringResource(R.string.ui_more),
        wordsColor = colorResource(R.color.accent_strong),
        background = background,
        pressed = pressed,
        chosen = false,
        tap = tap,
        modifier = modifier,
        bold = true,
        iconBefore = null,
        iconAfter = R.drawable.ic_more_vert,
        iconColor = colorResource(R.color.accent_strong),
    )
}

// The shape every chip shares: [words] in [wordsColor] on [background] (shown [pressed] and [chosen]), in the body text
// or, when [bold], its bold kind; 48 dp high at least, with the room inside that keeps the words off the ledge, and an
// icon before ([iconBefore]) or after ([iconAfter]) the words in [iconColor] (null: none). [tap] is the chip's tap
// handling, [modifier] places it.
@Composable
private fun ChipBox(
    words: String,
    wordsColor: Color,
    background: Drawable,
    pressed: Boolean,
    chosen: Boolean,
    tap: Modifier,
    modifier: Modifier,
    bold: Boolean,
    iconBefore: Int?,
    iconAfter: Int?,
    iconColor: Color,
) {
    val text: AppTextStyles = rememberAppText()
    // The words: the body text, or its bold kind (shortcuts and "More", as in the old app).
    var style: TextStyle = text.body.copy(color = wordsColor)
    if (bold) {
        style = text.bodyBold.copy(color = wordsColor)
    }
    // A chip with an icon before its words has a little less room before the icon, and one with an icon after them a
    // little less room after it (the old app's icon chips and "More").
    var roomBefore: Dp = dimensionResource(R.dimen.gap_l)
    if (iconBefore != null) {
        roomBefore = dimensionResource(R.dimen.gap_m)
    }
    var roomAfter: Dp = dimensionResource(R.dimen.gap_l)
    if (iconAfter != null) {
        roomAfter = dimensionResource(R.dimen.gap_m)
    }
    Row(
        modifier = modifier
            .heightIn(min = dimensionResource(R.dimen.size_touch))
            .drawableBehind(drawable = background, pressed = pressed, selected = chosen)
            // "then" adds the chip's own tap handling here, between the background and the room inside.
            .then(tap)
            .padding(
                start = roomBefore,
                end = roomAfter,
                top = dimensionResource(R.dimen.chip_padding_top),
                bottom = dimensionResource(R.dimen.chip_padding_bottom),
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (iconBefore != null) {
            Icon(id = iconBefore, color = iconColor)
            Spacer(modifier = Modifier.width(dimensionResource(R.dimen.gap_s)))
        }
        BasicText(text = words, style = style)
        if (iconAfter != null) {
            Spacer(modifier = Modifier.width(dimensionResource(R.dimen.gap_s)))
            Icon(id = iconAfter, color = iconColor)
        }
    }
}

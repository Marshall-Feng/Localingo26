package com.localingo.ui

// TypingBox.kt
//
// What this file does: it draws a field to type in (the old app's Field): a white well pressed into the card, with a
// sand edge and a pale band along its top; while the learner types in it, its edge is terracotta. Gray words (the
// hint) show in it until the learner types. The words typed are kept by the caller, which gets each change. When the
// field opens again with words kept from before (Type instead, opened again), its cursor is after them, so new words go
// on at their end. It also draws a SendRow: a field with the round terracotta Send key at its end. A SendRow's field is
// as low as the old app's Field (a key's height for one line) and grows with the words; a TypingBox alone is about
// three lines tall.
//
// How it fits: the check-in's Tell (checkin/) uses a SendRow when the learner types instead of speaking, and Task 1's
// "Not quite" (task1/NotQuiteStep.kt) a TypingBox for what should change. It is Compose foundation's BasicTextField
// with the app's drawable (bg_field), colors and text.

import android.graphics.drawable.Drawable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusState
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.Dp
import com.localingo.R
import com.localingo.animation.keyPressOffset
import com.localingo.ui.theme.AppTextStyles
import com.localingo.ui.theme.drawableBehind
import com.localingo.ui.theme.rememberAppText
import com.localingo.ui.theme.rememberDrawable
import com.localingo.ui.theme.rememberThemeDrawable

/**
 * A field to type in, placed by [modifier], showing [value]. [hint] shows while it is empty and names the field for a
 * screen reader. Each change of the words goes to [onValueChange]. [leastHeightId] is the dimension of its least
 * height (it grows with the words). Gives back nothing.
 */
@Composable
fun TypingBox(
    value: String,
    onValueChange: (String) -> Unit,
    hint: String,
    modifier: Modifier = Modifier,
    leastHeightId: Int = R.dimen.size_typing_box,
) {
    val text: AppTextStyles = rememberAppText()
    val field: Drawable = rememberDrawable(R.drawable.bg_field)
    // Whether the learner types in the field now: its edge is terracotta then.
    val focused: MutableState<Boolean> = remember { mutableStateOf(false) }
    // The words in the field and where the cursor is. The field starts with its cursor after the words it is given,
    // never before them.
    val typed: MutableState<TextFieldValue> = remember {
        mutableStateOf(TextFieldValue(text = value, selection = TextRange(value.length)))
    }
    // The words shown: the field's own, or, when the caller's words are other ones (words put in from outside, such
    // as a chip's line), the caller's, with the cursor after them.
    var shown: TextFieldValue = typed.value
    if (shown.text != value) {
        shown = TextFieldValue(text = value, selection = TextRange(value.length))
    }

    BasicTextField(
        value = shown,
        // Each change of the field (typed words, or the cursor moved) is kept; a change of the words goes to the
        // caller.
        onValueChange = { changed: TextFieldValue ->
            typed.value = changed
            if (changed.text != value) {
                onValueChange(changed.text)
            }
        },
        textStyle = text.body,
        // The blinking line where the words go, in the accent color.
        cursorBrush = SolidColor(colorResource(R.color.accent)),
        modifier = modifier
            .heightIn(min = dimensionResource(leastHeightId))
            // Hears when the field gets or loses the keyboard.
            .onFocusChanged({ state: FocusState -> focused.value = state.isFocused })
            // The well, with its terracotta edge while the learner types.
            .drawableBehind(drawable = field, focused = focused.value)
            // A screen reader names the field by its hint.
            .semantics {
                contentDescription = hint
            },
        // What is drawn around the typed words: the room inside the field, and the hint while it is empty.
        decorationBox = { typedWords: @Composable () -> Unit ->
            Box(modifier = Modifier.padding(dimensionResource(R.dimen.gap_l))) {
                if (value.isEmpty()) {
                    BasicText(text = hint, style = text.bodySoft)
                }
                typedWords()
            }
        },
    )
}

/**
 * A field to type in with the round Send key at its end, placed by [modifier]. [value], [onValueChange] and [hint] are
 * the field's (see TypingBox); the Send key, described as [sendWords], runs [onSend]. Gives back nothing.
 */
@Composable
fun SendRow(
    value: String,
    onValueChange: (String) -> Unit,
    hint: String,
    sendWords: String,
    onSend: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(modifier = modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        // The field, as low as the old app's (a key's height), so the record key has room under the row.
        TypingBox(
            value = value,
            onValueChange = onValueChange,
            hint = hint,
            modifier = Modifier.weight(1f),
            leastHeightId = R.dimen.size_button,
        )
        Spacer(modifier = Modifier.width(dimensionResource(R.dimen.gap_s)))
        SendKey(description = sendWords, onTap = onSend)
    }
}

// The round terracotta Send key, 52 dp, with the white send icon; described to a screen reader as [description]. A
// tap runs [onTap].
@Composable
private fun SendKey(description: String, onTap: () -> Unit) {
    val touches: MutableInteractionSource = remember { MutableInteractionSource() }
    val pressed: Boolean = touches.collectIsPressedAsState().value
    val pressOffset: Dp = keyPressOffset(pressed)
    val face: Drawable = rememberThemeDrawable(R.attr.keyMainBackground)
    Box(
        modifier = Modifier
            .size(dimensionResource(R.dimen.size_button))
            // Down onto its ledge while pressed.
            .offset(y = pressOffset)
            .drawableBehind(drawable = face, pressed = pressed)
            .clickable(interactionSource = touches, indication = null, role = Role.Button, onClick = onTap)
            .semantics { contentDescription = description }
            // The icon sits on the face, above the ledge.
            .padding(bottom = dimensionResource(R.dimen.key_ledge)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(id = R.drawable.ic_send, color = colorResource(R.color.on_accent))
    }
}

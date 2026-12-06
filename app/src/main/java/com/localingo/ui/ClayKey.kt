package com.localingo.ui

// ClayKey.kt
//
// What this file does: it draws the app's key with words: a face on a ledge ("Clay keys"), at least 52 dp high (a
// 48 dp face on a 4 dp ledge) and as wide as its words. Pressed, it goes down onto its ledge and comes back up when the
// finger lifts (animation/KeyPress.kt). Its look comes from the theme: Clay's rounded key, Galaxy's pill, Comic's
// slanted key with capital letters, Notebook's sketched key. The kinds of key:
//  - MAIN: the terracotta key of the important step. At most one is in view.
//  - SECOND: the white key of the expected other step.
//  - SOFT: a pale key, a choice inside a card.
//  - FINISH: the dark key that leaves a finished task.
//  - DANGER: the red key of a delete, always with its trash can (so red is never the only sign), and only as the yes
//    of a question that asked first.
//  - QUIET: only its gray words, no face ("Skip", "Not today", "Skip practice"); pressed, a pale pill pressed into
//    the page. It does not move, and it is 48 dp high.
//  - DISCARD: a quiet key with red words and its trash can ("Discard"); it asks first.
//
// How it fits: any page draws a ClayKey with its words (from a strings file) and what a tap does.

import android.graphics.drawable.Drawable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import com.localingo.R
import com.localingo.animation.keyPressOffset
import com.localingo.ui.theme.AppTextStyles
import com.localingo.ui.theme.drawableBehind
import com.localingo.ui.theme.keyWords
import com.localingo.ui.theme.rememberAppText
import com.localingo.ui.theme.rememberThemeDrawable

/** The kinds of key (see the top of this file). */
enum class KeyKind {
    MAIN,
    SECOND,
    SOFT,
    FINISH,
    DANGER,
    QUIET,
    DISCARD,
}

/**
 * A key with [words], of the kind [kind], placed by [modifier]. A tap runs [onTap]. A key that is not [enabled] is
 * gray, does not move and cannot be tapped. [icon] is an icon at the start of its face (null: none).
 */
@Composable
fun ClayKey(
    words: String,
    kind: KeyKind,
    onTap: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: Int? = null,
) {
    // Whether a finger is on the key now: the clickable below reports it into this source.
    val touches: MutableInteractionSource = remember { MutableInteractionSource() }
    val fingerDown: Boolean = touches.collectIsPressedAsState().value
    val pressed: Boolean = fingerDown && enabled

    // The theme's drawable for this kind, how far down the key is drawn now, and the color of its words.
    val background: Drawable = rememberThemeDrawable(backgroundOf(kind))
    val quiet: Boolean = kind == KeyKind.QUIET || kind == KeyKind.DISCARD
    // A key with a face goes down onto its ledge while pressed; a quiet key has no ledge and stays.
    val pressOffset: Dp = keyPressOffset(pressed && !quiet)
    // A key with a face is 52 dp high (a 48 dp face on its ledge); a quiet key is 48 dp, with even room above and
    // under its words.
    var smallestHeight: Dp = dimensionResource(R.dimen.size_button)
    var roomUnder: Dp = dimensionResource(R.dimen.button_padding_bottom)
    if (quiet) {
        smallestHeight = dimensionResource(R.dimen.size_touch)
        roomUnder = dimensionResource(R.dimen.gap_m)
    }
    var wordsColor: Color = colorResource(wordsColorOf(kind))
    if (!enabled) {
        wordsColor = colorResource(R.color.off_text)
    }
    val text: AppTextStyles = rememberAppText()

    Box(
        modifier = modifier
            // A face of at least 48 dp on its ledge (52 dp in all), or 48 dp for a quiet key.
            .heightIn(min = smallestHeight)
            // Down onto the ledge while pressed.
            .offset(y = pressOffset)
            // The key's face and ledge, in the state it is in.
            .drawableBehind(drawable = background, pressed = pressed, enabled = enabled)
            // The tap. No ripple: the key's own movement shows the press.
            .clickable(
                interactionSource = touches,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onTap,
            )
            // The words sit on the face, above the ledge.
            .padding(
                start = dimensionResource(R.dimen.gap_xl),
                end = dimensionResource(R.dimen.gap_xl),
                top = dimensionResource(R.dimen.gap_m),
                bottom = roomUnder,
            ),
        contentAlignment = Alignment.Center,
    ) {
        // A key with an icon (Today's "Start check-in" and its microphone) shows it at the start of its face.
        if (icon != null) {
            Icon(id = icon, color = wordsColor, modifier = Modifier.align(Alignment.CenterStart))
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            // A delete or discard key always shows its trash can before its words.
            if (kind == KeyKind.DANGER || kind == KeyKind.DISCARD) {
                Icon(id = R.drawable.ic_delete, color = wordsColor)
                Spacer(modifier = Modifier.width(dimensionResource(R.dimen.gap_s)))
            }
            BasicText(
                text = keyWords(words, text),
                style = text.button.copy(color = wordsColor, textAlign = TextAlign.Center),
            )
        }
    }
}

// The theme attribute that names the drawable of a key of [kind].
private fun backgroundOf(kind: KeyKind): Int {
    return when (kind) {
        KeyKind.MAIN -> R.attr.keyMainBackground
        KeyKind.SECOND -> R.attr.keySecondBackground
        KeyKind.SOFT -> R.attr.keySoftBackground
        KeyKind.FINISH -> R.attr.keyFinishBackground
        KeyKind.DANGER -> R.attr.keyDangerBackground
        KeyKind.QUIET -> R.attr.keyQuietBackground
        KeyKind.DISCARD -> R.attr.keyQuietBackground
    }
}

// The color of the words on a key of [kind] (a color resource that follows the theme).
private fun wordsColorOf(kind: KeyKind): Int {
    return when (kind) {
        KeyKind.MAIN -> R.color.button_main_text
        KeyKind.SECOND -> R.color.button_outline_text
        KeyKind.SOFT -> R.color.text
        KeyKind.FINISH -> R.color.button_finish_text
        KeyKind.DANGER -> R.color.button_danger_text
        KeyKind.QUIET -> R.color.button_quiet_text
        KeyKind.DISCARD -> R.color.button_discard_text
    }
}

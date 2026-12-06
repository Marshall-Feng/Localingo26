package com.localingo.ui

// AppHeader.kt
//
// What this file does: it draws the header at the top of a card (the old app's AppHeader): the round back key, then a
// small caption over the page's title ("Daily check-in" over "What's coming up?"), and at the end an optional item: a
// quiet text key ("Skip practice", see HeaderKey) or a label ("1 of 3", "All done", see HeaderLabel), drawn by
// HeaderEnd with a small gap before it. The quiet key is the old app's header action: small bold words, no wider than
// the old header's end item, so longer words wrap inside it and the caption keeps its one line (the Spanish practice
// header: "Para la llamada del domingo" over "Practica con Gallito", "Omitir la practica" at the end). Without a
// caption the title sits beside the middle of the back key. The title is marked as a heading, so a screen reader can
// jump to it. When the title or the caption changes inside a step, the old words fade into the new ones
// (Motion.wordsFade). When the item at the end changes (on a page whose header stays while its steps change, or inside
// a step: "Skip practice" leaves after the answer), the old item fades out and the new one fades in with the timing of
// a step change, not at the tap (stepFade in animation/StepChange.kt). On the task pages each step has its own header
// (ui/StepWithHeader.kt), so a new step brings its header with it.
//
// How it fits: Settings and the task pages start their card with an AppHeader; its back key does what the phone's back
// gesture does (MainActivity: one step back inside a page that asked for it with PageBackHandler, else back to
// Today).

import android.graphics.drawable.Drawable
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import com.localingo.R
import com.localingo.animation.Motion
import com.localingo.animation.stepFade
import com.localingo.ui.theme.AppTextStyles
import com.localingo.ui.theme.drawableBehind
import com.localingo.ui.theme.keyWords
import com.localingo.ui.theme.rememberAppText
import com.localingo.ui.theme.rememberThemeDrawable

/**
 * A card's header with the [title], placed by [modifier]. The back key runs [onBack]. [caption] is the small line over
 * the title (null: none). [end] draws the optional item at the end of the row with its gap (a HeaderEnd; null: none).
 * Gives back nothing.
 */
@Composable
fun AppHeader(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    caption: String? = null,
    end: (@Composable () -> Unit)? = null,
) {
    val text: AppTextStyles = rememberAppText()
    Row(modifier = modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        RoundKey(icon = R.drawable.ic_arrow_back, description = stringResource(R.string.ui_back), onTap = onBack)
        Spacer(modifier = Modifier.width(dimensionResource(R.dimen.gap_s)))
        // The caption over the title; both take the rest of the row and wrap when they are long.
        Column(modifier = Modifier.weight(1f)) {
            if (caption != null) {
                Crossfade(targetState = caption, animationSpec = Motion.wordsFade(), label = "header caption") {
                    shownCaption: String ->
                    BasicText(text = shownCaption, style = text.smallSoft)
                }
            }
            Crossfade(targetState = title, animationSpec = Motion.wordsFade(), label = "header title") {
                shownTitle: String ->
                BasicText(
                    text = shownTitle,
                    style = text.title,
                    modifier = Modifier.semantics { heading() },
                )
            }
        }
        // The item at the end (HeaderEnd draws the small gap before it).
        if (end != null) {
            end()
        }
    }
}

/**
 * The item at the end of a header, with a small gap before it. [item] says which item is shown (null: none, and no
 * gap), and [content] draws it. When [item] changes, the old item fades out and the new one fades in at the same time
 * as the steps under the header change (stepFade), so it changes with the step, not at the tap. [T] is the page's own
 * kind of item: any value not equal to the shown one is a new item. Gives back nothing.
 */
@Composable
fun <T> HeaderEnd(item: T?, content: @Composable (T) -> Unit) {
    AnimatedContent(
        targetState = item,
        // Each item at the end of the room the header gives it.
        contentAlignment = Alignment.CenterEnd,
        // For each change, the old item fades out and the new one fades in, timed as the steps change.
        transitionSpec = { stepFade() },
        label = "header end",
    ) { shownItem: T? ->
        if (shownItem != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Spacer(modifier = Modifier.width(dimensionResource(R.dimen.gap_s)))
                content(shownItem)
            }
        }
    }
}

/**
 * A label for the end of a header, with [words] ("1 of 3", "All done"): the body text, bold, in the accent's color
 * for words. It is drawn inside a HeaderEnd, which fades it when it changes. Gives back nothing.
 */
@Composable
fun HeaderLabel(words: String) {
    val text: AppTextStyles = rememberAppText()
    BasicText(text = words, style = text.bodyBold.copy(color = colorResource(R.color.accent_strong)))
}

/**
 * A quiet key for the end of a header (the old app's header action, "Skip practice"): its [words] small and bold in
 * the quiet key's gray, with no face; pressed, the quiet key's pale pill. It is at least 48 x 48 dp, so a finger finds
 * it, and at most header_key_widest wide (the old header's end item), so longer words wrap onto two lines and the
 * caption and title keep their room. It is drawn inside a HeaderEnd. A tap runs [onTap]. Gives back nothing.
 */
@Composable
fun HeaderKey(words: String, onTap: () -> Unit) {
    val text: AppTextStyles = rememberAppText()
    // Whether a finger is on the key now: the clickable below reports it into this source.
    val touches: MutableInteractionSource = remember { MutableInteractionSource() }
    val pressed: Boolean = touches.collectIsPressedAsState().value
    val background: Drawable = rememberThemeDrawable(R.attr.keyQuietBackground)

    Box(
        modifier = Modifier
            // At least a finger's size, and no wider than the old header's end item.
            .sizeIn(
                minWidth = dimensionResource(R.dimen.size_touch),
                minHeight = dimensionResource(R.dimen.size_touch),
                maxWidth = dimensionResource(R.dimen.header_key_widest),
            )
            // The quiet key's pale pill while pressed (nothing at rest).
            .drawableBehind(drawable = background, pressed = pressed)
            // The tap. No ripple: the pill shows the press.
            .clickable(
                interactionSource = touches,
                indication = null,
                role = Role.Button,
                onClick = onTap,
            )
            // A little room at its sides, inside the pill.
            .padding(horizontal = dimensionResource(R.dimen.gap_xs)),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = keyWords(words, text),
            style = text.smallBold.copy(color = colorResource(R.color.button_quiet_text), textAlign = TextAlign.Center),
        )
    }
}

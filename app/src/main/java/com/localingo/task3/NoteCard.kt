package com.localingo.task3

// NoteCard.kt
//
// What this file does: it draws the card of "Check Notes" (the old app's spoken note): how long the learner spoke
// ("00:03", at the card's top left; left out for typed words), the words the record key heard in big bold letters in
// a gray sunk box with the pencil key ("Edit") at the box's top right, and the centered line "No audio was kept.".
// When the learner taps the pencil, the words become an edit box of the same size and style, with the cursor after
// the last word and the keyboard open; the pencil stays at the box's top right (as in the old app), and a tap on
// it while editing puts the cursor back in the box and opens the keyboard again. The keyboard's Done key, a hardware
// keyboard's Enter key, or Back ends the editing. When the words change because the learner said them again, the new
// words fade in over the old ones.
//
// How it fits: CheckNotesStep draws it and gives it the note from MomentState; the taps go back to the page, which
// decides. Gallito's hint may point at the pencil (CheckNotesStep says when). It draws with Compose's foundation only
// (BasicText and BasicTextField).

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.SoftwareKeyboardController
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import com.localingo.R
import com.localingo.animation.Motion
import com.localingo.gallito.GallitoStage
import com.localingo.ui.Card
import com.localingo.ui.Icon
import com.localingo.ui.SunkBox
import com.localingo.ui.theme.AppTextStyles
import com.localingo.ui.theme.rememberAppText

/**
 * The note's card, placed by [modifier]. [seconds] is how long the learner spoke (0 for typed words) and [words] the
 * note's words. While [editing] is true, the words are an edit box holding [editorValue]. [pencilHint] is the page's
 * Gallito when his hint points at the pencil now (null: no hint there). The taps: [onEdit] (the pencil), [onTyped]
 * (the learner typed; it gets the box's words and cursor) and [onEditDone] (the keyboard's Done key). Gives back
 * nothing.
 */
@Composable
fun NoteCard(
    seconds: Int,
    words: String,
    editing: Boolean,
    editorValue: TextFieldValue,
    pencilHint: GallitoStage?,
    onEdit: () -> Unit,
    onTyped: (TextFieldValue) -> Unit,
    onEditDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val text: AppTextStyles = rememberAppText()
    // The edit box asks for the keyboard when the editing starts; the keyboard is closed when it ends.
    val focusRequester: FocusRequester = remember { FocusRequester() }
    val keyboard: SoftwareKeyboardController? = LocalSoftwareKeyboardController.current

    // Each time the editing starts or ends: put the cursor in the edit box (which opens the keyboard), or close the
    // keyboard.
    LaunchedEffect(editing) {
        if (editing) {
            focusRequester.requestFocus()
        } else if (keyboard != null) {
            keyboard.hide()
        }
    }

    Card(modifier = modifier) {
        // How long the learner spoke, at the top left. Typed words (0 seconds) were never recorded: no time.
        if (seconds > 0) {
            BasicText(text = timerWords(seconds), style = text.small)
            Spacer(modifier = Modifier.height(dimensionResource(R.dimen.gap_m)))
        }

        // The words in the gray box, with the pencil at its top right.
        SunkBox(modifier = Modifier.fillMaxWidth()) {
            Row(modifier = Modifier.fillMaxWidth()) {
                // The words take the width the pencil leaves: plain text while reading, an edit box while editing.
                Box(modifier = Modifier.weight(1f)) {
                    if (editing) {
                        BasicTextField(
                            value = editorValue,
                            // Each change goes to the page; the Enter key ends the editing instead (typedOrDone).
                            onValueChange = { typed: TextFieldValue ->
                                typedOrDone(typed = typed, onTyped = onTyped, onEditDone = onEditDone)
                            },
                            modifier = Modifier
                                // As wide as the words' room.
                                .fillMaxWidth()
                                // It takes the cursor when the editing starts (the effect above).
                                .focusRequester(focusRequester),
                            textStyle = text.phrase,
                            keyboardOptions = KeyboardOptions(
                                capitalization = KeyboardCapitalization.Sentences,
                                imeAction = ImeAction.Done,
                            ),
                            keyboardActions = KeyboardActions(onDone = { onEditDone() }),
                            cursorBrush = SolidColor(colorResource(R.color.accent_strong)),
                        )
                    } else {
                        ShownWords(words = words, text = text)
                    }
                }
                // The pencil, also while editing (the words keep their lines). Reading, a tap starts the editing;
                // editing, it puts the cursor back in the box and opens the keyboard again (the old app's second tap).
                PencilKey(
                    onTap = {
                        if (editing) {
                            focusRequester.requestFocus()
                            if (keyboard != null) {
                                keyboard.show()
                            }
                        } else {
                            onEdit()
                        }
                    },
                    modifier = hintKeyMark(gallito = pencilHint),
                )
            }
        }
        Spacer(modifier = Modifier.height(dimensionResource(R.dimen.gap_m)))

        // Nothing of the voice is kept: only the words.
        BasicText(
            text = stringResource(R.string.moment_no_audio),
            style = text.caption.copy(textAlign = TextAlign.Center),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

// A change in the edit box: [typed] is what it holds now. A line break in it means the Enter key was pressed (a
// hardware keyboard's Enter types one; the phone keyboard shows Done in its place, and the words never hold one):
// that ends the editing, as Done does ([onEditDone]), and the line break is not kept. Any other change goes to
// [onTyped]. Gives back nothing.
private fun typedOrDone(typed: TextFieldValue, onTyped: (TextFieldValue) -> Unit, onEditDone: () -> Unit) {
    if (typed.text.contains("\n")) {
        onEditDone()
        return
    }
    onTyped(typed)
}

// The pencil key ("Edit"), placed by [modifier]: a 48 dp square with the pencil in its middle and no face (as in the
// old app). A tap runs [onTap]; a screen reader reads it as the button "Edit".
@Composable
private fun PencilKey(onTap: () -> Unit, modifier: Modifier = Modifier) {
    val description: String = stringResource(R.string.moment_edit)
    Box(
        modifier = modifier
            // 48 dp square: the smallest size a finger finds easily.
            .size(dimensionResource(R.dimen.size_touch))
            // A tap edits.
            .clickable(role = Role.Button, onClick = onTap)
            // What a screen reader says for the key, which shows no words.
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Icon(id = R.drawable.ic_edit, color = colorResource(R.color.text_soft))
    }
}

// The note's [words] in the big bold phrase style of [text] (20 sp: the old app's note, which its page drew at up to
// 120 percent, as Check Notes is drawn here). New words fade in over the old ones (at once when the
// phone's animations are removed).
@Composable
private fun ShownWords(words: String, text: AppTextStyles) {
    val fade: FiniteAnimationSpec<Float> = Motion.wordsFade()
    Crossfade(targetState = words, animationSpec = fade, label = "note words") { shown: String ->
        BasicText(text = shown, style = text.phrase, modifier = Modifier.fillMaxWidth())
    }
}

// The seconds in one minute, to show the time as minutes and seconds.
private const val SECONDS_PER_MINUTE: Int = 60

// Takes a number of [seconds]; gives back the words of how long the learner spoke: minutes and seconds, "00:07".
@Composable
private fun timerWords(seconds: Int): String {
    val minutes: Int = seconds / SECONDS_PER_MINUTE
    val secondsOfMinute: Int = seconds % SECONDS_PER_MINUTE
    return stringResource(R.string.mic_timer, minutes, secondsOfMinute)
}

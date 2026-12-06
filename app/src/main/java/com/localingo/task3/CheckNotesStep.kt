package com.localingo.task3

// CheckNotesStep.kt
//
// What this file does: it draws "Check Notes" (the old app's note page), where the words the record key heard wait for
// the learner: the note's card (NoteCard.kt) at the top, then, at the bottom, the record key with "Tap to talk" to say
// the words again (a tap to start, a tap to stop; while it listens, the words Gallito hears grow down from right under
// the note's card, ui/HeardWordsOverlay.kt), the terracotta "Save and practice" and the red "Discard" under it.
// The page draws the whole step, its header too, as large as the card has room for, up to 120 percent as in the old
// app (ui/StepWithHeader.kt), so the note, the record key and both keys always fit; the note's words are
// then never larger than the old note's (NoteCard.kt draws them in the phrase size). "Discard" asks first:
// the question "Discard this note?" opens over the page (ui/QuestionDialog.kt), with "Keep" and the red "Discard".
// While the learner edits the words, the record key and the keys stay under the card when the card has room for all
// of them (the keyboard is closed, or leaves room, as in the old app); else only the card shows, above
// the keyboard.
//
// How it fits: Task3Page draws it while the step is MomentStep.CHECK, with the note from MomentState, and decides what
// each tap does. Gallito's hint points at the pencil until the words are fixed, then at "Save and practice".

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.zIndex
import com.localingo.R
import com.localingo.gallito.GallitoStage
import com.localingo.ui.ClayKey
import com.localingo.ui.HeardWordsUnderNote
import com.localingo.ui.KeyKind
import com.localingo.ui.MicDock
import com.localingo.ui.QuestionDialog
import com.localingo.ui.hiddenUnlessItFits

/**
 * The "Check Notes" step. [gallito] is the page's Gallito (null while this step leaves). The note: [words], spoken
 * for [seconds]; [editing] says whether the words are in an edit box (holding [editorValue]), [fixed] whether the
 * learner already fixed them, and [askingDiscard] whether "Discard this note?" is asked. [micWords] is what the record
 * key hears when the learner says it again, and [recording] whether it listens now. The taps: [onEdit], [onTyped],
 * [onEditDone] (the note's card), [onStartRecording] and [onRecorded] (the record key's first and second tap),
 * [onSave], [onAskDiscard] ("Discard"), [onKeep] and [onDiscard] (the question's answers). Gives back nothing.
 */
@Composable
fun CheckNotesStep(
    gallito: GallitoStage?,
    words: String,
    seconds: Int,
    editing: Boolean,
    editorValue: TextFieldValue,
    fixed: Boolean,
    askingDiscard: Boolean,
    micWords: String,
    recording: Boolean,
    onEdit: () -> Unit,
    onTyped: (TextFieldValue) -> Unit,
    onEditDone: () -> Unit,
    onStartRecording: () -> Unit,
    onRecorded: (words: String, seconds: Int) -> Unit,
    onSave: () -> Unit,
    onAskDiscard: () -> Unit,
    onKeep: () -> Unit,
    onDiscard: () -> Unit,
) {
    // Gallito's hint points at one key: the pencil until the words are fixed, then "Save and practice".
    var pencilHint: GallitoStage? = null
    var saveHint: GallitoStage? = null
    if (fixed) {
        saveHint = gallito
    } else {
        pencilHint = gallito
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // The note's card.
        NoteCard(
            seconds = seconds,
            words = words,
            editing = editing,
            editorValue = editorValue,
            pencilHint = pencilHint,
            onEdit = onEdit,
            onTyped = onTyped,
            onEditDone = onEditDone,
            modifier = Modifier.fillMaxWidth(),
        )

        // While the record key listens: the words Gallito hears, growing down from right under the card, so they never
        // cover the note's words. They take no room, and are drawn in front of the parts under them.
        if (recording) {
            HeardWordsUnderNote(
                sentence = micWords,
                modifier = Modifier
                    // In front of the record key's row and the keys, which come later in this column.
                    .zIndex(1f),
            )
        }
        Spacer(modifier = Modifier.weight(1f))

        // At the bottom: the record key to say the words again, then the keys. While editing, they show only when
        // the card has room for all of them under the note (the keyboard is closed, or leaves room).
        var bottomModifier: Modifier = Modifier.fillMaxWidth()
        if (editing) {
            bottomModifier = bottomModifier.hiddenUnlessItFits()
        }
        Column(modifier = bottomModifier) {
            MicDock(
                recording = recording,
                scriptWords = micWords,
                onStart = onStartRecording,
                onStop = onRecorded,
            )
            Spacer(modifier = Modifier.height(dimensionResource(R.dimen.gap_m)))
            ClayKey(
                words = stringResource(R.string.moment_save),
                kind = KeyKind.MAIN,
                onTap = onSave,
                enabled = words.isNotBlank(),
                modifier = Modifier
                    // As wide as the card's content.
                    .fillMaxWidth()
                    // Gallito's hint, once the words are fixed.
                    .then(hintKeyMark(gallito = saveHint)),
            )
            Spacer(modifier = Modifier.height(dimensionResource(R.dimen.gap_s)))
            ClayKey(
                words = stringResource(R.string.moment_discard),
                kind = KeyKind.DISCARD,
                onTap = onAskDiscard,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }

    // The question over the page, while it is asked: "Keep" closes it, the red "Discard" throws the note away.
    if (askingDiscard) {
        QuestionDialog(
            title = null,
            words = stringResource(R.string.moment_discard_question),
            noWords = stringResource(R.string.moment_keep),
            yesWords = stringResource(R.string.moment_discard),
            yesKind = KeyKind.DANGER,
            onNo = onKeep,
            onYes = onDiscard,
        )
    }
}

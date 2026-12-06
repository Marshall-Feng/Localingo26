package com.localingo.task1

// NotQuiteStep.kt
//
// What this file does: it draws "Not quite" in the old app's look (its reason panel), where the learner tells Gallito
// what to fix in what he understood: the title "What should change?" and its soft line, two quick answers to choose
// from as chips ("I meant something else", "Wrong place or person"), a box to type in, and the main key "Try again
// with this" at the bottom, which can be tapped once the box holds something. A tap on a chip puts its words in the
// box, after what is there (as the old app's ReasonPanel): the chip then shows as chosen, and a second tap
// takes its words out of the box again. The learner may change the words before sending; the note it gives back is
// the box as it is. While the keyboard is open the card is short, so only the box and the key show.
//
// How it fits: Task1Page shows it on the NOT_QUITE step (after "Not quite" on Focus) and keeps what is typed (so it
// knows when Gallito's hint may peek out over the main key). With the note, Gallito thinks again and
// comes back to Focus with his second try (Task1Story.correctedUnderstanding). Back goes back to Focus.

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import com.localingo.R
import com.localingo.gallito.GallitoStage
import com.localingo.gallito.gallitoHintKey
import com.localingo.ui.ChoiceChip
import com.localingo.ui.ClayKey
import com.localingo.ui.KeyKind
import com.localingo.ui.TypingBox
import com.localingo.ui.theme.AppTextStyles
import com.localingo.ui.theme.rememberAppText

/**
 * The "Not quite" step. [typed] is the words in the box; each change (typed, or by a quick answer) goes to
 * [onTypedChange]. [gallito] is the stage his hint marks the main key on, once it can be tapped. [onSend] gets the
 * learner's note when they tap "Try again with this". Gives back nothing.
 */
@Composable
fun NotQuiteStep(
    typed: String,
    gallito: GallitoStage,
    onTypedChange: (String) -> Unit,
    onSend: (note: String) -> Unit,
) {
    val text: AppTextStyles = rememberAppText()

    // Whether the phone's keyboard is open: the card is short then, so only the box and the key show.
    val keyboardOpen: Boolean = WindowInsets.ime.getBottom(LocalDensity.current) > 0

    val somethingElse: String = stringResource(R.string.task1_quick_else)
    val wrongPlace: String = stringResource(R.string.task1_quick_place)

    // The joining words between two reasons in the box, as a quick answer puts them (". " in English).
    val between: String = stringResource(R.string.task1_reason_join, "", "")

    // The note: the box as it is, without spaces at its ends.
    val note: String = typed.trim()

    // The main key marks Gallito's hint only once it can be tapped.
    var keyModifier: Modifier = Modifier.fillMaxWidth()
    if (note.isNotEmpty()) {
        keyModifier = keyModifier.gallitoHintKey(stage = gallito, along = HINT_ALONG)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // The question, its line and the quick answers, unless the keyboard needs the room.
        if (!keyboardOpen) {
            BasicText(
                text = stringResource(R.string.task1_reason_title),
                style = text.title,
                modifier = Modifier.semantics { heading() },
            )
            Spacer(modifier = Modifier.height(dimensionResource(R.dimen.gap_xs)))
            BasicText(text = stringResource(R.string.task1_reason_line), style = text.bodySoft)
            Spacer(modifier = Modifier.height(dimensionResource(R.dimen.gap_m)))
            // The quick answers side by side, on a second line when they do not fit on one. A tap puts the answer's
            // words in the box; a tap on a chosen one takes them out again.
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.gap_s)),
                verticalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.gap_s)),
            ) {
                QuickAnswer(words = somethingElse, typed = typed, between = between, onTypedChange = onTypedChange)
                QuickAnswer(words = wrongPlace, typed = typed, between = between, onTypedChange = onTypedChange)
            }
            Spacer(modifier = Modifier.height(dimensionResource(R.dimen.gap_m)))
        }

        // Or in the learner's own words.
        TypingBox(
            value = typed,
            onValueChange = onTypedChange,
            hint = stringResource(R.string.task1_reason_hint),
            modifier = Modifier.fillMaxWidth(),
        )

        // The one main key of the step, at the bottom, at least gap_m under the box.
        Spacer(modifier = Modifier.weight(1f))
        Spacer(modifier = Modifier.height(dimensionResource(R.dimen.gap_m)))
        ClayKey(
            words = stringResource(R.string.task1_reason_send),
            kind = KeyKind.MAIN,
            onTap = { onSend(note) },
            enabled = note.isNotEmpty(),
            modifier = keyModifier,
        )
    }
}

// One quick answer with [words]: chosen while the box ([typed]) holds its words. A tap puts its words in the box,
// after what is there, joined by [between]; a tap on the chosen one takes them out again. The box's new words go to
// [onTypedChange].
@Composable
private fun QuickAnswer(words: String, typed: String, between: String, onTypedChange: (String) -> Unit) {
    val isChosen: Boolean = typed.contains(words)
    ChoiceChip(
        words = words,
        chosen = isChosen,
        onTap = {
            if (isChosen) {
                onTypedChange(withoutAnswer(typed = typed, words = words, between = between))
            } else {
                onTypedChange(withAnswer(typed = typed, words = words, between = between))
            }
        },
    )
}

// Takes the box's words [typed], a quick answer's [words] and the joining words [between]; gives back the box with the
// answer put after what is there (the answer alone when the box is empty).
private fun withAnswer(typed: String, words: String, between: String): String {
    val now: String = typed.trim()
    if (now.isEmpty()) {
        return words
    }
    return now + between + words
}

// Takes the box's words [typed], a quick answer's [words] and the joining words [between]; gives back the box with the
// answer taken out (as the old app's ReasonPanel does): where it stands alone, after another reason (with the joining
// words before it), or first with others after it.
private fun withoutAnswer(typed: String, words: String, between: String): String {
    var text: String = typed.trim()
    if (text == words) {
        text = ""
    } else if (text.contains(between + words)) {
        text = text.replaceFirst(between + words, "")
    } else if (text.startsWith(words + between)) {
        text = text.substring((words + between).length)
    } else {
        text = text.replaceFirst(words, "")
    }
    return text.trim()
}

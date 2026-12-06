package com.localingo.task1

// FocusStep.kt
//
// What this file does: it draws Focus (TA4 "Your news") in the old app's look: Gallito's line in a white
// box ("Here is what I understood. Is it right?", or "Thanks. Is this closer?" after a fix), then a card of what he
// understood, one row for each part with its icon in a pale terracotta disc: "You want to say" with the sentence in
// quotes, a thin line, and "Where". After a fix, a small line under the card says which note changed it. At the
// bottom, the learner's answer: the main key "Yes, make my phrases" and "Not quite" under it. The learner always
// confirms before Gallito writes.
//
// How it fits: Task1Page shows it on the FOCUS step with FakeAi's Understanding (Task1Story.understanding, or
// correctedUnderstanding after "Not quite"), and Gallito says the line of the box as the step appears. The main key
// is the one his hint peeks out over.

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import com.localingo.R
import com.localingo.gallito.GallitoStage
import com.localingo.gallito.gallitoHintKey
import com.localingo.stories.Understanding
import com.localingo.ui.Card
import com.localingo.ui.CardDivider
import com.localingo.ui.ClayKey
import com.localingo.ui.GallitoSays
import com.localingo.ui.IconRow
import com.localingo.ui.KeyKind
import com.localingo.ui.theme.AppTextStyles
import com.localingo.ui.theme.rememberAppText

/**
 * The Focus step: Gallito's [understanding]. [fixNote] is the learner's note after "Not quite" ("" when there was
 * none). [gallito] is the stage his hint marks the main key on. The taps: [onConfirm] (yes) and [onNotQuite]. Gives
 * back nothing.
 */
@Composable
fun FocusStep(
    understanding: Understanding,
    fixNote: String,
    gallito: GallitoStage,
    onConfirm: () -> Unit,
    onNotQuite: () -> Unit,
) {
    val text: AppTextStyles = rememberAppText()

    // Gallito's line: his first try, or his try after the learner's note.
    var says: String = stringResource(R.string.task1_focus_says)
    if (fixNote.isNotEmpty()) {
        says = stringResource(R.string.task1_focus_says_again)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        GallitoSays(words = says)
        Spacer(modifier = Modifier.height(dimensionResource(R.dimen.gap_m)))

        // What Gallito understood: what the learner wants to say, then where.
        Card(modifier = Modifier.fillMaxWidth()) {
            IconRow(
                icon = R.drawable.ic_record_voice_over,
                caption = stringResource(R.string.task1_focus_wanted),
                words = stringResource(R.string.task1_quoted, understanding.intendedMessage),
            )
            Spacer(modifier = Modifier.height(dimensionResource(R.dimen.gap_m)))
            CardDivider()
            Spacer(modifier = Modifier.height(dimensionResource(R.dimen.gap_m)))
            IconRow(
                icon = R.drawable.ic_place,
                caption = stringResource(R.string.task1_focus_where),
                words = understanding.context,
                wordsStyle = text.body,
            )
        }

        // After a fix: the learner's note that changed it.
        if (fixNote.isNotEmpty()) {
            Spacer(modifier = Modifier.height(dimensionResource(R.dimen.gap_s)))
            BasicText(text = stringResource(R.string.task1_changed, fixNote), style = text.caption)
        }

        // The learner's answer at the bottom: yes (the main key), or not quite under it.
        Spacer(modifier = Modifier.weight(1f))
        Spacer(modifier = Modifier.height(dimensionResource(R.dimen.gap_m)))
        ClayKey(
            words = stringResource(R.string.task1_yes_phrases),
            kind = KeyKind.MAIN,
            onTap = onConfirm,
            modifier = Modifier
                .fillMaxWidth()
                .gallitoHintKey(stage = gallito, along = HINT_ALONG),
        )
        Spacer(modifier = Modifier.height(dimensionResource(R.dimen.gap_s)))
        ClayKey(
            words = stringResource(R.string.task1_not_quite),
            kind = KeyKind.SECOND,
            onTap = onNotQuite,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

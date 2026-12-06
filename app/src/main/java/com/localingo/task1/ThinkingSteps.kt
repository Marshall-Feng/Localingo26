package com.localingo.task1

// ThinkingSteps.kt
//
// What this file does: it draws the two steps where Gallito thinks while FakeAi works out an answer (1.5 to 3 seconds
// each, as if a language model were writing), as the old app's working page: a big title in
// the middle of what he does, the soft line "Using what you told me and the goals you set", and a card with a row for
// each part of his work (ui/WorkingPage.kt, ui/ProgressRow.kt):
//  - UnderstandingStep, after Tell: "Gallito is working out what happened..."; the row "What you said: ..." is done,
//    and "Understanding what you told me" runs.
//  - WritingStep, after the learner's yes on Focus: "Gallito is writing a practice conversation..." while the talk is
//    written, then "Gallito is making your phrases..."; the rows "Writing your practice talk" (then "Your talk: ...")
//    and "Making your phrases" (waiting, running, then "Your phrases are made").
// Neither step has a key: the check-in goes on by itself when Gallito is done, and Back stops him.
//
// How it fits: Task1Page shows them on the UNDERSTANDING and WRITING steps, asks FakeAi meanwhile, and gives them
// what is done so far. Gallito himself thinks on the card's top edge (THINKING).

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.localingo.R
import com.localingo.ui.ProgressRow
import com.localingo.ui.ProgressState
import com.localingo.ui.WorkingPage

/** While Gallito works out what the learner said: [heard], what the learner said or typed. Gives back nothing. */
@Composable
fun UnderstandingStep(heard: String) {
    WorkingPage(
        title = stringResource(R.string.task1_busy_understanding),
        line = stringResource(R.string.task1_thinking_body),
    ) {
        ProgressRow(state = ProgressState.DONE, words = stringResource(R.string.task1_what_you_said, heard))
        ProgressRow(state = ProgressState.RUNNING, words = stringResource(R.string.task1_understanding))
    }
}

/**
 * While Gallito writes: the practice talk, then its phrases. [talkTitle] is the talk's title once it is written (null
 * before), and [phrasesMade] says whether the phrases are made. Gives back nothing.
 */
@Composable
fun WritingStep(talkTitle: String?, phrasesMade: Boolean) {
    // The title says what he does now: the talk first, then the phrases.
    var title: String = stringResource(R.string.task1_busy_talk)
    if (talkTitle != null) {
        title = stringResource(R.string.task1_busy_phrases)
    }

    // The talk's row: running while he writes it, then done with the talk's title.
    var talkState: ProgressState = ProgressState.RUNNING
    var talkWords: String = stringResource(R.string.task1_progress_talk)
    if (talkTitle != null) {
        talkState = ProgressState.DONE
        talkWords = stringResource(R.string.task1_progress_talk_done, talkTitle)
    }

    // The phrases' row: waiting for the talk, running once the talk is written, then done.
    var phrasesState: ProgressState = ProgressState.WAITING
    var phrasesWords: String = stringResource(R.string.task1_progress_phrases)
    if (phrasesMade) {
        phrasesState = ProgressState.DONE
        phrasesWords = stringResource(R.string.task1_progress_phrases_done)
    } else if (talkTitle != null) {
        phrasesState = ProgressState.RUNNING
    }

    WorkingPage(title = title, line = stringResource(R.string.task1_thinking_body)) {
        ProgressRow(state = talkState, words = talkWords)
        ProgressRow(state = phrasesState, words = phrasesWords)
    }
}

package com.localingo.task3

// ThinkingStep.kt
//
// What this file does: it draws the short wait after "Save and practice" as the old app's working page: the big
// centered words "Gallito is working...", the soft line "Using what you told me and the goals you set", and a card of
// what he does: the note, done ("What you said: ..."), "Understanding what you told me", running,
// and "Making your phrases", waiting. Gallito thinks on the card's top edge meanwhile. It has no key: the page moves on
// by itself when the scripted AI answers (after 1.5 to 3 seconds). Back goes back to "Check Notes" and stops the wait.
//
// How it fits: Task3Page draws it while the step is MomentStep.THINKING and asks the FakeAi meanwhile. The working
// page's look is the shared ui/WorkingPage.kt, and its rows' words are the check-in's (strings_task1.xml), as on
// Task 1's working steps.

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.localingo.R
import com.localingo.ui.ProgressRow
import com.localingo.ui.ProgressState
import com.localingo.ui.WorkingPage

/** The thinking step. [words] are the note's words. Gives back nothing. */
@Composable
fun ThinkingStep(words: String) {
    WorkingPage(
        title = stringResource(R.string.moment_working),
        modifier = Modifier.fillMaxWidth(),
        line = stringResource(R.string.task1_thinking_body),
    ) {
        // The note is heard; Gallito works out what it means; the phrases wait for that.
        ProgressRow(state = ProgressState.DONE, words = stringResource(R.string.task1_what_you_said, words))
        ProgressRow(state = ProgressState.RUNNING, words = stringResource(R.string.task1_understanding))
        ProgressRow(state = ProgressState.WAITING, words = stringResource(R.string.task1_progress_phrases))
    }
}

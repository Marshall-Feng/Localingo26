package com.localingo.task2

// WritingStep.kt
//
// What this file does: it draws the step where Gallito writes a set of phrases, as Task 1's working steps (the old
// app's working page): the header "Practice set" over "Gym", and under it a big centered
// title "Gallito is writing phrases for the gym", the soft line "Using what you told me and the goals you set", and a
// card of what he does: the learner's choice, done ("Understood: Chat with friends"), and "Making your phrases",
// running. Gallito thinks on the card's top edge from the step's first frame. There is no key and no seconds or Stop
// (as on Task 1's working steps): the set comes by itself after a moment (the scripted AI waits 1.5 to 3 seconds),
// and Back stops the writing. The whole step, its header too, is drawn at up to 120 percent, as the old app's working
// pages (ui/CardZoom.kt, WORKING_PAGE_ZOOM).
//
// How it fits: Task2Page shows it on the WRITING step, while it asks the scripted AI (PlaceVisit.writeSet). The
// working page is ui/WorkingPage.kt and its rows ui/ProgressRow.kt; Gallito is the window's one Gallito, and this
// step writes his mood (THINKING).

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.localingo.R
import com.localingo.gallito.GallitoMood
import com.localingo.ui.ProgressRow
import com.localingo.ui.ProgressState
import com.localingo.ui.WORKING_PAGE_ZOOM
import com.localingo.ui.WorkingPage
import com.localingo.ui.cardZoom

/**
 * The writing step of a visit to [placeName] ("gym"). [gallitoMood] is the window's Gallito mood holder (this step
 * writes his mood). [choice] is what the learner picked on "What fits today?" ("Chat with friends"; "" when it is not
 * given: then the card shows only the running row). The back key runs [onBack] (it stops the writing). Gives back
 * nothing.
 */
@Composable
fun WritingStep(
    gallitoMood: MutableState<GallitoMood>,
    placeName: String,
    onBack: () -> Unit,
    choice: String = "",
) {
    // Gallito thinks while he writes. The mood is written after the step's first drawing, so the window's Gallito
    // starts thinking on that same frame (the page's mood while the step is shown).
    SideEffect {
        gallitoMood.value = GallitoMood.THINKING
    }

    Column(
        modifier = Modifier
            // The whole card's room.
            .fillMaxSize()
            // The step drawn at up to the working page's size, or smaller when it does not fit the card.
            .cardZoom(largest = WORKING_PAGE_ZOOM),
    ) {
        VisitHeader(placeName = placeName, onBack = onBack)

        // The working page under the header: what Gallito does now, as on Task 1's working steps.
        WorkingPage(
            title = stringResource(R.string.place_busy_title, placeName),
            line = stringResource(R.string.place_busy_line),
        ) {
            // The learner's choice is done; the phrases are being made.
            if (choice.isNotEmpty()) {
                ProgressRow(state = ProgressState.DONE, words = stringResource(R.string.place_progress_choice, choice))
            }
            ProgressRow(state = ProgressState.RUNNING, words = stringResource(R.string.place_progress_phrases))
        }
    }
}

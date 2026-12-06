package com.localingo.task2

// DoneStep.kt
//
// What this file does: it draws the end of a visit to the gym, in the old app's look (its place end): the header
// "Practice set" over "Gym" with "All done" at its end, the bar of the set's phrases all filled, and a card that says
// how many phrases Sam kept ("Kept 2 phrases"), with the kept phrases under it, or "No phrases were kept." At the
// card's bottom, the main key "Done" goes back to Today. The step is drawn larger than a full page, at up to 120
// percent as the old app's place end, and smaller only when that does not fit (ui/CardZoom.kt). Gallito
// jumps for joy (the visit is done, whatever Sam kept), stays calm, and after a while peeks out at "Done".
//
// How it fits: Task2Page shows it on the DONE step; "Done" runs onLeave (MainActivity goes to Today, and the card
// lowers). The rows are PhraseRow.kt; Gallito's moments are VisitMood.kt.

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.localingo.R
import com.localingo.gallito.GallitoMood
import com.localingo.gallito.GallitoStage
import com.localingo.gallito.gallitoHintKey
import com.localingo.stories.Phrase
import com.localingo.ui.Card
import com.localingo.ui.ClayKey
import com.localingo.ui.KeyKind
import com.localingo.ui.StepBar
import com.localingo.ui.cardZoom
import com.localingo.ui.theme.AppTextStyles
import com.localingo.ui.theme.rememberAppText

// Where along "Done" Gallito's hint peeks out: near its right end, away from its centered words.
private const val MAIN_KEY_HINT_ALONG: Float = 0.85f

// The end is drawn at up to 120 percent, as in the old app (smaller only when it does not fit).
private const val DONE_ZOOM: Float = 1.2f

/**
 * The end of a visit to [placeName] ("gym"): [count] phrases were shown, and the [kept] ones (maybe none) are listed.
 * "Done" runs [onDone]; the back key runs [onBack]. [gallito] is the stage his hint is marked on and [gallitoMood] the
 * window's mood holder (this step writes his mood). Gives back nothing.
 */
@Composable
fun DoneStep(
    gallito: GallitoStage,
    gallitoMood: MutableState<GallitoMood>,
    placeName: String,
    count: Int,
    kept: List<Phrase>,
    onDone: () -> Unit,
    onBack: () -> Unit,
) {
    val text: AppTextStyles = rememberAppText()

    // Gallito on this step: a jump for joy, then calm, then he peeks out at "Done". The end is shown once in a visit.
    val mood: GallitoMood = rememberVisitMood(joyFirst = true, line = "", laterVisit = false)

    // The window's Gallito shows this step's mood: it is written after each drawing of the step.
    SideEffect {
        gallitoMood.value = mood
    }

    // The card's title: how many phrases were kept, or that none were.
    var title: String = stringResource(R.string.place_end_none)
    if (kept.isNotEmpty()) {
        title = pluralStringResource(R.plurals.place_end_kept, kept.size, kept.size)
    }

    Column(
        modifier = Modifier
            // The whole card's room.
            .fillMaxSize()
            // The step drawn at its size, or smaller when it does not fit the card.
            .cardZoom(largest = DONE_ZOOM),
    ) {
        // The header with "All done" at its end, and the bar of the set's phrases, all filled.
        VisitHeader(placeName = placeName, onBack = onBack, endLabel = stringResource(R.string.ui_all_done))
        Spacer(modifier = Modifier.height(dimensionResource(R.dimen.gap_m)))
        StepBar(steps = count, done = count, modifier = Modifier.fillMaxWidth())
        Spacer(modifier = Modifier.height(dimensionResource(R.dimen.gap_l)))

        // The card: what was kept.
        Card(modifier = Modifier.fillMaxWidth()) {
            BasicText(text = title, style = text.cardTitle)
            for (phrase in kept) {
                PhraseRow(phrase = phrase)
            }
        }

        // The room that is left, so the key stands at the card's bottom.
        Spacer(modifier = Modifier.height(dimensionResource(R.dimen.gap_l)))
        Spacer(modifier = Modifier.weight(1f))

        // The key that leaves the finished visit, with Gallito's hint behind it.
        ClayKey(
            words = stringResource(R.string.place_done),
            kind = KeyKind.MAIN,
            onTap = onDone,
            modifier = Modifier
                // As wide as the card.
                .fillMaxWidth()
                // The key Gallito's hint points at.
                .gallitoHintKey(stage = gallito, along = MAIN_KEY_HINT_ALONG),
        )
    }
}

package com.localingo.task2

// ChooseStep.kt
//
// What this file does: it draws the first step of a visit to the gym, in the old app's look (its place question): the
// header "Practice set" over "Gym", then a card that asks "At the gym?" and "What fits today?", with Sam's two kinds of
// talk there as raised rows with an arrow ("Chat with friends", "Ask about machines") and, under them, the quiet key
// "Not today" that ends the visit early. The step is drawn larger (145 percent) when the card has room (CardZoom.kt).
// Gallito says the question, stays calm, and after a while peeks out at the choices, near their right end. His head
// and comb then show above the first choice, beside the question's lines: so the lines take only the left part of
// the card (QUESTION_WIDTH), and a longer question (Spanish) takes two lines instead of running into him.
//
// How it fits: Task2Page shows it on the CHOOSE step and gives each tap to the visit (PlaceVisit) or to the page's
// onNotToday. The rows are ui/OptionRow.kt; Gallito's moments are VisitMood.kt.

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
import androidx.compose.ui.res.stringResource
import com.localingo.R
import com.localingo.gallito.GallitoMood
import com.localingo.gallito.GallitoStage
import com.localingo.gallito.gallitoHintKey
import com.localingo.ui.Card
import com.localingo.ui.ClayKey
import com.localingo.ui.KeyKind
import com.localingo.ui.OptionRow
import com.localingo.ui.cardZoom
import com.localingo.ui.theme.AppTextStyles
import com.localingo.ui.theme.rememberAppText

// Where along the choices Gallito's hint peeks out: near their right end, by the arrows.
private const val CHOICES_HINT_ALONG: Float = 0.85f

// The part of the card's width the question and its line take: the rest, at their right, is kept free for Gallito's
// head and comb when his hint peeks out over the choices' right end (the old app's peek never covered words).
private const val QUESTION_WIDTH: Float = 0.62f

// How large the place question is drawn when the card has room (the old app's 145 percent).
private const val CHOOSE_ZOOM: Float = 1.45f

/**
 * The question of a visit to [placeName] ("gym"). [choices] are the kinds of talk Sam has there; a tap on one runs
 * [onChoose] with its words. "Not today" runs [onNotToday], the back key [onBack]. [gallito] is the stage his hint is
 * marked on and [gallitoMood] the window's mood holder (this step writes his mood); [laterVisit] is true when the
 * visit has shown this step before. Gives back nothing.
 */
@Composable
fun ChooseStep(
    gallito: GallitoStage,
    gallitoMood: MutableState<GallitoMood>,
    laterVisit: Boolean,
    placeName: String,
    choices: List<String>,
    onChoose: (String) -> Unit,
    onNotToday: () -> Unit,
    onBack: () -> Unit,
) {
    val text: AppTextStyles = rememberAppText()
    val question: String = stringResource(R.string.place_at, placeName)
    val fits: String = stringResource(R.string.place_fits)

    // Gallito on this step: he asks the question, stays calm, then peeks out at the choices.
    val mood: GallitoMood = rememberVisitMood(joyFirst = false, line = question + " " + fits, laterVisit = laterVisit)

    // The window's Gallito shows this step's mood: it is written after each drawing of the step.
    SideEffect {
        gallitoMood.value = mood
    }

    Column(
        modifier = Modifier
            // The whole card's room.
            .fillMaxSize()
            // The step drawn at its size, or smaller when it does not fit the card.
            .cardZoom(largest = CHOOSE_ZOOM),
    ) {
        VisitHeader(placeName = placeName, onBack = onBack)
        Spacer(modifier = Modifier.height(dimensionResource(R.dimen.gap_l)))

        // The card: the question, one row for each kind of talk, and the way to end the visit early.
        Card(modifier = Modifier.fillMaxWidth()) {
            // The question and its line, clear of the room Gallito's hint peeks into.
            BasicText(
                text = question,
                style = text.cardTitle,
                modifier = Modifier.fillMaxWidth(fraction = QUESTION_WIDTH),
            )
            BasicText(
                text = fits,
                style = text.smallSoft,
                modifier = Modifier.fillMaxWidth(fraction = QUESTION_WIDTH),
            )

            // The choices. Gallito's hint peeks out from behind them, near their arrows.
            Column(
                modifier = Modifier
                    // As wide as the card.
                    .fillMaxWidth()
                    // The place Gallito's hint points at.
                    .gallitoHintKey(stage = gallito, along = CHOICES_HINT_ALONG),
            ) {
                // Each choice a small gap under the line or the row before it (as the old app's rows).
                for (choice in choices) {
                    Spacer(modifier = Modifier.height(dimensionResource(R.dimen.gap_s)))
                    OptionRow(words = choice, onTap = { onChoose(choice) })
                }
            }

            Spacer(modifier = Modifier.height(dimensionResource(R.dimen.gap_s)))
            ClayKey(
                words = stringResource(R.string.place_not_today),
                kind = KeyKind.QUIET,
                onTap = onNotToday,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

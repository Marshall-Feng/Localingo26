package com.localingo.task2

// OverviewStep.kt
//
// What this file does: it draws the set Gallito wrote, all at once, waiting for Sam's yes, in the old app's look (its
// place overview): the header "Practice set" over "Gym", a card that says "Here are 3 phrases for the gym. Practice
// these?" with the three phrases (words, tone, meaning), and at the card's bottom the main key "Practice these", which
// opens the phrases one at a time, and "Different ones", which asks Gallito for another set (shown while the story has
// one). The step is drawn larger (120 percent) when the card has room (ui/CardZoom.kt). Gallito presents the set, stays
// calm, and after a while peeks out at "Practice these".
//
// How it fits: Task2Page shows it on the OVERVIEW step and gives each tap to the visit (PlaceVisit). The rows are
// PhraseRow.kt; Gallito's moments are VisitMood.kt.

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
import com.localingo.ui.cardZoom
import com.localingo.ui.theme.AppTextStyles
import com.localingo.ui.theme.rememberAppText

// Where along "Practice these" Gallito's hint peeks out: near its right end, away from its centered words.
private const val MAIN_KEY_HINT_ALONG: Float = 0.85f

// How large the set is drawn when the card has room (the old app's 120 percent).
private const val OVERVIEW_ZOOM: Float = 1.2f

/**
 * The overview of a set of [phrases] for [placeName] ("gym"). "Practice these" runs [onPracticeThese]; "Different
 * ones" runs [onDifferentOnes] and is shown only when [hasAnotherSet] is true; the back key runs [onBack]. [gallito]
 * is the stage his hint is marked on and [gallitoMood] the window's mood holder (this step writes his mood);
 * [laterVisit] is true when the visit has shown this step before. Gives back nothing.
 */
@Composable
fun OverviewStep(
    gallito: GallitoStage,
    gallitoMood: MutableState<GallitoMood>,
    laterVisit: Boolean,
    placeName: String,
    phrases: List<Phrase>,
    hasAnotherSet: Boolean,
    onPracticeThese: () -> Unit,
    onDifferentOnes: () -> Unit,
    onBack: () -> Unit,
) {
    val text: AppTextStyles = rememberAppText()
    val title: String = pluralStringResource(R.plurals.place_overview_title, phrases.size, phrases.size, placeName)

    // Gallito on this step: he presents the set, stays calm, then peeks out at "Practice these".
    val mood: GallitoMood = rememberVisitMood(joyFirst = false, line = title, laterVisit = laterVisit)

    // The window's Gallito shows this step's mood: it is written after each drawing of the step.
    SideEffect {
        gallitoMood.value = mood
    }

    Column(
        modifier = Modifier
            // The whole card's room.
            .fillMaxSize()
            // The step drawn at its size, or smaller when it does not fit the card.
            .cardZoom(largest = OVERVIEW_ZOOM),
    ) {
        VisitHeader(placeName = placeName, onBack = onBack)
        Spacer(modifier = Modifier.height(dimensionResource(R.dimen.gap_l)))

        // The card of the set: its title, then one row for each phrase.
        Card(modifier = Modifier.fillMaxWidth()) {
            BasicText(text = title, style = text.cardTitle)
            for (phrase in phrases) {
                PhraseRow(phrase = phrase)
            }
        }

        // The room that is left, so the keys stand at the card's bottom.
        Spacer(modifier = Modifier.height(dimensionResource(R.dimen.gap_l)))
        Spacer(modifier = Modifier.weight(1f))

        // The one main key, with Gallito's hint behind it, and the other set while the story has one.
        ClayKey(
            words = stringResource(R.string.place_practice_these),
            kind = KeyKind.MAIN,
            onTap = onPracticeThese,
            modifier = Modifier
                // As wide as the card.
                .fillMaxWidth()
                // The key Gallito's hint points at.
                .gallitoHintKey(stage = gallito, along = MAIN_KEY_HINT_ALONG),
        )
        if (hasAnotherSet) {
            Spacer(modifier = Modifier.height(dimensionResource(R.dimen.gap_s)))
            ClayKey(
                words = stringResource(R.string.place_different),
                kind = KeyKind.SECOND,
                onTap = onDifferentOnes,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

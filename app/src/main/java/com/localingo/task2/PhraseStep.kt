package com.localingo.task2

// PhraseStep.kt
//
// What this file does: it draws one phrase of the set on a page of its own, in the old app's look (its phrase card):
// the header "Practice set" over "Gym" with "1 of 3" at its end, a bar of three parts, and a card with "Practice" and
// the phrase's tone, the phrase in large words, how to say it, a thin line, "Translation", the meaning and when to use
// it. At the card's bottom, the main key "Keep it" ("Keep it and finish" on the last phrase) and the quiet key "Skip"
// under it. The step is drawn at its normal size, smaller only when it does not fit (CardZoom.kt). Gallito says the
// phrase, stays calm, and after a while peeks out at "Keep it". "Keep it" makes him jump for joy on this card for a
// moment (the old app's short jump), and then the next phrase (or the end) comes.
//
// How it fits: Task2Page shows it on the PHRASE step, once for each phrase, and gives each tap to the visit
// (PlaceVisit). The tone tag is ui/ToneTag.kt; Gallito's moments are VisitMood.kt.

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import com.localingo.R
import com.localingo.animation.Motion
import com.localingo.gallito.GallitoMood
import com.localingo.gallito.GallitoStage
import com.localingo.gallito.gallitoHintKey
import com.localingo.stories.Phrase
import com.localingo.ui.Card
import com.localingo.ui.CardDivider
import com.localingo.ui.ClayKey
import com.localingo.ui.HighlightLegend
import com.localingo.ui.JOY_MS
import com.localingo.ui.KeyKind
import com.localingo.ui.SpanishText
import com.localingo.ui.StepBar
import com.localingo.ui.ToneTag
import com.localingo.ui.cardZoom
import com.localingo.ui.theme.AppTextStyles
import com.localingo.ui.theme.rememberAppText
import kotlinx.coroutines.delay

// Where along "Keep it" Gallito's hint peeks out: near its right end, away from its centered words.
private const val MAIN_KEY_HINT_ALONG: Float = 0.85f

// A phrase's page is drawn a little larger than its normal size, as in the old app (its "Keep it" key is
// 57 dp high, 1.1 times the 52 dp key), and smaller only when it does not fit.
private const val PHRASE_ZOOM: Float = 1.1f

/**
 * The page of one [phrase] for [placeName] ("gym"): the phrase at [position] (0 for the first) of [count]. "Keep it"
 * runs [onKeep], "Skip" runs [onSkip], the back key runs [onBack]. [gallito] is the stage his hint is marked on and
 * [gallitoMood] the window's mood holder (this step writes his mood); [laterVisit] is true when the visit has shown a
 * phrase before. Gives back nothing.
 */
@Composable
fun PhraseStep(
    gallito: GallitoStage,
    gallitoMood: MutableState<GallitoMood>,
    laterVisit: Boolean,
    placeName: String,
    phrase: Phrase,
    position: Int,
    count: Int,
    onKeep: () -> Unit,
    onSkip: () -> Unit,
    onBack: () -> Unit,
) {
    val text: AppTextStyles = rememberAppText()

    // Whether "Keep it" was tapped: Gallito is glad on this card for a moment, then the next phrase comes.
    val keeping: MutableState<Boolean> = remember { mutableStateOf(false) }

    // Gallito on this step: he says the phrase, stays calm, and peeks out at "Keep it"; glad once it is tapped.
    var mood: GallitoMood = rememberVisitMood(joyFirst = false, line = phrase.spanish, laterVisit = laterVisit)
    if (keeping.value) {
        mood = GallitoMood.JOY
    }

    // The window's Gallito shows this step's mood: it is written after each drawing of the step.
    SideEffect {
        gallitoMood.value = mood
    }

    // A LaunchedEffect is needed here: after "Keep it", Gallito is glad for JOY_MS, then the visit moves on (at once
    // without animations). If the step leaves before (Back), the effect stops and nothing more happens.
    LaunchedEffect(keeping.value) {
        if (keeping.value) {
            if (Motion.animationsOn()) {
                delay(JOY_MS)
            }
            onKeep()
        }
    }

    // A tap on "Keep it" or "Skip" while he is glad does nothing more.
    val keepTap: () -> Unit = {
        if (!keeping.value) {
            keeping.value = true
        }
    }
    val skipTap: () -> Unit = {
        if (!keeping.value) {
            onSkip()
        }
    }

    // The step bar arrives with the phrases before this one filled, then fills this phrase's part. A LaunchedEffect,
    // so the fill changes once the bar is drawn and the change moves.
    val filledParts: MutableState<Int> = remember { mutableStateOf(position) }
    LaunchedEffect(Unit) {
        filledParts.value = position + 1
    }

    // The main key's words: the last phrase also ends the visit.
    var keepWords: String = stringResource(R.string.place_keep_it)
    if (position == count - 1) {
        keepWords = stringResource(R.string.place_keep_finish)
    }

    Column(
        modifier = Modifier
            // The whole card's room.
            .fillMaxSize()
            // The step drawn at its size, or smaller when it does not fit the card.
            .cardZoom(largest = PHRASE_ZOOM),
    ) {
        // The header with "1 of 3" at its end, and the bar of the set's phrases under it.
        VisitHeader(
            placeName = placeName,
            onBack = onBack,
            endLabel = stringResource(R.string.place_position, position + 1, count),
        )
        Spacer(modifier = Modifier.height(dimensionResource(R.dimen.gap_m)))
        StepBar(steps = count, done = filledParts.value, modifier = Modifier.fillMaxWidth())
        Spacer(modifier = Modifier.height(dimensionResource(R.dimen.gap_l)))

        // The card of the phrase.
        Card(modifier = Modifier.fillMaxWidth()) {
            // "Practice", and the phrase's tone at the end of the line.
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                BasicText(
                    text = stringResource(R.string.place_practice_label),
                    style = text.captionBold,
                    modifier = Modifier.weight(1f),
                )
                ToneTag(tone = phrase.tone)
            }
            Spacer(modifier = Modifier.height(dimensionResource(R.dimen.gap_s)))

            // The phrase, large, and how to say it.
            SpanishText(words = phrase.spanish, style = text.question)
            Spacer(modifier = Modifier.height(dimensionResource(R.dimen.gap_xs)))
            HighlightLegend(words = phrase.spanish)
            Spacer(modifier = Modifier.height(dimensionResource(R.dimen.gap_xs)))
            BasicText(
                text = stringResource(R.string.place_pronunciation, phrase.pronunciation),
                style = text.caption.copy(fontStyle = FontStyle.Italic),
            )

            // A thin line, then the translation and when to use the phrase.
            Spacer(modifier = Modifier.height(dimensionResource(R.dimen.gap_m)))
            CardDivider()
            Spacer(modifier = Modifier.height(dimensionResource(R.dimen.gap_m)))
            BasicText(text = stringResource(R.string.place_translation), style = text.captionBold)
            Spacer(modifier = Modifier.height(dimensionResource(R.dimen.gap_s)))
            BasicText(text = phrase.meaning, style = text.body)
            Spacer(modifier = Modifier.height(dimensionResource(R.dimen.gap_s)))
            BasicText(text = phrase.usage, style = text.caption)
        }

        // The room that is left, so the keys stand at the card's bottom.
        Spacer(modifier = Modifier.height(dimensionResource(R.dimen.gap_l)))
        Spacer(modifier = Modifier.weight(1f))

        // The one main key, with Gallito's hint behind it, and the quiet "Skip" centered under it.
        ClayKey(
            words = keepWords,
            kind = KeyKind.MAIN,
            onTap = keepTap,
            modifier = Modifier
                // As wide as the card.
                .fillMaxWidth()
                // The key Gallito's hint points at.
                .gallitoHintKey(stage = gallito, along = MAIN_KEY_HINT_ALONG),
        )
        ClayKey(
            words = stringResource(R.string.place_skip),
            kind = KeyKind.QUIET,
            onTap = skipTap,
            modifier = Modifier.align(Alignment.CenterHorizontally),
        )
    }
}

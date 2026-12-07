package com.localingo.task1

// PhraseCardStep.kt
//
// What this file does: it draws one phrase card "For Sunday's call" (TA4: card 1 of 2, then 2 of 2) in the old app's
// phrase card look: a card with the caption "For Sunday's call" and the phrase's tone as a small tag at
// its end, the phrase in Spanish in the big phrase words, what it means, a thin line, and when to use it. Under the
// card, at the bottom, the main key "Keep it" and the quiet key "Skip" centered under it. The learner decides for
// each card.
//
// How it fits: Task1Page shows it on the PHRASE_ONE and PHRASE_TWO steps with a key phrase of FakeAi's Translation
// (Task1Story.translation), keeps the learner's choice for Done, and writes "1 of 2" in the header. "Keep it" is the
// key Gallito's hint peeks out over. The tone tag is the shared ui/ToneTag.kt, the same tag as on Task 2's phrases.

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import com.localingo.R
import com.localingo.gallito.GallitoStage
import com.localingo.gallito.gallitoHintKey
import com.localingo.stories.KeyPhrase
import com.localingo.ui.Card
import com.localingo.ui.CardDivider
import com.localingo.ui.ClayKey
import com.localingo.ui.HighlightLegend
import com.localingo.ui.KeyKind
import com.localingo.ui.SpanishText
import com.localingo.ui.ToneTag
import com.localingo.ui.theme.AppTextStyles
import com.localingo.ui.theme.rememberAppText

/**
 * One phrase card: [phrase] in Spanish, its tone, its meaning and when to use it. [gallito] is the stage his hint
 * marks "Keep it" on. The taps: [onKeep] and [onSkip]. Gives back nothing.
 */
@Composable
fun PhraseCardStep(phrase: KeyPhrase, gallito: GallitoStage, onKeep: () -> Unit, onSkip: () -> Unit) {
    val text: AppTextStyles = rememberAppText()

    Column(modifier = Modifier.fillMaxSize()) {
        // The card: the caption and the tone, the Spanish phrase, what it means; under a thin line, when to use it.
        Card(modifier = Modifier.fillMaxWidth()) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                BasicText(
                    text = stringResource(R.string.task1_for_sunday),
                    style = text.caption,
                    modifier = Modifier.weight(1f),
                )
                ToneTag(tone = phrase.tone, modifier = Modifier.padding(start = dimensionResource(R.dimen.gap_s)))
            }
            Spacer(modifier = Modifier.height(dimensionResource(R.dimen.gap_s)))
            SpanishText(words = phrase.spanish, style = text.phrase)
            Spacer(modifier = Modifier.height(dimensionResource(R.dimen.gap_xs)))
            HighlightLegend(words = phrase.spanish)
            Spacer(modifier = Modifier.height(dimensionResource(R.dimen.gap_xs)))
            BasicText(text = phrase.meaning, style = text.bodySoft)
            Spacer(modifier = Modifier.height(dimensionResource(R.dimen.gap_m)))
            CardDivider()
            Spacer(modifier = Modifier.height(dimensionResource(R.dimen.gap_m)))
            BasicText(text = phrase.usage, style = text.caption)
        }

        // The keys at the bottom: keep (the main key), and skip, quiet, centered under it.
        Spacer(modifier = Modifier.weight(1f))
        Spacer(modifier = Modifier.height(dimensionResource(R.dimen.gap_m)))
        ClayKey(
            words = stringResource(R.string.task1_keep_it),
            kind = KeyKind.MAIN,
            onTap = onKeep,
            modifier = Modifier
                .fillMaxWidth()
                .gallitoHintKey(stage = gallito, along = HINT_ALONG),
        )
        Spacer(modifier = Modifier.height(dimensionResource(R.dimen.gap_xs)))
        ClayKey(
            words = stringResource(R.string.task1_skip),
            kind = KeyKind.QUIET,
            onTap = onSkip,
            modifier = Modifier.align(Alignment.CenterHorizontally),
        )
    }
}

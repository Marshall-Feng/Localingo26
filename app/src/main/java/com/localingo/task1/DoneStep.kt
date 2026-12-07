package com.localingo.task1

// DoneStep.kt
//
// What this file does: it draws the end of the check-in (TA4 "Done") in the old app's done look:
// Gallito's line in its white box, how many phrases the learner kept ("Kept 2 phrases", or "No phrases were kept."),
// then a card "Now you can say it" with each kept phrase in a gray box and what it means under it, and at the bottom
// the dark key that leaves the finished task, "Back to Today".
//
// How it fits: Task1Page shows it on the DONE step with the phrase cards the learner kept, and tells MainActivity that
// the check-in is done as the step opens (Today then marks today). Gallito is glad all through the step. "Back to
// Today" runs the page's onLeave (the card lowers back to Today).

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.localingo.R
import com.localingo.stories.KeyPhrase
import com.localingo.ui.Card
import com.localingo.ui.ClayKey
import com.localingo.ui.GallitoSays
import com.localingo.ui.KeyKind
import com.localingo.ui.SpanishText
import com.localingo.ui.SunkBox
import com.localingo.ui.theme.AppTextStyles
import com.localingo.ui.theme.rememberAppText

/** The end of the check-in: the [kept] phrases. "Back to Today" runs [onFinish]. Gives back nothing. */
@Composable
fun DoneStep(kept: List<KeyPhrase>, onFinish: () -> Unit) {
    val text: AppTextStyles = rememberAppText()

    // How many phrases were kept, in words: Gallito's line.
    var keptWords: String = stringResource(R.string.task1_kept_none)
    if (kept.isNotEmpty()) {
        keptWords = pluralStringResource(R.plurals.task1_kept, kept.size, kept.size)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        GallitoSays(words = keptWords)

        // The kept phrases, each in its gray box with its meaning under it, in one card.
        if (kept.isNotEmpty()) {
            Spacer(modifier = Modifier.height(dimensionResource(R.dimen.gap_m)))
            Card(modifier = Modifier.fillMaxWidth()) {
                BasicText(text = stringResource(R.string.task1_done_say_it), style = text.cardTitle)
                for (phrase in kept) {
                    Spacer(modifier = Modifier.height(dimensionResource(R.dimen.gap_m)))
                    SunkBox(modifier = Modifier.fillMaxWidth()) {
                        SpanishText(words = phrase.spanish, style = text.phrase)
                    }
                    Spacer(modifier = Modifier.height(dimensionResource(R.dimen.gap_xs)))
                    BasicText(text = phrase.meaning, style = text.bodySoft)
                }
            }
        }

        // The key that leaves the finished check-in, at the bottom.
        Spacer(modifier = Modifier.weight(1f))
        Spacer(modifier = Modifier.height(dimensionResource(R.dimen.gap_m)))
        ClayKey(
            words = stringResource(R.string.task1_back_today),
            kind = KeyKind.FINISH,
            onTap = onFinish,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

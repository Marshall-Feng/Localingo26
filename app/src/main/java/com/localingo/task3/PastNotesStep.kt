package com.localingo.task3

// PastNotesStep.kt
//
// What this file does: it draws the past notes (in the look of the old app's Review page): the note's title ("Driver
// booking") as a small gray caption, then a card with the note's lines (the line to say in Spanish in bold, the
// learner's own words under it, and "No audio was kept."), a thin line, and the white key "I said it for real". The
// tap records a real use: the key becomes the green tag "Completed" with a check mark (so the change is never shown by
// color alone), and Gallito jumps for joy. The dark "Back to Today" key at the bottom leaves the task.
//
// How it fits: Task3Page draws it while the step is MomentStep.PAST_NOTES, with the note from MomentState, and decides
// what each tap does ("I said it for real" also tells MainActivity, so Today's real-use goal counts it). Gallito's hint
// points at "I said it for real", and once it is done, at "Back to Today".

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import com.localingo.R
import com.localingo.animation.Motion
import com.localingo.gallito.GallitoStage
import com.localingo.ui.Card
import com.localingo.ui.CardDivider
import com.localingo.ui.ClayKey
import com.localingo.ui.CompletedTag
import com.localingo.ui.KeyKind
import com.localingo.ui.SpanishText
import com.localingo.ui.theme.AppTextStyles
import com.localingo.ui.theme.rememberAppText

/**
 * The past notes step. [gallito] is the page's Gallito (null while this step leaves). The note: its [title], the
 * learner's [words], the Spanish line to say ([practiceSpanish], may be empty) and whether it is [completed]. The
 * taps: [onSaidForReal] ("I said it for real") and [onBackToToday] ("Back to Today"). Gives back nothing.
 */
@Composable
fun PastNotesStep(
    gallito: GallitoStage?,
    title: String,
    words: String,
    practiceSpanish: String,
    completed: Boolean,
    onSaidForReal: () -> Unit,
    onBackToToday: () -> Unit,
) {
    val text: AppTextStyles = rememberAppText()

    // Gallito's hint points at one key: "I said it for real" until it is done, then "Back to Today".
    var saidForRealHint: GallitoStage? = null
    var backHint: GallitoStage? = null
    if (completed) {
        backHint = gallito
    } else {
        saidForRealHint = gallito
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // The note's title, a small gray caption over its card.
        BasicText(text = title, style = text.smallBold.copy(color = colorResource(R.color.text_soft)))
        Spacer(modifier = Modifier.height(dimensionResource(R.dimen.gap_s)))

        // The note's card.
        Card(modifier = Modifier.fillMaxWidth()) {
            // The line to say in Spanish, then the learner's own words, then that no audio was kept.
            if (practiceSpanish.isNotEmpty()) {
                SpanishText(words = practiceSpanish, style = text.bodyBold)
            }
            BasicText(text = words, style = text.smallSoft)
            Spacer(modifier = Modifier.height(dimensionResource(R.dimen.gap_xs)))
            BasicText(text = stringResource(R.string.moment_no_audio), style = text.caption)
            Spacer(modifier = Modifier.height(dimensionResource(R.dimen.gap_m)))
            CardDivider()
            Spacer(modifier = Modifier.height(dimensionResource(R.dimen.gap_m)))

            // "I said it for real", or the "Completed" tag once the learner tapped it. The key fades into the tag, so
            // when Gallito's hint peeks from behind the key, he ducks away behind a key that is still there.
            Crossfade(targetState = completed, animationSpec = Motion.wordsFade(), label = "said for real") {
                shownCompleted: Boolean ->
                if (shownCompleted) {
                    CompletedTag(words = stringResource(R.string.moment_completed))
                } else {
                    ClayKey(
                        words = stringResource(R.string.moment_said_for_real),
                        kind = KeyKind.SECOND,
                        onTap = onSaidForReal,
                        modifier = Modifier
                            // As wide as the card's content.
                            .fillMaxWidth()
                            // Gallito's hint, until it is tapped.
                            .then(hintKeyMark(gallito = saidForRealHint)),
                    )
                }
            }
        }

        // The key that leaves the finished task, at the bottom.
        Spacer(modifier = Modifier.weight(1f))
        ClayKey(
            words = stringResource(R.string.moment_back_today),
            kind = KeyKind.FINISH,
            onTap = onBackToToday,
            modifier = Modifier
                // As wide as the card's content.
                .fillMaxWidth()
                // Gallito's hint, once the note is completed.
                .then(hintKeyMark(gallito = backHint)),
        )
    }
}

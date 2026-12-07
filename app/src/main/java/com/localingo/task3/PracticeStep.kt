package com.localingo.task3

// PracticeStep.kt
//
// What this file does: it draws "Try to say", the practice Gallito gives after he has thought (in the look of the old
// practice's "Try saying" box): a gray sunk box with the small caption "Try to say", the line in Spanish in big bold
// letters ("Si, si confirma esta noche.", the size of Gallito's question, as the old app shows it), how to
// say it in italics, and what it means (in the learner's language); and at the bottom of the card, the record key with
// "Tap to talk", as on Task 1's practice. The page draws the whole step, its header too, larger as in the old app (up
// to 120 percent, ui/StepWithHeader.kt). A tap to start and a tap to stop mean the learner said the line; the
// check-in is then done. While the key listens, the page shows the words Gallito hears above it
// (ui/HeardWordsOverlay.kt, as on Task 1's practice).
//
// How it fits: Task3Page draws it while the step is MomentStep.PRACTICE, with the line MomentState kept from the
// scripted AI's answer (PracticeLine.kt), and decides what the record key does. Gallito's hint points at the record key
// (the shared ui/MicDock.kt, with the hint mark as its keyModifier).

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import com.localingo.R
import com.localingo.gallito.GallitoStage
import com.localingo.ui.HighlightLegend
import com.localingo.ui.MicDock
import com.localingo.ui.SpanishText
import com.localingo.ui.SunkBox
import com.localingo.ui.theme.AppTextStyles
import com.localingo.ui.theme.rememberAppText

// Gallito's hint points at the record key's right side (old app: along 1.0 of the key); the key is round, so he
// stands beside it instead of peeking.
private const val RECORD_KEY_ALONG: Float = 1f

/**
 * The "Try to say" step. [gallito] is the page's Gallito (null while this step leaves). [line] is the line to try to
 * say, and [recording] says whether the record key listens now. The taps: [onStartRecording] (the record key's first
 * tap) and [onRecorded] (its second tap: the learner said the line). Gives back nothing.
 */
@Composable
fun PracticeStep(
    gallito: GallitoStage?,
    line: PracticeLine,
    recording: Boolean,
    onStartRecording: () -> Unit,
    onRecorded: (words: String, seconds: Int) -> Unit,
) {
    val text: AppTextStyles = rememberAppText()
    Column(modifier = Modifier.fillMaxSize()) {
        LineToSay(line = line, text = text)

        // The record key at the bottom of the card (as on Task 1's practice): tap it, say the line, tap it again.
        Spacer(modifier = Modifier.weight(1f))
        Spacer(modifier = Modifier.height(dimensionResource(R.dimen.gap_m)))
        MicDock(
            recording = recording,
            scriptWords = line.spanish,
            onStart = onStartRecording,
            onStop = onRecorded,
            keyModifier = hintKeyMark(gallito = gallito, along = RECORD_KEY_ALONG),
        )
    }
}

// The gray box of [line]: "Try to say", the Spanish line, how to say it, and its meaning, in the styles of [text].
// Gives back nothing.
@Composable
private fun LineToSay(line: PracticeLine, text: AppTextStyles) {
    SunkBox(modifier = Modifier.fillMaxWidth()) {
        BasicText(text = stringResource(R.string.moment_try_to_say), style = text.captionBold)
        Spacer(modifier = Modifier.height(dimensionResource(R.dimen.gap_s)))
        SpanishText(words = line.spanish, style = text.question)
        Spacer(modifier = Modifier.height(dimensionResource(R.dimen.gap_xs)))
        HighlightLegend(words = line.spanish)
        Spacer(modifier = Modifier.height(dimensionResource(R.dimen.gap_xs)))
        BasicText(
            text = stringResource(R.string.moment_how_to_say, line.pronunciation),
            style = text.caption.copy(fontStyle = FontStyle.Italic),
        )

        // What it means, in the learner's language (left out when the answer had no meaning for it).
        if (line.english.isNotEmpty()) {
            Spacer(modifier = Modifier.height(dimensionResource(R.dimen.gap_s)))
            BasicText(text = line.english, style = text.smallSoft)
        }
    }
}

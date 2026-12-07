package com.localingo.task3

// DoneStep.kt
//
// What this file does: it draws Done, the end of the check-in, right after the learner practiced the note's line (the
// old app's done page): Gallito's line in a white box under the step bar, "You practiced it. Next time, you can say
// it."; a card "Now you can say it" with the practiced line in a gray sunk box and its meaning under it; and the
// terracotta key "Done" at the bottom, which shows the past notes. Gallito is glad all through this step.
//
// How it fits: Task3Page draws it while the step is MomentStep.DONE (the page has told MainActivity the check-in is
// done, so Today marks today), with the line MomentState kept (PracticeLine.kt), and decides what "Done" does.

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
import com.localingo.R
import com.localingo.ui.Card
import com.localingo.ui.ClayKey
import com.localingo.ui.GallitoSays
import com.localingo.ui.KeyKind
import com.localingo.ui.SpanishText
import com.localingo.ui.SunkBox
import com.localingo.ui.theme.AppTextStyles
import com.localingo.ui.theme.rememberAppText

/**
 * The Done step. [line] is the line the learner practiced (null only if the scripted AI gave none: then the card
 * "Now you can say it" is left out). The "Done" key runs [onDone]. Gives back nothing.
 */
@Composable
fun DoneStep(line: PracticeLine?, onDone: () -> Unit) {
    val text: AppTextStyles = rememberAppText()
    Column(modifier = Modifier.fillMaxSize()) {
        // Gallito's line.
        GallitoSays(words = stringResource(R.string.moment_done_practiced))

        // The card of the practiced line: its title, the line in the gray box, and its meaning.
        if (line != null) {
            Spacer(modifier = Modifier.height(dimensionResource(R.dimen.gap_m)))
            Card(modifier = Modifier.fillMaxWidth()) {
                BasicText(text = stringResource(R.string.moment_now_you_can_say), style = text.cardTitle)
                Spacer(modifier = Modifier.height(dimensionResource(R.dimen.gap_m)))
                SunkBox(modifier = Modifier.fillMaxWidth()) {
                    SpanishText(words = line.spanish, style = text.phrase)
                }
                if (line.english.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(dimensionResource(R.dimen.gap_m)))
                    BasicText(text = line.english, style = text.smallSoft)
                }
            }
        }

        // The key at the bottom: on to the past notes.
        Spacer(modifier = Modifier.weight(1f))
        ClayKey(
            words = stringResource(R.string.moment_done),
            kind = KeyKind.MAIN,
            onTap = onDone,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

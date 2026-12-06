package com.localingo.checkin

// ExampleSheet.kt
//
// What this file does: it draws the sheet the "More" key opens on Tell (the old app's More sheet): a white sheet from
// the bottom of the window with its title "More" and a round close key, then the caption "For example" and an example
// sentence in a gray box. The example matches the chosen chip: what the learner may want to say on Sunday's call
// ("Coming up"), or what they wanted to say and could not ("Couldn't say it"). It only shows the example; nothing in
// it changes the check-in.
//
// How it fits: TellStep.kt opens it from the MoreKey under the question card and closes it with the sheet's close key
// or the phone's Back. The sheet itself is ui/BottomSheet.kt, drawn over the page and over Gallito.

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import com.localingo.R
import com.localingo.ui.BottomSheet
import com.localingo.ui.SunkBox
import com.localingo.ui.theme.AppTextStyles
import com.localingo.ui.theme.rememberAppText

/**
 * The More sheet with the example of the chosen chip ([missedMoment] is true for "Couldn't say it"). Its close key
 * and the phone's Back run [onClose]. Draw it only while it is open. Gives back nothing.
 */
@Composable
fun ExampleSheet(missedMoment: Boolean, onClose: () -> Unit) {
    val text: AppTextStyles = rememberAppText()

    // The example of the chosen chip.
    var example: String = stringResource(R.string.checkin_example_sentence)
    if (missedMoment) {
        example = stringResource(R.string.checkin_example_missed_sentence)
    }

    BottomSheet(title = stringResource(R.string.ui_more), onClose = onClose) {
        // The caption, then the example in its gray box.
        BasicText(text = stringResource(R.string.checkin_example), style = text.caption)
        Spacer(modifier = Modifier.height(dimensionResource(R.dimen.gap_s)))
        SunkBox(modifier = Modifier.fillMaxWidth()) {
            BasicText(text = example, style = text.body)
        }
    }
}

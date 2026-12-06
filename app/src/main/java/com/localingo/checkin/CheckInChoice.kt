package com.localingo.checkin

// CheckInChoice.kt
//
// What this file does: it draws the check-in's first choice, two chips side by side: "Coming up" (something the
// learner wants to say soon: Task 1) and "Couldn't say it" (a moment the learner missed: Task 3). The chosen chip
// stays pressed in, with a check mark (the old app's look).
//
// How it fits: the check-in is shared: Task 1 and Task 3 both start from its first step, Tell (TellStep.kt), so its
// parts live in checkin/ and its words in strings_checkin.xml. TellStep shows the choice at its top; a tap on the
// other chip changes which one is chosen, and the rest of the step under the chips changes with it (its question,
// TellQuestion.kt), while the chips keep their place.

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import com.localingo.R
import com.localingo.ui.ChoiceChip

/**
 * The check-in's choice, placed by [modifier]. [missedMoment] is true when "Couldn't say it" is chosen. The taps run
 * [onComingUp] and [onMissedMoment].
 */
@Composable
fun CheckInChoice(
    missedMoment: Boolean,
    onComingUp: () -> Unit,
    onMissedMoment: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(modifier = modifier) {
        ChoiceChip(
            words = stringResource(R.string.checkin_choice_coming_up),
            chosen = !missedMoment,
            onTap = onComingUp,
        )
        Spacer(modifier = Modifier.width(dimensionResource(R.dimen.gap_s)))
        ChoiceChip(
            words = stringResource(R.string.checkin_choice_missed),
            chosen = missedMoment,
            onTap = onMissedMoment,
        )
    }
}

package com.localingo.checkin

// TellQuestion.kt
//
// What this file does: it draws Gallito's question on Tell, the check-in's first step, in a white card under the chips
// (the old app's question card): with "Coming up" chosen, "Anything you want to say on your next conversation? Or
// something that did not go well today?" in the big question words; with "Couldn't say it" chosen, "What did you want
// to say?" in the same big words and "But could not say correctly." under it. The long question's lines are balanced,
// as for a heading, so no word or character is left alone on its last line (the Chinese question, too); the short one
// wraps as in the old app.
//
// How it fits: TellStep.kt draws it under the check-in's choice (CheckInChoice.kt). When the other chip is chosen, the
// part of the step under the chips changes with the step motion (animation/StepChange.kt), so the card's words change
// with it.

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.LineBreak
import com.localingo.R
import com.localingo.ui.Card
import com.localingo.ui.theme.AppTextStyles
import com.localingo.ui.theme.rememberAppText

/**
 * The card of Gallito's question on Tell, placed by [modifier]. [missedMoment] is true when "Couldn't say it" is
 * chosen. Gives back nothing.
 */
@Composable
fun TellQuestion(missedMoment: Boolean, modifier: Modifier = Modifier) {
    val text: AppTextStyles = rememberAppText()
    // The long question's style, with balanced lines (as the working page's title, ui/WorkingPage.kt).
    val longQuestionStyle: TextStyle = text.question.copy(lineBreak = LineBreak.Heading)

    // The words sit a little further in than the card's own room, as in the old card.
    val wordsRoom: Modifier = Modifier.padding(
        start = dimensionResource(R.dimen.gap_s),
        end = dimensionResource(R.dimen.gap_s),
    )

    Card(modifier = modifier.fillMaxWidth()) {
        if (missedMoment) {
            // "Couldn't say it": the question, then the line under it.
            BasicText(
                text = stringResource(R.string.checkin_missed_ask_title),
                style = text.question,
                modifier = wordsRoom,
            )
            Spacer(modifier = Modifier.height(dimensionResource(R.dimen.gap_xs)))
            BasicText(
                text = stringResource(R.string.checkin_missed_ask_body),
                style = text.body,
                modifier = wordsRoom,
            )
        } else {
            // "Coming up": the one long question.
            BasicText(
                text = stringResource(R.string.checkin_question_coming_up),
                style = longQuestionStyle,
                modifier = wordsRoom,
            )
        }
    }
}

package com.localingo.task1

// Task1Header.kt
//
// What this file does: it draws the top of a step of the check-in's card (the old app's check-in header): the header
// (ui/AppHeader.kt) with the round back key, the caption "Daily check-in" over the step's title, and, on some steps,
// an item at its end; then the step bar with its four labels (Tell, Focus, Your phrases, Practice), the current one
// in terracotta. The titles and items, step by step:
//  - Tell: "What's coming up?"; once "Couldn't say it" is chosen, "Save a moment", with the same bar, Tell its
//    current part (as in the old app).
//  - Gallito works it out: "Your focus". Focus and Not quite: "Did I get it right?".
//  - Gallito writes, and the phrase cards: "Your phrases"; on a card, "1 of 2" or "2 of 2" at the end.
//  - The practice: "For Sunday's call" over "Practice with Gallito", and the quiet key "Skip practice" at the end
//    until the learner answered.
//  - Done: "Nice work!" and "All done" at the end.
// Each step has its own header, which comes and leaves with it (as the old app's pages did). When the words
// change inside a step (Tell's title when the other chip is chosen), the old words fade into the new ones (AppHeader);
// when "Skip practice" leaves after the answer, it fades out (HeaderEnd in AppHeader.kt) and the step under the header
// moves up smoothly.
//
// How it fits: Task1Page draws it at the top of each step (ui/StepWithHeader.kt); the step's own part comes under it.

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import com.localingo.R
import com.localingo.animation.Motion
import com.localingo.ui.AppHeader
import com.localingo.ui.HeaderEnd
import com.localingo.ui.HeaderKey
import com.localingo.ui.HeaderLabel
import com.localingo.ui.StepBar

/**
 * The header and the step bar of the check-in on [step]. [missedMoment] is true when "Couldn't say it" is chosen on
 * Tell; [answered] says whether the learner answered in the practice. The back key runs [onBack]; "Skip practice"
 * runs [onSkipPractice]. Gives back nothing.
 */
@Composable
fun Task1Header(
    step: Task1Step,
    missedMoment: Boolean,
    answered: Boolean,
    onBack: () -> Unit,
    onSkipPractice: () -> Unit,
) {
    // The item at the end of the header, on the steps that have one (null: none).
    val endItem: EndItem? = endItemOf(step, answered)

    Column(
        modifier = Modifier
            // As wide as the card's content.
            .fillMaxWidth()
            // When the header's height changes inside a step (the practice's "Skip practice" leaves once the learner
            // answered, and the title takes one line again), the step under it moves up smoothly, not at once.
            .animateContentSize(animationSpec = Motion.sizeChange()),
    ) {
        AppHeader(
            title = stringResource(titleOf(step, missedMoment)),
            onBack = onBack,
            caption = stringResource(captionOf(step)),
            // The item changes with the step under the header, not at the tap (HeaderEnd).
            end = {
                HeaderEnd(
                    item = endItem,
                    content = { shownItem: EndItem -> EndItemPart(item = shownItem, onSkipPractice = onSkipPractice) },
                )
            },
        )
        Spacer(modifier = Modifier.height(dimensionResource(R.dimen.gap_m)))

        // The bar: the check-in's four parts with their labels, the current one in terracotta (on Tell also with
        // "Couldn't say it" chosen, as in the old app).
        val labels: List<String> = listOf(
            stringResource(R.string.checkin_bar_tell),
            stringResource(R.string.checkin_bar_focus),
            stringResource(R.string.task1_phrases_title),
            stringResource(R.string.checkin_bar_practice),
        )
        StepBar(
            steps = TASK1_BAR_PARTS,
            done = barPartsDone(step),
            labels = labels,
            current = barCurrentPart(step),
        )
    }
}

// The items the check-in's header can have at its end: a phrase card's number ("1 of 2", "2 of 2"), the quiet key
// "Skip practice", and "All done".
private enum class EndItem { CARD_ONE, CARD_TWO, SKIP_PRACTICE, ALL_DONE }

// Takes a [step] and whether the learner answered in the practice ([answered]); gives back the item at the end of
// the header on it, or null when it has none.
private fun endItemOf(step: Task1Step, answered: Boolean): EndItem? {
    if (step == Task1Step.PHRASE_ONE) {
        return EndItem.CARD_ONE
    }
    if (step == Task1Step.PHRASE_TWO) {
        return EndItem.CARD_TWO
    }
    if (step == Task1Step.PRACTICE && !answered) {
        return EndItem.SKIP_PRACTICE
    }
    if (step == Task1Step.DONE) {
        return EndItem.ALL_DONE
    }
    return null
}

// Draws the header's end [item]: a label, or the quiet key "Skip practice", which runs [onSkipPractice]. The key is
// the old app's small header key (HeaderKey): in a language with longer words it takes two lines, so the caption
// keeps one line and the header three lines, as in the old app.
@Composable
private fun EndItemPart(item: EndItem, onSkipPractice: () -> Unit) {
    when (item) {
        EndItem.CARD_ONE -> HeaderLabel(words = stringResource(R.string.task1_card_number, 1, PHRASE_CARDS))
        EndItem.CARD_TWO -> HeaderLabel(words = stringResource(R.string.task1_card_number, 2, PHRASE_CARDS))
        EndItem.SKIP_PRACTICE -> HeaderKey(words = stringResource(R.string.task1_skip_practice), onTap = onSkipPractice)
        EndItem.ALL_DONE -> HeaderLabel(words = stringResource(R.string.ui_all_done))
    }
}

// Takes a [step] (and whether "Couldn't say it" is chosen, [missedMoment]); gives back the string id of the header's
// title on it.
private fun titleOf(step: Task1Step, missedMoment: Boolean): Int {
    return when (step) {
        Task1Step.TELL -> {
            if (missedMoment) {
                R.string.checkin_title_moment
            } else {
                R.string.checkin_title_ask
            }
        }
        Task1Step.UNDERSTANDING -> R.string.task1_title_your_focus
        Task1Step.FOCUS -> R.string.task1_focus_title
        Task1Step.NOT_QUITE -> R.string.task1_focus_title
        Task1Step.WRITING -> R.string.task1_phrases_title
        Task1Step.PHRASE_ONE -> R.string.task1_phrases_title
        Task1Step.PHRASE_TWO -> R.string.task1_phrases_title
        Task1Step.PRACTICE -> R.string.task1_practice_title
        Task1Step.DONE -> R.string.task1_done_title
    }
}

// Takes a [step]; gives back the string id of the small caption over the title: the practice's is the talk it gets
// the learner ready for ("For Sunday's call"); every other step's is the page's name, "Daily check-in".
private fun captionOf(step: Task1Step): Int {
    if (step == Task1Step.PRACTICE) {
        return R.string.task1_for_sunday
    }
    return R.string.task1_caption
}

package com.localingo.task1

// Task1Gallito.kt
//
// What this file does: it holds the rules for Gallito on the check-in's steps (the old app's interactions):
//  - his line on each step, the words he says as the step appears (gallitoLineOf): Tell's question, Focus's line,
//    "What should change?", the phrase on a phrase card, and the partner's line in the practice (he plays her);
//  - his mood (moodOf): he thinks while FakeAi works, listens while the record key listens (he comes to the front),
//    is glad all through Done and for a moment after the learner keeps a phrase or answers, talks while he says his
//    line, peeks out over the step's key after a quiet while (his hint), and is calm the rest of the time;
//  - whether a step waits for a key his hint can show (hasHintKey).
//
// How it fits: Task1Page keeps the timers (how long he talks, the quiet while before the hint) and writes the mood
// moodOf gives into the window's mood holder; the steps mark the key his hint peeks out over (gallitoHintKey).

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.localingo.R
import com.localingo.gallito.GallitoMood

/**
 * Gallito's line on [step]: what he says as it appears, or "" when he says nothing there (he thinks, or is glad).
 * [missedMoment] is true when "Couldn't say it" is chosen on Tell; [fixed] says whether the learner sent a note after
 * "Not quite"; [answered] whether the learner answered in the practice. [phraseOne] and [phraseTwo] are the phrases of
 * the two cards and [partnerLine] the partner's line in the practice ("" while they are not written yet). Gives back
 * the line.
 */
@Composable
fun gallitoLineOf(
    step: Task1Step,
    missedMoment: Boolean,
    fixed: Boolean,
    answered: Boolean,
    phraseOne: String,
    phraseTwo: String,
    partnerLine: String,
): String {
    when (step) {
        Task1Step.TELL -> {
            if (missedMoment) {
                return stringResource(R.string.checkin_missed_ask_title)
            }
            return stringResource(R.string.checkin_question_coming_up)
        }
        Task1Step.FOCUS -> {
            if (fixed) {
                return stringResource(R.string.task1_focus_says_again)
            }
            return stringResource(R.string.task1_focus_says)
        }
        Task1Step.NOT_QUITE -> return stringResource(R.string.task1_reason_title)
        Task1Step.PHRASE_ONE -> return phraseOne
        Task1Step.PHRASE_TWO -> return phraseTwo
        Task1Step.PRACTICE -> {
            if (answered) {
                return ""
            }
            return partnerLine
        }
        // He thinks on these, and is glad on Done: no line.
        Task1Step.UNDERSTANDING -> return ""
        Task1Step.WRITING -> return ""
        Task1Step.DONE -> return ""
    }
}

/**
 * Takes the shown [step], whether the record key listens ([recording]), whether he is glad for a moment
 * ([cheering]), whether he still says his line ([saying]) and whether it is time for his hint ([hinting]); gives back
 * Gallito's mood.
 */
fun moodOf(
    step: Task1Step,
    recording: Boolean,
    cheering: Boolean,
    saying: Boolean,
    hinting: Boolean,
): GallitoMood {
    if (isThinking(step)) {
        return GallitoMood.THINKING
    }
    if (recording) {
        return GallitoMood.LISTENING
    }
    if (step == Task1Step.DONE || cheering) {
        return GallitoMood.JOY
    }
    if (saying) {
        return GallitoMood.TALKING
    }
    if (hinting) {
        return GallitoMood.HINT
    }
    return GallitoMood.IDLE
}

/**
 * Takes the shown [step], whether the learner types on Tell ([typing]), whether the record key listens
 * ([recording]), whether the learner answered in the practice ([answered]) and whether "Not quite" has a note to send
 * ([reasonReady]); gives back true when the step waits for a key Gallito's hint can show: the record key (Tell, and
 * the practice before the answer), "Yes, make my phrases", "Try again with this", "Keep it" and "Go on".
 */
fun hasHintKey(
    step: Task1Step,
    typing: Boolean,
    recording: Boolean,
    answered: Boolean,
    reasonReady: Boolean,
): Boolean {
    return when (step) {
        Task1Step.TELL -> !typing && !recording
        Task1Step.FOCUS -> true
        Task1Step.NOT_QUITE -> reasonReady
        Task1Step.PHRASE_ONE -> true
        Task1Step.PHRASE_TWO -> true
        Task1Step.PRACTICE -> answered || !recording
        Task1Step.UNDERSTANDING -> false
        Task1Step.WRITING -> false
        Task1Step.DONE -> false
    }
}

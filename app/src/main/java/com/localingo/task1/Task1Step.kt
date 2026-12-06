package com.localingo.task1

// Task1Step.kt
//
// What this file does: it lists the steps of Task 1, the daily check-in, in the order the learner meets them (the
// TA4 workflow of Task 1), and says how the step bar shows each step. The check-in has four parts on the bar, each
// with a label under it (the old app's check-in bar):
//  1. Tell: the learner says what is coming up (TELL).
//  2. Focus: Gallito works it out (UNDERSTANDING) and shows what he understood (FOCUS); "Not quite" lets the learner
//     fix it (NOT_QUITE).
//  3. Your phrases: after the learner's yes, Gallito writes the practice talk and its phrases (WRITING); two phrase
//     cards "For Sunday's call" follow, keep or skip each (PHRASE_ONE, PHRASE_TWO).
//  4. Practice: the partner's mother's line, answered by voice or skipped (PRACTICE).
// On DONE the whole bar is filled. A part is the current one (its label in terracotta) while its steps are shown;
// the parts before it are filled.
//
// How it fits: Task1Page keeps the step it shows and draws the step's own part (the check-in's TellStep,
// UnderstandingStep, FocusStep and the others); Task1Header draws the bar with these numbers.

/** The steps of the check-in, in order. */
enum class Task1Step {
    TELL,
    UNDERSTANDING,
    FOCUS,
    NOT_QUITE,
    WRITING,
    PHRASE_ONE,
    PHRASE_TWO,
    PRACTICE,
    DONE,
}

/** How many parts the step bar has: Tell, Focus, Your phrases and Practice. */
const val TASK1_BAR_PARTS: Int = 4

/** How many phrase cards "For Sunday's call" the check-in shows (TA4: 1 of 2, then 2 of 2). */
const val PHRASE_CARDS: Int = 2

/**
 * Where along a step's main key Gallito's hint peeks out: near its right end, away from the key's centered words
 * (the old app's hint).
 */
const val HINT_ALONG: Float = 0.85f

/** Takes a [step]; gives back the index of the bar's current part on it (0 is Tell). */
fun barCurrentPart(step: Task1Step): Int {
    return when (step) {
        Task1Step.TELL -> 0
        Task1Step.UNDERSTANDING -> 1
        Task1Step.FOCUS -> 1
        Task1Step.NOT_QUITE -> 1
        Task1Step.WRITING -> 2
        Task1Step.PHRASE_ONE -> 2
        Task1Step.PHRASE_TWO -> 2
        Task1Step.PRACTICE -> 3
        Task1Step.DONE -> 3
    }
}

/**
 * Takes a [step]; gives back how many parts of the step bar are filled while it is shown: the parts before the
 * current one, and all four on Done.
 */
fun barPartsDone(step: Task1Step): Int {
    if (step == Task1Step.DONE) {
        return TASK1_BAR_PARTS
    }
    return barCurrentPart(step)
}

/** Takes a [step]; gives back true when Gallito is thinking on it (FakeAi is working out an answer). */
fun isThinking(step: Task1Step): Boolean {
    return step == Task1Step.UNDERSTANDING || step == Task1Step.WRITING
}

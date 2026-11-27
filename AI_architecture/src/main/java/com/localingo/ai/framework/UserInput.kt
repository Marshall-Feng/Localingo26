package com.localingo.ai.framework

// UserInput.kt
//
// What this file does: it names what a run starts from: the learner's own words (a check-in) or the thing a phrase set
// is for (a goal, a role or a place).
//
// How it fits: the app gives a UserInput when it starts a run (AiReadWrite.start). A workflow takes the kind it starts
// with (Workflow.startsWith): CHECK_IN takes Words, PHRASE_SET takes About.

/** What a run starts from. The two classes below are the only kinds ("sealed"). */
sealed interface UserInput {

    /** What the learner typed (or said). Making one with blank text throws IllegalArgumentException. */
    data class Words(val text: String) : UserInput {
        init {
            if (text.isBlank()) {
                throw IllegalArgumentException("the input of a check-in is empty")
            }
        }
    }

    /** The [focus] a phrase set is for. */
    data class About(val focus: Focus) : UserInput
}

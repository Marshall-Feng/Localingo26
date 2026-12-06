package com.localingo.task3

// MomentStep.kt
//
// What this file does: it lists the steps of Task 3, a missed moment saved by voice and practiced, in the order the
// learner meets them. Task 3 starts on the check-in's Tell (checkin/TellStep.kt, with "Couldn't say it" chosen); its
// own page begins with the words the learner said there.
//
// How it fits: MomentState keeps the step that is shown; Task3Page draws it, and the step change
// (animation/StepChange.kt) slides from one step to the next.

/** The steps of a missed moment after Tell, in the order the learner meets them. */
enum class MomentStep {
    /** Check Notes: the words the record key heard; the learner says them again or edits them, then saves. */
    CHECK,

    /** Gallito thinks about the note (the scripted AI waits). */
    THINKING,

    /** Try to say: Gallito gives the line in Spanish, and the learner taps the record key to say it. */
    PRACTICE,

    /** Done: the learner practiced the note's line. */
    DONE,

    /** Past notes: the saved note, where the learner can say they used it for real. */
    PAST_NOTES,
}

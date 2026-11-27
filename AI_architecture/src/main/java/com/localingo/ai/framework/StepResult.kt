package com.localingo.ai.framework

// StepResult.kt
//
// What this file does: it names what a step can make, as one family of small classes (StepResult): the situation, the
// practice conversation, the follow-up question, the translation, the profile change and the phrase set.
//
// How it fits: a run keeps the results its steps made (Run.kt) and puts the one that waits for the learner into the
// Waiting state (RunState.kt); a screen draws it from there. A saved run writes and reads the results (RunSaving.kt).

/**
 * What a step made, for a screen to draw and for the learner to confirm. A "sealed" interface has a fixed list of
 * kinds (the classes below), so code that looks at a StepResult can handle every kind.
 */
sealed interface StepResult {
    /** The safety note of the result, or "" when it has none. A result with a safety note always waits for the learner. */
    val safetyNote: String

    /** The situation the understanding step found ([issue]). */
    data class Situation(val issue: ContextIssue) : StepResult {
        override val safetyNote: String
            get() {
                return issue.safetyNote
            }
    }

    /** The practice conversation of the conversation step, in the learner's own language. */
    data class Talk(val conversation: Conversation) : StepResult {
        override val safetyNote: String
            get() {
                return conversation.safetyNote
            }
    }

    /**
     * The understanding step needs one more thing and asks [question] (question [number] of at most [of]). [draft] is
     * its best guess of the situation: the learner answers (the step runs again) or skips (the draft becomes the
     * situation). It is not a result a later step can use, so the run does not keep it as one, and it has no safety
     * note.
     */
    data class Question(val draft: ContextIssue, val question: String, val number: Int, val of: Int) : StepResult {
        override val safetyNote: String
            get() {
                return ""
            }
    }

    /** The conversation in the target language, with study notes ([translation]). */
    data class Translated(val translation: Translation) : StepResult {
        override val safetyNote: String
            get() {
                return translation.safetyNote
            }
    }

    /**
     * What the profile update did ([update]): the new profile and what was added to it. A session with a safety note
     * is redirected instead (see ProfileUpdateStep.kt).
     */
    data class ProfileChange(val update: ProfileUpdate) : StepResult {
        override val safetyNote: String
            get() {
                return ""
            }
    }

    /** The phrase set for a goal, a role or a place ([set]). */
    data class Phrases(val set: PhraseSet) : StepResult {
        override val safetyNote: String
            get() {
                return set.safetyNote
            }
    }
}

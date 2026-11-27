package com.localingo.ai.framework

// RunView.kt
//
// What this file does: it lists what a screen may read of a run, whether the run is live (Run) or was saved and read
// back (SavedRun). Reading never changes the run.
//
// How it fits: a presenter that draws the chat of a check-in, the Diary or a list of check-ins reads a RunView and never
// needs to know which of the two kinds it has. Run.kt and SavedRun.kt both fill it in.

/**
 * The read-only side of a run. [state] says where the run is; [situation], [conversation], [translation] and [phrases]
 * are what it has made so far (null for a step that has made nothing yet, and for a result the workflow does not
 * make); rejections(step) gives the results the learner turned down for a step, oldest first, with the reasons.
 */
interface RunView {
    /** The id of the run: the id of its session in the learner's profile. */
    val id: String

    /** The workflow, so a screen knows the steps and their order. */
    val workflow: Workflow

    /** What the run started from: the learner's words or a focus. */
    val input: UserInput

    /** Where the run is now. */
    val state: RunState

    /** The situation the understanding step found, once it has one. */
    val situation: ContextIssue?

    /** The practice conversation, once it has one. */
    val conversation: Conversation?

    /** The translation, once it has one. */
    val translation: Translation?

    /** The phrase set (of a phrase set run), once it has one. */
    val phrases: PhraseSet?

    /** The results the learner turned down for [step], oldest first. Empty for a step that takes no rejection. */
    fun rejections(step: StepId): List<Rejection<StepResult>>

    /**
     * The follow-up questions the understanding step asked and the learner answered, in order. The question that waits
     * for an answer is not here: it is the StepResult.Question of the Waiting state.
     */
    val followUps: List<FollowUp>

    /** The learner's own words when the run started from words (a check-in), else "". */
    val words: String
        get() {
            val start = input
            if (start is UserInput.Words) {
                return start.text
            }
            return ""
        }

    /** True when every step of the run is finished. */
    val isDone: Boolean
        get() {
            return state is RunState.Done
        }
}

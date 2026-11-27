package com.localingo.ai.bert

// Understander.kt
//
// What this file does: it declares the one port between the framework and the small understanding model: the
// Understander interface, and what it answers (UnderstandingResult: understood, or handed over to a writer).
//
// How it fits: the framework calls the small model only through this interface (RunOneStep.kt in the framework);
// BertUnderstander (BertUnderstander.kt) is the one implementation.

import com.localingo.ai.framework.ContextIssue
import com.localingo.ai.framework.JsonObject
import com.localingo.ai.framework.Profile

/**
 * What the framework calls for the understanding step. One call reads the learner's words and either answers with a
 * result the learner can confirm, or hands the step over to a writer.
 */
interface Understander {
    /**
     * Understands [input] for the learner of [profile]. [rejected] are the results the learner turned down.
     * [mustAnswer] is true when no writer can take the step over. Never throws for the input: every reason not to answer
     * is an UnderstandingResult.HandOver. Throws StoppedException when stop() ended the call.
     */
    fun understand(input: String, profile: Profile, rejected: List<ContextIssue>, mustAnswer: Boolean): UnderstandingResult

    /** Ends the call in progress at once. Does nothing when none runs. */
    fun stop()
}

/**
 * What the understanding step answered: Understood (a result) or HandOver (a reason). Both carry the [scores] of the
 * labels, for the developer views. The two classes below are the only kinds ("sealed").
 */
sealed interface UnderstandingResult {
    /** The scores of the labels: the top few of each group, rounded. */
    val scores: JsonObject

    /** A situation ([value]) the learner can confirm. */
    class Understood(val value: ContextIssue, override val scores: JsonObject) : UnderstandingResult

    /** The step goes on with a writer. [reason] is a short sentence for the records. */
    class HandOver(val reason: String, override val scores: JsonObject = LinkedHashMap()) : UnderstandingResult
}

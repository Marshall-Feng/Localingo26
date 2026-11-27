package com.localingo.ai.bert

// BertUnderstander.kt
//
// What this file does: it is the Understander the app uses: the understanding step on the small model (an encoder),
// with the two data files (labels.json and templates.json). Any failure of the engine (a pack that cannot be read, an
// arithmetic error) becomes a handover to the writer, never an error the learner sees; only a stop is passed on.
//
// How it fits: ModelRegistry makes one when the learner's small model is opened. The framework calls it through the
// Understander interface; the work is done by understandByLabels (UnderstandByLabels.kt).

import com.localingo.ai.framework.ContextIssue
import com.localingo.ai.framework.Profile
import com.localingo.ai.framework.StoppedException

/** The understanding step on [encoder], with the labels and templates of [data]. */
class BertUnderstander(private val encoder: EncoderModel, private val data: UnderstandingData) : Understander {

    // The vectors of the label descriptions: those the pack stores, and the others made when first needed.
    private val vectors: LabelVectors = LabelVectors(encoder)

    override fun understand(
        input: String,
        profile: Profile,
        rejected: List<ContextIssue>,
        mustAnswer: Boolean,
    ): UnderstandingResult {
        try {
            return understandByLabels(input, profile, rejected, encoder, vectors, data.labels, data.templates,
                mustAnswer)
        } catch (stopped: StoppedException) {
            throw stopped
        } catch (problem: Exception) {
            // The reason names the problem, or at least its kind when it has no message.
            var detail = problem.message
            if (detail == null) {
                detail = problem::class.simpleName
            }
            return UnderstandingResult.HandOver("the small model could not be used: $detail")
        }
    }

    override fun stop() {
        encoder.cancel()
    }
}

package com.localingo.ai.framework

// SavedRun.kt
//
// What this file does: it reads a run that was saved (Run.toJson) back as a plain, read-only value, so a screen can
// draw it without making a live run. It also reads a check-in saved by the first version of the app (different JSON:
// the learner's words as one text, and the steps called llm1 to llm4). Such an old record is only ever read: it counts
// as finished (it is never resumed), it keeps its words and the results that can still be read, and it has no
// rejections. Nothing here changes a run or a file.
//
// How it fits: the Diary, Today, My data and the practice list read saved check-ins with SavedRun.fromJson. A SavedRun
// is a RunView, like the live Run, so the presenters draw both the same way. The reading itself is shared with
// RunSaving.kt (readSavedRun).

/**
 * A saved run, read back. [state] is where it was when it was saved. [legacy] is true for a check-in of the first
 * version of the app. [steppedIn] is true when the learner stepped in during the run (rejected a result, ran a step
 * again or went back).
 */
class SavedRun private constructor(
    override val id: String,
    override val workflow: Workflow,
    override val input: UserInput,
    override val state: RunState,
    private val results: Map<StepData, StepResult>,
    private val rejected: Map<StepId, List<Rejection<StepResult>>>,
    val legacy: Boolean,
    val steppedIn: Boolean,
    override val followUps: List<FollowUp>,
) : RunView {

    override val situation: ContextIssue?
        get() {
            val result = results[StepData.SITUATION]
            if (result is StepResult.Situation) {
                return result.issue
            }
            return null
        }

    override val conversation: Conversation?
        get() {
            val result = results[StepData.CONVERSATION]
            if (result is StepResult.Talk) {
                return result.conversation
            }
            return null
        }

    override val translation: Translation?
        get() {
            val result = results[StepData.TRANSLATION]
            if (result is StepResult.Translated) {
                return result.translation
            }
            return null
        }

    override val phrases: PhraseSet?
        get() {
            val result = results[StepData.PHRASES]
            if (result is StepResult.Phrases) {
                return result.set
            }
            return null
        }

    override fun rejections(step: StepId): List<Rejection<StepResult>> {
        val list = rejected[step]
        if (list == null) {
            return emptyList()
        }
        return list
    }

    /** True when AiReadWrite.resume may continue the run: it was saved by this version and has steps left. */
    val resumable: Boolean
        get() {
            return !legacy && state !is RunState.Done
        }

    companion object {
        /**
         * Reads the saved run [json] (what Run.toJson wrote, as a JSON object, or a check-in of the first version).
         * Throws JsonException, naming the field, for a record that cannot be read.
         */
        fun fromJson(json: JsonObject): SavedRun {
            // The first version had no "workflow" key: it saved "flow", and the learner's words as "input", a text.
            if (!json.containsKey("workflow")) {
                return readFirstVersion(json)
            }
            val parts = readSavedRun(json)
            return SavedRun(
                id = parts.id,
                workflow = parts.workflow,
                input = parts.input,
                state = stateOf(parts),
                results = parts.results,
                rejected = parts.rejections,
                legacy = false,
                steppedIn = parts.steppedIn,
                followUps = parts.followUps,
            )
        }

        /** Reads a saved run from its JSON [text] (see the version that takes a JSON object). */
        fun fromJson(text: String): SavedRun {
            return fromJson(Json.parseObject(text))
        }

        // The state a saved position stands for, as a live run would show it. A step that was working shows as
        // working: it runs again when the run is resumed. Throws JsonException for a step that is not in the workflow.
        private fun stateOf(parts: SavedParts): RunState {
            val position = parts.position
            val state = position.getString("state")
            if (state == "done") {
                return RunState.Done(outputsOf(parts.results), null)
            }
            val stepKey = position.getString("step")
            var step: StepId? = null
            for (workflowStep in parts.workflow.steps) {
                if (workflowStep.step.key == stepKey) {
                    step = workflowStep.step
                    break
                }
            }
            if (step == null) {
                throw JsonException("\"position.step\": $stepKey is not a step of the workflow")
            }
            val definition = stepDefinition(step)
            val result = parts.results[definition.makes]
            if (state == "working") {
                return RunState.Working(step, "", 0L)
            }
            if (state == "waiting") {
                if (parts.pending != null) {
                    return RunState.Waiting(step, parts.pending, false, "")
                }
                // A result that waited but was not saved (the profile update's) runs again.
                if (result == null) {
                    return RunState.Working(step, "", 0L)
                }
                return RunState.Waiting(step, result, definition.takesRejections, result.safetyNote)
            }
            if (state == "failed") {
                val problem = position.getObject("problem")
                val kind = problemKindFromName(problem.getString("kind"))
                return RunState.Failed(step, Problem(kind, problem.getString("message")), true)
            }
            if (state == "stopped") {
                return RunState.Stopped(step)
            }
            throw JsonException("\"position.state\" must be working, waiting, failed, stopped or done, found \"$state\"")
        }

        // What a finished run made, from its results (the profile is not saved).
        private fun outputsOf(results: Map<StepData, StepResult>): RunOutputs {
            var situation: ContextIssue? = null
            val situationResult = results[StepData.SITUATION]
            if (situationResult is StepResult.Situation) {
                situation = situationResult.issue
            }
            var conversation: Conversation? = null
            val conversationResult = results[StepData.CONVERSATION]
            if (conversationResult is StepResult.Talk) {
                conversation = conversationResult.conversation
            }
            var translation: Translation? = null
            val translationResult = results[StepData.TRANSLATION]
            if (translationResult is StepResult.Translated) {
                translation = translationResult.translation
            }
            var phrases: PhraseSet? = null
            val phrasesResult = results[StepData.PHRASES]
            if (phrasesResult is StepResult.Phrases) {
                phrases = phrasesResult.set
            }
            return RunOutputs(situation, conversation, translation, phrases, null)
        }

        // A check-in of the first version: always finished, with the results that can still be read. A result that
        // cannot be read is left out on purpose (the entry still shows the learner's words).
        private fun readFirstVersion(json: JsonObject): SavedRun {
            val results = LinkedHashMap<StepData, StepResult>()
            val savedResults = json.getObject("results")
            for (entry in RESULT_KEYS.entries) {
                // The first version had no phrase sets.
                if (entry.key == StepData.PHRASES) {
                    continue
                }
                val resultJson = savedResults.getObjectOrNull(entry.value)
                if (resultJson == null) {
                    continue
                }
                try {
                    results[entry.key] = resultFromJson(entry.key, resultJson, "results.${entry.value}")
                } catch (problem: JsonException) {
                    // Left out on purpose: see above.
                }
            }
            val words: UserInput.Words
            try {
                words = UserInput.Words(json.getString("input"))
            } catch (problem: IllegalArgumentException) {
                throw JsonException("\"input\": ${problem.message}")
            }
            var steppedIn = false
            if (json["stepped_in"] == true) {
                steppedIn = true
            }
            return SavedRun(
                id = json.getString("id"),
                workflow = CHECK_IN,
                input = words,
                state = RunState.Done(outputsOf(results), null),
                results = results,
                rejected = emptyMap(),
                legacy = true,
                steppedIn = steppedIn,
                followUps = emptyList(),
            )
        }
    }
}

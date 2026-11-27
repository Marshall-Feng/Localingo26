package com.localingo.ai.framework

// RunSaving.kt
//
// What this file does: it writes a run as JSON at any state (runToJson), reads that JSON back (readSavedRun), and makes
// a live run again from it (resumeRun). A run that was Working resumes as "run this step again"; a result that waits
// resumes waiting; a failure and a stop resume as they were; a run that is Done resumes Done (without the new profile:
// the app saved that when it got Done). The new profile of a profile update that waits is not saved, so that step runs
// again. A key or any other secret is never in the JSON.
//
// How it fits: the app saves a run with Run.toJson (for example when the learner leaves the screen or the phone
// restarts) and gives the JSON back with the learner's profile to AiReadWrite.resume, which calls resumeRun. SavedRun.kt
// reads the same JSON with readSavedRun to show a saved check-in without making a live run.

/**
 * The JSON key of each saved result, by the data it is. The profile update's result is not saved. A check-in saved by
 * the first version of the app used the same keys, which is why SavedRun.kt reads them too.
 */
internal val RESULT_KEYS: Map<StepData, String> = linkedMapOf(
    StepData.SITUATION to "situation",
    StepData.CONVERSATION to "conversation",
    StepData.TRANSLATION to "translation",
    StepData.PHRASES to "phrases",
)

// A result as JSON, or null for a result that is not saved: the profile change, and a waiting question (which is saved
// on its own, under "question", because it is not a result).
private fun resultToJson(result: StepResult): JsonObject? {
    if (result is StepResult.Situation) {
        return result.issue.toJson()
    }
    if (result is StepResult.Talk) {
        return result.conversation.toJson()
    }
    if (result is StepResult.Translated) {
        return result.translation.toJson()
    }
    if (result is StepResult.Phrases) {
        return result.set.toJson()
    }
    return null
}

/**
 * The result that is the data [data], read back from [json]. Throws JsonException, with [where] (for example
 * "results.translation") put in front of the message, when it cannot be read.
 */
internal fun resultFromJson(data: StepData, json: JsonObject, where: String): StepResult {
    try {
        if (data == StepData.SITUATION) {
            return StepResult.Situation(ContextIssue.fromJson(json))
        }
        if (data == StepData.CONVERSATION) {
            return StepResult.Talk(Conversation.fromJson(json))
        }
        if (data == StepData.TRANSLATION) {
            return StepResult.Translated(Translation.fromJson(json))
        }
        if (data == StepData.PHRASES) {
            return StepResult.Phrases(PhraseSet.fromJson(json))
        }
        throw JsonException("$data is not saved")
    } catch (problem: JsonException) {
        throw JsonException("$where: ${problem.message}")
    }
}

/** The ProblemKind named [name] (for example "RATE_LIMIT"), or OTHER when no kind has that name. */
internal fun problemKindFromName(name: String): ProblemKind {
    for (kind in ProblemKind.entries) {
        if (kind.name == name) {
            return kind
        }
    }
    return ProblemKind.OTHER
}

/**
 * The run [run] as JSON text, at any state: its id, the workflow and who confirms each step, what it started from,
 * whether the learner stepped in, where it is, the results, the rejections and the follow-up questions. The profile is
 * not in it. Run.toJson calls this.
 */
internal fun runToJson(run: Run): String {
    synchronized(run.lock) {
        // Where the run is.
        val position: JsonObject = LinkedHashMap()
        val state = run.state
        if (state is RunState.Working) {
            position["state"] = "working"
            position["step"] = state.step.key
        } else if (state is RunState.Waiting) {
            position["state"] = "waiting"
            position["step"] = state.step.key
        } else if (state is RunState.Failed) {
            position["state"] = "failed"
            position["step"] = state.step.key
            val problem: JsonObject = LinkedHashMap()
            problem["kind"] = state.problem.kind.name
            problem["message"] = state.problem.message
            position["problem"] = problem
        } else if (state is RunState.Stopped) {
            position["state"] = "stopped"
            position["step"] = state.step.key
        } else {
            position["state"] = "done"
        }

        // The results, by their JSON key.
        val results: JsonObject = LinkedHashMap()
        for (entry in RESULT_KEYS.entries) {
            val result = run.results[entry.key]
            if (result != null) {
                val resultJson = resultToJson(result)
                if (resultJson != null) {
                    results[entry.value] = resultJson
                }
            }
        }

        // The rejections, by step key. A step with no saved rejection is left out.
        val rejections: JsonObject = LinkedHashMap()
        for (entry in run.rejectionsByStep.entries) {
            val saved = ArrayList<Any?>()
            for (rejection in entry.value) {
                val outputJson = resultToJson(rejection.output)
                if (outputJson != null) {
                    val rejectionJson: JsonObject = LinkedHashMap()
                    rejectionJson["output"] = outputJson
                    rejectionJson["reason"] = rejection.reason
                    saved.add(rejectionJson)
                }
            }
            if (saved.isNotEmpty()) {
                rejections[entry.key.key] = saved
            }
        }

        // What the run started from.
        val start: JsonObject = LinkedHashMap()
        val input = run.input
        if (input is UserInput.Words) {
            start["kind"] = "words"
            start["text"] = input.text
        } else if (input is UserInput.About) {
            start["kind"] = "focus"
            start["focus_kind"] = input.focus.kind
            start["item"] = input.focus.item
        }

        // The follow-up questions: the learner's own answers are kept with the run, never in the profile.
        val followUps = ArrayList<Any?>()
        for (followUp in run.answeredQuestions) {
            val followUpJson: JsonObject = LinkedHashMap()
            followUpJson["question"] = followUp.question
            followUpJson["answer"] = followUp.answer
            followUps.add(followUpJson)
        }
        var pendingJson: JsonObject? = null
        val pending = run.pendingQuestion
        if (pending != null) {
            pendingJson = questionToJson(pending)
        }

        // The keys in this order, as the saved runs of the app have always had them.
        val json: JsonObject = LinkedHashMap()
        json["id"] = run.id
        json["workflow"] = run.workflow.id.key
        json["starts_with"] = run.workflow.startsWith.name
        json["steps"] = run.workflow.stepsText()
        json["input"] = start
        json["stepped_in"] = run.steppedIn
        json["position"] = position
        json["results"] = results
        json["rejections"] = rejections
        json["follow_ups"] = followUps
        json["asking_ended"] = run.askingEnded
        json["question"] = pendingJson
        return Json.stringify(json)
    }
}

/**
 * What a saved run holds, read from its JSON before it is made into a live run (resumeRun) or a read-only view
 * (SavedRun): the [id], the [workflow], what it started from ([input]), whether the learner stepped in, the results by
 * data, the rejections by step, the [position] object still as it was saved, the answered follow-up questions, whether
 * asking ended, and the question that waits ([pending], or null).
 */
internal class SavedParts(
    val id: String,
    val workflow: Workflow,
    val input: UserInput,
    val steppedIn: Boolean,
    val results: Map<StepData, StepResult>,
    val rejections: Map<StepId, List<Rejection<StepResult>>>,
    val position: JsonObject,
    val followUps: List<FollowUp>,
    val askingEnded: Boolean,
    val pending: StepResult.Question?,
)

/**
 * Reads the JSON object [json] that runToJson wrote. Throws JsonException, naming the field, for anything that is
 * missing or wrong: a workflow or a step that does not exist, a result that cannot be read, a rejection for a step that
 * takes none.
 */
internal fun readSavedRun(json: JsonObject): SavedParts {
    // The workflow: its id, what it starts with, and its steps in text form.
    val workflowKey = json.getString("workflow")
    val workflowId = WorkflowId.fromKey(workflowKey)
    if (workflowId == null) {
        throw JsonException("\"workflow\": $workflowKey is not a workflow")
    }
    val startsWithName = json.getString("starts_with")
    val startsWith: StepData
    try {
        // valueOf finds the StepData with this exact name, or throws IllegalArgumentException.
        startsWith = StepData.valueOf(startsWithName)
    } catch (problem: IllegalArgumentException) {
        throw JsonException("\"starts_with\": $startsWithName is not what a workflow starts from")
    }
    val workflow: Workflow
    try {
        workflow = Workflow.parse(workflowId, startsWith, json.getString("steps"))
    } catch (problem: IllegalArgumentException) {
        throw JsonException("\"steps\": ${problem.message}")
    }

    // What the run started from.
    val start = json.getObject("input")
    val input: UserInput
    try {
        val kind = start.getString("kind")
        if (kind == "words") {
            input = UserInput.Words(start.getString("text"))
        } else if (kind == "focus") {
            input = UserInput.About(Focus(start.getString("focus_kind"), start.getObject("item")))
        } else {
            throw JsonException("\"input.kind\" must be words or focus")
        }
    } catch (problem: IllegalArgumentException) {
        throw JsonException("\"input\": ${problem.message}")
    }

    val steppedIn = json["stepped_in"]
    if (steppedIn !is Boolean) {
        throw JsonException("\"stepped_in\" must be true or false")
    }

    // The results.
    val results = LinkedHashMap<StepData, StepResult>()
    val savedResults = json.getObject("results")
    for (entry in RESULT_KEYS.entries) {
        val resultJson = savedResults.getObjectOrNull(entry.value)
        if (resultJson != null) {
            results[entry.key] = resultFromJson(entry.key, resultJson, "results.${entry.value}")
        }
    }

    // The rejections: only for a step of the workflow that takes rejections.
    val savedRejections = json.getObject("rejections")
    val rejections = LinkedHashMap<StepId, List<Rejection<StepResult>>>()
    for (stepKey in savedRejections.keys) {
        val step = StepId.fromKey(stepKey)
        if (step == null || !workflow.hasStep(step) || !stepDefinition(step).takesRejections) {
            throw JsonException("\"rejections.$stepKey\": $stepKey is not a step of the workflow or takes no rejection")
        }
        val list = ArrayList<Rejection<StepResult>>()
        val items = savedRejections.getList(stepKey)
        for (index in items.indices) {
            val entry = asJsonObjectOrNull(items[index])
            if (entry == null) {
                throw JsonException("\"rejections.$stepKey[$index]\" must be an object")
            }
            val outputJson = asJsonObjectOrNull(entry["output"])
            if (outputJson == null) {
                throw JsonException("\"rejections.$stepKey[$index].output\" is missing")
            }
            val output = resultFromJson(stepDefinition(step).makes, outputJson, "rejections.$stepKey[$index].output")
            var reason: String? = null
            val savedReason = entry["reason"]
            if (savedReason is String) {
                reason = savedReason
            }
            list.add(Rejection(output, reason))
        }
        rejections[step] = list
    }

    // The follow-up questions. A run saved before they existed has none, and reads as a run that asked nothing.
    val followUps = ArrayList<FollowUp>()
    val savedFollowUps = json["follow_ups"]
    if (savedFollowUps is List<*>) {
        for (index in savedFollowUps.indices) {
            val entry = savedFollowUps[index]
            if (entry !is Map<*, *>) {
                throw JsonException("\"follow_ups[$index]\" must be an object")
            }
            val question = entry["question"]
            if (question !is String) {
                throw JsonException("\"follow_ups[$index].question\" is missing")
            }
            val answer = entry["answer"]
            if (answer !is String) {
                throw JsonException("\"follow_ups[$index].answer\" is missing")
            }
            followUps.add(FollowUp(question, answer))
        }
    }
    var askingEnded = false
    if (json["asking_ended"] == true) {
        askingEnded = true
    }
    var pending: StepResult.Question? = null
    val pendingJson = json.getObjectOrNull("question")
    if (pendingJson != null) {
        pending = questionFromJson(pendingJson)
    }

    return SavedParts(
        id = json.getString("id"),
        workflow = workflow,
        input = input,
        steppedIn = steppedIn,
        results = results,
        rejections = rejections,
        position = json.getObject("position"),
        followUps = followUps,
        askingEnded = askingEnded,
        pending = pending,
    )
}

/**
 * Makes a live run again from the JSON [text] that runToJson wrote, with the learner's [profile] as it is now, and puts
 * it where it was. [environment], [worker], [deliver] and [listener] are those of a new run (see Run). Throws
 * JsonException, naming the field, for anything that is missing or wrong: a workflow or a step that does not exist, a
 * position that is not in the workflow, a result that is missing for a step that was reached, a rejection for a step
 * that takes none.
 */
internal fun resumeRun(
    text: String,
    profile: Profile,
    environment: RunEnvironment,
    worker: Worker,
    deliver: (Runnable) -> Unit,
    listener: (RunState) -> Unit,
): Run {
    val parts = readSavedRun(Json.parseObject(text))
    val run = Run(parts.id, parts.workflow, parts.input, profile, environment, worker, deliver, listener)
    run.steppedIn = parts.steppedIn
    run.answeredQuestions.addAll(parts.followUps)
    run.askingEnded = parts.askingEnded
    run.pendingQuestion = parts.pending
    run.results.putAll(parts.results)
    for (entry in parts.rejections.entries) {
        run.rejectionsByStep[entry.key] = ArrayList(entry.value)
    }
    restorePosition(run, parts.position)
    return run
}

// Puts [run] where it was: the saved [position] names the state and the step.
private fun restorePosition(run: Run, position: JsonObject) {
    val steps = run.workflow.steps
    val state = position.getString("state")

    // A finished run: every step but the profile update must have its result.
    if (state == "done") {
        for (workflowStep in steps) {
            val makes = stepDefinition(workflowStep.step).makes
            if (makes != StepData.PROFILE && !run.results.containsKey(makes)) {
                throw JsonException("\"position\": the run is done but step ${workflowStep.step.key} has no result")
            }
        }
        synchronized(run.lock) {
            run.stepIndex = steps.size
            run.publish(run.doneState())
        }
        return
    }

    // Find the step the run was at.
    val stepKey = position.getString("step")
    var at = -1
    for (index in steps.indices) {
        if (steps[index].step.key == stepKey) {
            at = index
            break
        }
    }
    if (at < 0) {
        throw JsonException("\"position.step\": $stepKey is not a step of the workflow")
    }
    val definition = stepDefinition(steps[at].step)
    val pending = run.pendingQuestion
    // A question that waits belongs to the understand step, waiting.
    if (pending != null && (state != "waiting" || definition.id != StepId.UNDERSTAND)) {
        throw JsonException("\"question\": a question waits only at the understand step, waiting")
    }
    // Every step before this one has made its result (the profile update's is not saved).
    for (index in 0 until at) {
        val earlier = steps[index]
        val makes = stepDefinition(earlier.step).makes
        if (makes != StepData.PROFILE && !run.results.containsKey(makes)) {
            throw JsonException("\"position\": step $stepKey is reached but ${earlier.step.key} has no result")
        }
    }

    val result = run.results[definition.makes]
    synchronized(run.lock) {
        if (state == "working") {
            // A step that was running runs again.
            run.startStep(at)
        } else if (state == "waiting") {
            if (pending != null) {
                run.stepIndex = at
                run.publish(RunState.Waiting(definition.id, pending, false, ""))
            } else if (result == null) {
                // A result that waited but was not saved (the profile update's): the step runs again.
                run.startStep(at)
            } else {
                run.stepIndex = at
                run.publish(RunState.Waiting(definition.id, result, definition.takesRejections, result.safetyNote))
            }
        } else if (state == "failed") {
            val problem = position.getObject("problem")
            val kind = problemKindFromName(problem.getString("kind"))
            run.stepIndex = at
            val restored = Problem(kind, problem.getString("message"))
            // A step no model could write offers its ready content again after a restart.
            run.publish(RunState.Failed(definition.id, restored, true, run.readyFor(definition.id, restored)))
        } else if (state == "stopped") {
            run.stepIndex = at
            run.publish(RunState.Stopped(definition.id))
        } else {
            throw JsonException(
                "\"position.state\" must be working, waiting, failed, stopped or done, found \"$state\"")
        }
    }
}

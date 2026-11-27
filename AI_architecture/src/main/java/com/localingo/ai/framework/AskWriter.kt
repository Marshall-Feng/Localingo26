package com.localingo.ai.framework

// AskWriter.kt
//
// What this file does: it does the work that every writing step shares. askWriter builds the system prompt and the
// user message, calls the writer, finds the JSON object in the reply, puts right what is only slightly wrong, tries
// again (up to three tries in all, each saying what was wrong) when the reply cannot be used, asks again for a reply
// that equals one the learner turned down, asks once more for a reply that repeats the learner's harmful words (the
// safety guard, HarmfulWords.kt) or breaks a rule the code can check (the conversation's language, DraftLanguage.kt),
// and stops at once when the learner stops the step. Every try is reported to the run's CallLog.
//
// How it fits: the steps (UnderstandStep.kt, ConversationStep.kt, TranslateStep.kt, ProfileUpdateStep.kt,
// PhraseSetStep.kt) only say WHAT to ask for, as a WriterRequest; they call askWriter to do it. RunOneStep.kt makes the
// PreparedWriter a step uses. The writer itself is reached only through the Writer interface (the writers part).

import com.localingo.ai.llm.Writer

/**
 * A writer made ready for one step, with everything the step needs from around it:
 * - [prompts]: the prompt files.
 * - [writer]: the model that writes (an online provider, the model on the phone or the Demo).
 * - [setup]: the prompt file and temperature, read once when the step started and kept to its end (a change made
 *   meanwhile applies from the next step).
 * - [modelName] and [workflowKey]: they only label the records, so every result says what made it.
 * - [log]: where each try and each repair is reported.
 * - [waitOutRateLimit]: asked when a call met a rate limit. It gives true after waiting, and the same call is then
 *   made again; false passes the rate limit on as a failure (RateLimitWait.kt).
 * - [isStopped]: true once the learner stopped the run. It is read before each try and after each call.
 */
class PreparedWriter(
    val prompts: PromptFolder,
    val writer: Writer,
    val setup: StepSetup,
    val modelName: String,
    val workflowKey: String,
    val log: CallLog,
    val waitOutRateLimit: (RateLimitException) -> Boolean,
    val isStopped: () -> Boolean,
)

/**
 * What one writing step asks for:
 * - [step]: the step's definition.
 * - [sections]: the "## " parts of the user message, before the reply template.
 * - [template]: the expected reply as JSON, with every key present and blank values.
 * - [defaults]: keys that may be missing from a reply, with the value to use then.
 * - [rejected]: results the learner turned down; a reply equal to one of them is asked for again.
 * - [fallback]: gives the result when no try works; null means the step fails instead.
 * - [readReply]: turns the reply's JSON object into the result. It may add repairs to the list it is given, and it
 *   throws JsonException when the reply cannot be used.
 * - [ruleCheck]: checks a rule of the prompt that a usable result can still break (for the conversation: the
 *   learner's own language). It gives the problem, or null when the rule is kept. A result that breaks the rule is
 *   asked for once more; null means the step has no such rule.
 * - [safetyGuard]: the safety guard (HarmfulWords.kt): a reply that repeats the learner's harmful words is asked for
 *   once more; a second one that still does goes on with a reminder in its safety note. null means the step has
 *   nothing to guard.
 * T is the kind of result the step makes.
 */
internal class WriterRequest<T>(
    val step: StepDefinition,
    val sections: List<MessageSection>,
    val template: JsonObject,
    val defaults: List<DefaultValue>,
    val rejected: List<T>,
    val fallback: (() -> T)?,
    val readReply: (JsonObject, MutableList<String>) -> T,
    val ruleCheck: ((T) -> String?)?,
    val safetyGuard: HarmfulWordsGuard?,
)

/**
 * Runs one writing step: asks [writer] for [request], for the learner of [profile], and gives back the result.
 *
 * The reply is read like this: the JSON object is cut out of it, each missing key of the defaults is filled in (and
 * reported), then readReply makes the result. A reply that cannot be used gets up to MAX_ATTEMPTS tries in all, each
 * one stating the problem of the try before. When every try fails, the fallback gives the result (and a fatal Repair is
 * reported), or without a fallback a ModelException (kind BAD_REPLY) is thrown with the last raw reply.
 *
 * The safety guard (safetyGuard) checks once: a reply that repeats the learner's harmful words is asked for once more,
 * with a note that says why. A reply that still repeats them goes on, with the guard's reminder added to its safety
 * note, so the learner reads it and confirms it; the guard never makes a step fail.
 *
 * A usable result that breaks the step's rule (ruleCheck) is asked for once more, saying what was wrong. A result that
 * breaks it again is used anyway, and that is reported as a repair: the learner still sees it and can turn it down. If
 * no later try gives a usable reply, the result that broke the rule is used, so the rule never makes a step fail.
 *
 * A writer that itself fails (a ModelException from write) is not tried again: the problem is passed on. The one
 * exception is a rate limit that the run waits out: then the same call is made again, with the same try number. A stop
 * ends the step with StoppedException: no new try, no fallback, no repairs. The repairs of the try that worked are
 * reported.
 */
internal fun <T> askWriter(writer: PreparedWriter, request: WriterRequest<T>, profile: Profile): T {
    val stepKey = request.step.id.key
    val system = writer.prompts.system(writer.setup.promptFile)
    val userMessage = buildUserMessage(writer.prompts, request.sections, request.template, profile)
    var lastReply: String? = null
    var lastProblem = ""
    // What the next try adds at the end of the user message: what was wrong with the reply before.
    var retryNote = ""
    // The result that broke the step's rule and its problem and repairs, kept after the one more try was asked for.
    // The list holds at most one result: it is a list only because the result itself is never null.
    val ruleBreakingResults = ArrayList<T>()
    var ruleBreakingProblem = ""
    var ruleBreakingRepairs: List<String> = emptyList()
    // True once the safety guard asked for one more try: it never asks twice.
    var askedAgainForSafety = false

    for (attempt in 1..MAX_ATTEMPTS) {
        // A stop between two tries ends the step before the next call is sent. Nothing was sent, so nothing is
        // reported.
        if (writer.isStopped()) {
            throw StoppedException()
        }
        var message = userMessage
        if (attempt > 1) {
            message = "$userMessage\n\n$retryNote"
        }

        // Make the call. The loop makes it again only after a rate limit that was waited out: the try keeps its
        // number, and the refused call is in the log as a try that failed.
        var startedNanos = System.nanoTime()
        var reply = ""
        var callFinished = false
        while (!callFinished) {
            startedNanos = System.nanoTime()
            try {
                reply = writer.writer.write(system, message, writer.setup.temperature)
                callFinished = true
            } catch (failure: Exception) {
                // A stop ends the call with some failure of the connection, and that failure can be of any kind.
                // Whatever it looked like, the step was stopped: it is never tried again and has no fallback.
                val stopped = failure is StoppedException || writer.isStopped()
                // Without a stop, only the writer's own failures (server down, key refused, ...) are handled here:
                // making the same call again would not help, so it is reported and passed on. Anything else is a bug
                // and is passed on as it is.
                if (!stopped && failure !is ModelException) {
                    throw failure
                }
                var error: String? = "stopped"
                if (!stopped) {
                    error = failure.message
                }
                reportCall(writer, stepKey, attempt, system, message, null, error, startedNanos)
                // A rate limit that the run waits out is the one failure worth the same call again.
                if (!stopped && failure is RateLimitException) {
                    val waited = writer.waitOutRateLimit(failure)
                    if (waited) {
                        continue
                    }
                }
                if (stopped && failure !is StoppedException) {
                    throw StoppedException()
                }
                throw failure
            }
        }

        // A stop that came while the call was finishing: the learner asked to stop, so the reply is not used.
        if (writer.isStopped()) {
            reportCall(writer, stepKey, attempt, system, message, reply, "stopped", startedNanos)
            throw StoppedException()
        }

        // What the code puts right in this reply. Only a reply that is used reports its repairs.
        val repairs = ArrayList<String>()
        try {
            val replyJson = extractJsonObject(reply)
            fillDefaults(replyJson, request.defaults, repairs)

            // The safety guard checks once (HarmfulWords.kt). A reply that repeats the learner's harmful words is asked
            // for once more, saying why. A reply that still repeats them goes on with a reminder in its safety note,
            // so it waits for the learner; that is reported as a repair.
            val guard = request.safetyGuard
            if (guard != null) {
                val safetyProblem = guard.problemOf(replyJson)
                if (safetyProblem != null && !askedAgainForSafety && attempt < MAX_ATTEMPTS) {
                    askedAgainForSafety = true
                    reportCall(writer, stepKey, attempt, system, message, reply, safetyProblem, startedNanos)
                    lastReply = reply
                    lastProblem = safetyProblem
                    retryNote = harmfulWordsNote(safetyProblem)
                    continue
                }
                if (safetyProblem != null) {
                    guard.addReminder(replyJson)
                    repairs.add("$safetyProblem after one more try, so it goes on with a safety reminder")
                }
            }
            val result = request.readReply(replyJson, repairs)
            // The number of the rejected attempt this reply repeats (counted from 1), or 0 when it repeats none.
            val repeatedAttempt = request.rejected.indexOf(result) + 1
            if (repeatedAttempt > 0 && attempt < MAX_ATTEMPTS) {
                // Ask again, saying which rejected attempt the reply repeated.
                lastProblem = "the reply is the same as rejected attempt $repeatedAttempt"
                reportCall(writer, stepKey, attempt, system, message, reply, lastProblem, startedNanos)
                lastReply = reply
                retryNote = repeatNote(repeatedAttempt)
                continue
            }
            if (repeatedAttempt > 0) {
                // The last try repeated it too: it is shown anyway, and that is reported as a repair.
                repairs.add("the reply repeated rejected attempt $repeatedAttempt on all $MAX_ATTEMPTS tries, " +
                    "so it is shown again")
            }

            // Check the step's rule. A result that breaks it is asked for once more, saying what was wrong, and kept
            // in case the next tries give no usable reply.
            var ruleProblem: String? = null
            val ruleCheck = request.ruleCheck
            if (ruleCheck != null) {
                ruleProblem = ruleCheck(result)
            }
            if (ruleProblem != null && ruleBreakingResults.isEmpty() && attempt < MAX_ATTEMPTS) {
                reportCall(writer, stepKey, attempt, system, message, reply, ruleProblem, startedNanos)
                ruleBreakingResults.add(result)
                ruleBreakingProblem = ruleProblem
                ruleBreakingRepairs = repairs
                lastReply = reply
                lastProblem = ruleProblem
                retryNote = ruleNote(ruleProblem)
                continue
            }
            if (ruleProblem != null) {
                // It broke the rule after the one more try too (or on the last try): it is used anyway.
                repairs.add("$ruleProblem, even after one more try, so the reply is used as it is")
            }
            reportCall(writer, stepKey, attempt, system, message, reply, null, startedNanos)
            for (repairText in repairs) {
                writer.log.repair(Repair(stepKey, repairText))
            }
            return result
        } catch (problem: JsonException) {
            // The reply could not be used. Remember why, so the next try's note can say so.
            reportCall(writer, stepKey, attempt, system, message, reply, problem.message, startedNanos)
            lastReply = reply
            var problemText = problem.message
            if (problemText == null) {
                problemText = "invalid reply"
            }
            lastProblem = problemText
            retryNote = badReplyNote(lastProblem)
        }
    }

    // No later try gave a usable reply, but an earlier one only broke the step's rule: it is better than none, so it is
    // used, with its repairs and a repair that says why.
    if (ruleBreakingResults.isNotEmpty()) {
        writer.log.repair(Repair(stepKey, "$ruleBreakingProblem, and no later try gave a usable reply " +
            "($lastProblem), so that reply is used as it is"))
        for (repairText in ruleBreakingRepairs) {
            writer.log.repair(Repair(stepKey, repairText))
        }
        return ruleBreakingResults[0]
    }

    // No try gave a usable reply.
    val fallback = request.fallback
    if (fallback != null) {
        writer.log.repair(Repair(stepKey,
            "no usable reply after $MAX_ATTEMPTS tries ($lastProblem), so this step was skipped", true))
        return fallback()
    }
    throw ModelException(
        "the $stepKey step got no usable reply, even after ${MAX_ATTEMPTS - 1} retries: $lastProblem",
        lastReply, ProblemKind.BAD_REPLY,
    )
}

// Reports one try to the log of [writer]: what was sent ([system], [message]), what came back ([reply], null when the
// call failed), why it failed ([error], null when it worked), and how long it took since [startedNanos]. A nanosecond
// is a billionth of a second, so dividing by 1,000,000 gives milliseconds.
private fun reportCall(
    writer: PreparedWriter,
    stepKey: String,
    attempt: Int,
    system: String,
    message: String,
    reply: String?,
    error: String?,
    startedNanos: Long,
) {
    val millis = (System.nanoTime() - startedNanos) / 1_000_000
    val record = CallRecord(
        step = stepKey,
        attempt = attempt,
        system = system,
        user = message,
        reply = reply,
        millis = millis,
        error = error,
        model = writer.modelName,
        temperature = writer.setup.temperature,
        promptFile = writer.setup.promptFile,
        kind = "writer",
        workflow = writer.workflowKey,
    )
    writer.log.call(record)
}

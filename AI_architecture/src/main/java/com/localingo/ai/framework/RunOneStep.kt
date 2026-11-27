package com.localingo.ai.framework

// RunOneStep.kt
//
// What this file does: it runs ONE step of a run, on the worker thread, and gives back what the step made. It takes a
// snapshot of what the step reads (StepInputs, taken when the step started), the model the step runs on and the step's
// surroundings (StepContext). The understanding step tries the small model first and goes on with a writer when the
// small model hands over; every other step asks a writer.
//
// How it fits: the run (Run.kt) calls runStep from its worker job and records the result (or the problem) afterwards;
// runStep itself touches no state of the run. It calls the step functions (UnderstandStep.kt, ConversationStep.kt,
// TranslateStep.kt, ProfileUpdateStep.kt, PhraseSetStep.kt) and the small model through the Understander interface.

import com.localingo.ai.bert.UnderstandingResult
import java.time.LocalDate

/**
 * What a step reads, as it was when the step started: what the run started from ([input]), the results the steps
 * before it made (null when not made), the results the learner rejected for this step, what the understanding step
 * is told about follow-up questions (null when the workflow asks none), and whether the safety guard has fired already
 * in this run ([guardFired]; then it guards no more, HarmfulWords.kt).
 */
internal class StepInputs(
    val input: UserInput,
    val situation: ContextIssue?,
    val conversation: Conversation?,
    val translation: Translation?,
    val rejections: List<Rejection<StepResult>>,
    val followUps: FollowUps?,
    val guardFired: Boolean,
)

/**
 * The surroundings of a step: the prompt files, the learner's full [profile], where to report ([log]), the run's id
 * ([runId], which becomes the session's id in the profile), the workflow's key (for the records), the day, how to know
 * that the run was stopped meanwhile ([isStopped]), what to do when a call meets a rate limit ([waitOutRateLimit]), and
 * and the safety guard's reminder in the learner's language ([safetyReminder], HarmfulWords.kt).
 */
internal class StepContext(
    val prompts: PromptFolder,
    val profile: Profile,
    val log: CallLog,
    val runId: String,
    val workflowKey: String,
    val today: LocalDate,
    val isStopped: () -> Boolean,
    val waitOutRateLimit: (RateLimitException) -> Boolean,
    val safetyReminder: String,
)

/**
 * Runs [step] on [model] with [setup], reading [inputs], and gives back its result. Throws ModelException for a problem
 * the learner can understand (the run shows it), and StoppedException when the run was stopped meanwhile (the run
 * shows nothing: it has already moved on).
 */
internal fun runStep(
    context: StepContext,
    model: StepModel,
    step: StepId,
    setup: StepSetup,
    inputs: StepInputs,
): StepResult {
    val profile = context.profile
    if (step == StepId.UNDERSTAND) {
        return runUnderstand(context, model, setup, inputs)
    }
    // Every other step writes, so it gets a PreparedWriter. Asking for model.writer opens the writer the first time. The
    // profile update does not wait for a busy free model: without its writer the session is recorded anyway
    // (ProfileUpdateStep.kt), so the learner's practice is saved at once.
    val writer = prepareWriter(context, model, setup, step != StepId.PROFILE_UPDATE)
    if (step == StepId.CONVERSATION) {
        val situation = needed(inputs.situation, "situation")
        val rejections = ArrayList<Rejection<Conversation>>()
        for (rejection in inputs.rejections) {
            // A run keeps the rejections of a step only from results of the kind that step makes, so this conversion
            // is safe.
            val conversation = (rejection.output as StepResult.Talk).conversation
            rejections.add(Rejection(conversation, rejection.reason))
        }
        return StepResult.Talk(writeConversation(writer, situation, profile, rejections, guardFor(inputs, context)))
    }
    if (step == StepId.TRANSLATE) {
        val conversation = needed(inputs.conversation, "conversation")
        return StepResult.Translated(writeTranslation(writer, conversation, profile, guardFor(inputs, context)))
    }
    if (step == StepId.PROFILE_UPDATE) {
        val situation = needed(inputs.situation, "situation")
        val conversation = needed(inputs.conversation, "conversation")
        val translation = needed(inputs.translation, "translation")
        val update = updateProfile(writer, profile, situation, conversation, translation, context.today, context.runId)
        return StepResult.ProfileChange(update)
    }
    // The only step left is the phrase set.
    val start = inputs.input
    if (start !is UserInput.About) {
        throw IllegalStateException("a phrase set needs a focus")
    }
    val rejections = ArrayList<Rejection<PhraseSet>>()
    for (rejection in inputs.rejections) {
        val set = (rejection.output as StepResult.Phrases).set
        rejections.add(Rejection(set, rejection.reason))
    }
    return StepResult.Phrases(writePhraseSet(writer, start.focus, profile, rejections))
}

// The writer of [model], made ready for a step with [setup] in [context]. With [waitsForRateLimit] false, a rate limit
// is not waited out: the call fails at once with it.
private fun prepareWriter(
    context: StepContext,
    model: StepModel,
    setup: StepSetup,
    waitsForRateLimit: Boolean,
): PreparedWriter {
    var waitOutRateLimit = context.waitOutRateLimit
    if (!waitsForRateLimit) {
        waitOutRateLimit = { rateLimit -> false }
    }
    return PreparedWriter(
        prompts = context.prompts,
        writer = model.writer,
        setup = setup,
        modelName = model.writerName,
        workflowKey = context.workflowKey,
        log = context.log,
        waitOutRateLimit = waitOutRateLimit,
        isStopped = context.isStopped,
    )
}

/**
 * The profile update without a writer (no writer is set, or it cannot be opened): the session is recorded from the
 * approved results in [inputs], for the learner's [profile], with [reason] reported to [log]. [today] and [runId] date
 * and name the session. Gives back the step's result. Throws IllegalStateException when the run lacks a result, which
 * only a mistake in the code can cause.
 */
internal fun profileUpdateWithoutWriter(
    profile: Profile,
    inputs: StepInputs,
    today: LocalDate,
    runId: String,
    log: CallLog,
    reason: String,
): StepResult {
    val situation = needed(inputs.situation, "situation")
    val conversation = needed(inputs.conversation, "conversation")
    val translation = needed(inputs.translation, "translation")
    val update = recordSessionWithoutWriter(profile, situation, conversation, translation, today, runId, log, reason)
    return StepResult.ProfileChange(update)
}

// The safety guard of a step that reads [inputs] in [context] (HarmfulWords.kt), or null when there is nothing to guard
// or the guard has fired already in this run.
private fun guardFor(inputs: StepInputs, context: StepContext): HarmfulWordsGuard? {
    return harmfulWordsGuard(learnerTextOf(inputs), context.safetyReminder, inputs.guardFired)
}

/**
 * Everything the learner typed that a step's reply must not repeat harmful words of (the safety guard,
 * HarmfulWords.kt): the words the run started from, the answers to follow-up questions and the reasons given for
 * rejections, one per line. A phrase set starts from a place, not from words, so it may have none.
 */
internal fun learnerTextOf(inputs: StepInputs): String {
    val text = StringBuilder()
    val start = inputs.input
    if (start is UserInput.Words) {
        text.append(start.text).append('\n')
    }
    val followUps = inputs.followUps
    if (followUps != null) {
        for (followUp in followUps.asked) {
            text.append(followUp.answer).append('\n')
        }
    }
    for (rejection in inputs.rejections) {
        val reason = rejection.reason
        if (reason != null) {
            text.append(reason).append('\n')
        }
    }
    return text.toString()
}

// [value] when it is there. Throws IllegalStateException, naming the result [name], when the run lacks it (which
// only a mistake in the code can cause: the workflow checks that every step's input is made before it).
private fun <T> needed(value: T?, name: String): T {
    if (value == null) {
        throw IllegalStateException("a step needs the $name, which the run lacks")
    }
    return value
}

// The understanding step: the small model first, when the step runs on one; after a handover (or with no small model)
// a writer goes on. A handover is reported as a try with the error "handed over to the next model: <reason>". Only the
// writer asks a follow-up question (the small model has no way to write one); after an answer the writer reads it, so
// the small model is skipped. The result is the situation, or the question with the model's best guess.
private fun runUnderstand(context: StepContext, model: StepModel, setup: StepSetup, inputs: StepInputs): StepResult {
    val start = inputs.input
    if (start !is UserInput.Words) {
        throw IllegalStateException("understanding needs the learner's words")
    }
    val words = start.text
    val rejected = ArrayList<Rejection<ContextIssue>>()
    for (rejection in inputs.rejections) {
        val issue = (rejection.output as StepResult.Situation).issue
        rejected.add(Rejection(issue, rejection.reason))
    }
    val followUps = inputs.followUps
    var asked: List<FollowUp> = emptyList()
    if (followUps != null) {
        asked = followUps.asked
    }

    val small = model.understander
    if (small != null) {
        val startedNanos = System.nanoTime()
        // After an answer the small model does not run (it reads only the first words, and the writer must read the
        // answer), so a handover is recorded at once.
        val result: UnderstandingResult
        if (asked.isNotEmpty()) {
            result = UnderstandingResult.HandOver("a question was asked, so the language model reads the answer")
        } else {
            val rejectedIssues = ArrayList<ContextIssue>()
            for (rejection in rejected) {
                rejectedIssues.add(rejection.output)
            }
            result = small.understand(words, context.profile, rejectedIssues, !model.canHandOver)
        }
        if (context.isStopped()) {
            throw StoppedException()
        }
        if (result is UnderstandingResult.Understood) {
            reportSmallModel(context, model, setup, words, result, null, startedNanos)
            // The small model gives the same answer to the same words: a repeat of a rejected answer is shown anyway,
            // and that is said once in the repairs.
            var repeatsRejected = false
            for (rejection in rejected) {
                if (rejection.output == result.value) {
                    repeatsRejected = true
                }
            }
            if (repeatsRejected) {
                context.log.repair(Repair(StepId.UNDERSTAND.key,
                    "the answer repeated a rejected attempt, so it is shown again"))
            }
            return StepResult.Situation(result.value)
        }
        if (result is UnderstandingResult.HandOver) {
            reportSmallModel(context, model, setup, words, result,
                "handed over to the next model: ${result.reason}", startedNanos)
            if (!model.canHandOver) {
                throw ModelException("the small model could not answer and no writer is set to take over", null,
                    ProblemKind.NOT_READY)
            }
        }
    }

    // A writer understands the words (the small model handed over, or the step runs on a writer).
    val writer = prepareWriter(context, model, setup, true)
    val reply = writeUnderstandingReply(writer, words, context.profile, rejected, followUps, guardFor(inputs, context))
    if (reply.followUpQuestion.isEmpty()) {
        return StepResult.Situation(reply.issue)
    }
    // checkedQuestion kept the question, so the workflow asks questions and one is left: this is question number
    // asked.size + 1, of at most asked.size + left.
    var left = 0
    if (followUps != null) {
        left = followUps.left
    }
    return StepResult.Question(reply.issue, reply.followUpQuestion, asked.size + 1, asked.size + left)
}

// Reports the small model's answer as a try of the understanding step. The small model has no prompt: the record holds
// the learner's [words] as the user message, the label scores as the reply and the labels file as the prompt file.
private fun reportSmallModel(
    context: StepContext,
    model: StepModel,
    setup: StepSetup,
    words: String,
    result: UnderstandingResult,
    error: String?,
    startedNanos: Long,
) {
    val record = CallRecord(
        step = StepId.UNDERSTAND.key,
        attempt = 1,
        system = "",
        user = words,
        reply = Json.stringify(result.scores),
        millis = (System.nanoTime() - startedNanos) / 1_000_000,
        error = error,
        model = model.name,
        temperature = setup.temperature,
        promptFile = "understanding/labels.json",
        kind = "bert",
        workflow = context.workflowKey,
    )
    context.log.call(record)
}

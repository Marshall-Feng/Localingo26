package com.localingo.ai.framework

// Run.kt
//
// What this file does: it holds one run of a workflow, as a state machine. The run is always in one state (RunState.kt).
// The app moves it on with events: confirm, reject, again, back and stop, and answer and skip for a follow-up question.
// Each event changes the state, and every new state is handed to the app.
//
// How it fits: the facade makes runs (AiReadWrite.start and resume); a presenter of the app calls the events and draws
// the states it gets through the listener it gave. The model calls run on the one worker thread (Worker.kt); RunOneStep.kt
// does the work of one step. The state is changed only while holding the run's lock, and every new state is handed to
// the app (through the app's `deliver` function, which posts it to the main thread) in the order it was entered, so a
// screen never handles a thread.
//
// The rules of the design, all kept here:
// - the learner confirms the situation and the conversation in every workflow (the workflow refuses anything else);
// - a result with a safety note always waits;
// - a step that goes on by itself waits too once the learner has stepped in (rejected a result, ran a step again or
//   went back);
// - a new result makes the later results out of date;
// - a failed or stopped step records nothing;
// - the model of a step is read when the step starts and kept to its end.

import java.util.concurrent.CopyOnWriteArrayList

/**
 * One run of [workflow] for the learner of [profile], started from [input]. [id] names the run: it is the id of the
 * session in the learner's profile, so the session can be removed later. [environment] gives the models, prompts and
 * day; [worker] runs the model calls; [deliver] hands a job to the app's main thread; [listener] hears every new state.
 * Made only by the facade ("internal constructor"). Every function may be called from any thread.
 */
class Run internal constructor(
    override val id: String,
    override val workflow: Workflow,
    override val input: UserInput,
    private val profile: Profile,
    private val environment: RunEnvironment,
    private val worker: Worker,
    private val deliver: (Runnable) -> Unit,
    private val listener: (RunState) -> Unit,
) : RunView {

    // ----- What the run keeps. "internal" lets RunSaving.kt save and restore these. -----

    /** Only one thread at a time may change the run: every change happens inside synchronized(lock). */
    internal val lock: Any = Any()

    /** The results so far, by the data each one is. */
    internal val results: LinkedHashMap<StepData, StepResult> = LinkedHashMap()

    /** The results the learner turned down, by step, oldest first. */
    internal val rejectionsByStep: LinkedHashMap<StepId, MutableList<Rejection<StepResult>>> = LinkedHashMap()

    /** True once the learner stepped in (rejected a result, ran a step again or went back). */
    internal var steppedIn: Boolean = false

    /** The follow-up questions asked and answered, in order. */
    internal val answeredQuestions: MutableList<FollowUp> = ArrayList()

    /** The follow-up question that waits for the learner, or null. */
    internal var pendingQuestion: StepResult.Question? = null

    /** True once the learner skipped a question: no more questions are asked in this run. */
    internal var askingEnded: Boolean = false

    /** The position in the workflow's steps: the index of the step in progress (the number of steps once done). */
    internal var stepIndex: Int = 0

    /**
     * A number that goes up with every change of the run. A worker job remembers the number it was made at; when the
     * number has changed meanwhile (the learner stopped, went back, ...), the job is old and its result is thrown
     * away. "@Volatile" makes a change seen at once by every thread.
     */
    @Volatile
    internal var version: Int = 0

    // The state the run is in now (null only before the run starts).
    @Volatile
    private var currentState: RunState? = null

    // The model of the step that runs, so that stop() can reach it. Null between steps.
    @Volatile
    private var runningModel: StepModel? = null

    // Every model call try and every repair so far, for the developer views. These lists may be read by one thread
    // while another adds to them ("copy on write" lists allow that).
    private val callRecords: CopyOnWriteArrayList<CallRecord> = CopyOnWriteArrayList()
    private val repairRecords: CopyOnWriteArrayList<Repair> = CopyOnWriteArrayList()

    // Where the steps report their tries and repairs: into the two lists above.
    private val log: CallLog = object : CallLog {
        override fun call(record: CallRecord) {
            callRecords.add(record)
        }

        override fun repair(repair: Repair) {
            repairRecords.add(repair)
        }
    }

    // ----- What a screen reads (RunView) -----

    /** The state the run is in now. Throws IllegalStateException before the run has started. */
    override val state: RunState
        get() {
            val current = currentState
            if (current == null) {
                throw IllegalStateException("the run has not started")
            }
            return current
        }

    // What the run has made so far. Each one is read while holding the lock, so a result that is being recorded is
    // seen whole or not at all.

    override val situation: ContextIssue?
        get() {
            synchronized(lock) {
                val result = results[StepData.SITUATION]
                if (result is StepResult.Situation) {
                    return result.issue
                }
                return null
            }
        }

    override val conversation: Conversation?
        get() {
            synchronized(lock) {
                val result = results[StepData.CONVERSATION]
                if (result is StepResult.Talk) {
                    return result.conversation
                }
                return null
            }
        }

    override val translation: Translation?
        get() {
            synchronized(lock) {
                val result = results[StepData.TRANSLATION]
                if (result is StepResult.Translated) {
                    return result.translation
                }
                return null
            }
        }

    override val phrases: PhraseSet?
        get() {
            synchronized(lock) {
                val result = results[StepData.PHRASES]
                if (result is StepResult.Phrases) {
                    return result.set
                }
                return null
            }
        }

    override val followUps: List<FollowUp>
        get() {
            synchronized(lock) {
                return ArrayList(answeredQuestions)
            }
        }

    override fun rejections(step: StepId): List<Rejection<StepResult>> {
        synchronized(lock) {
            val list = rejectionsByStep[step]
            if (list == null) {
                return emptyList()
            }
            return ArrayList(list)
        }
    }

    /** Every model call try so far, with the model, temperature, prompt file and workflow that made it. */
    fun records(): List<CallRecord> {
        return ArrayList(callRecords)
    }

    /** What the code put right by itself so far. For developer views only: never shown to the learner. */
    fun repairs(): List<Repair> {
        return ArrayList(repairRecords)
    }

    /**
     * The run as JSON text, at any state, so the app can save it and resume it later (RunSaving.kt). The profile is not
     * in it, and neither is any key.
     */
    fun toJson(): String {
        return runToJson(this)
    }

    // ----- The events -----

    /** The learner accepts the result that waits: the run goes on to the next step, or is done. */
    fun confirm() {
        synchronized(lock) {
            waitingStateFor("confirm")
            version = version + 1
            goToNextStep()
        }
    }

    /**
     * The learner rejects the result that waits, with a [reason]; null or blank means "just did not like it". The
     * rejected result goes with the step's next call, and the step runs again. Only a step the learner confirms takes a
     * rejection (the situation, the conversation, the phrase set). Throws IllegalStateException otherwise.
     */
    fun reject(reason: String?) {
        synchronized(lock) {
            val waiting = waitingStateFor("reject")
            if (!waiting.canReject) {
                throw IllegalStateException(
                    "cannot reject the result of ${waiting.step.key}: it takes no rejection (use again)")
            }
            val makes = stepDefinition(waiting.step).makes
            var list = rejectionsByStep[waiting.step]
            if (list == null) {
                list = ArrayList()
                rejectionsByStep[waiting.step] = list
            }
            var keptReason: String? = null
            if (reason != null && reason.isNotBlank()) {
                keptReason = reason
            }
            list.add(Rejection(results.getValue(makes), keptReason))
            results.remove(makes)
            steppedIn = true
            startStep(stepIndex)
        }
    }

    /**
     * Runs the step again without a rejection: the learner chose another model, asked for another translation, or the
     * step failed or was stopped. Allowed when a result waits (not a question) and after a failure or a stop; throws
     * IllegalStateException otherwise.
     */
    fun again() {
        synchronized(lock) {
            val current = state
            if (current is RunState.Waiting) {
                if (current.result is StepResult.Question) {
                    throw IllegalStateException("cannot run again: answer or skip the question first")
                }
                results.remove(stepDefinition(current.step).makes)
                steppedIn = true
            } else if (current !is RunState.Failed && current !is RunState.Stopped) {
                throw IllegalStateException("cannot run again: the run is ${current.describe()}")
            }
            startStep(stepIndex)
        }
    }

    /**
     * Goes back to the nearest earlier step that has a result, which then waits for the learner. The results of later
     * steps are kept: they are dropped only when an earlier result changes. Allowed when a result waits and after a
     * failure or a stop; throws IllegalStateException otherwise, and when no earlier step has a result.
     */
    fun back() {
        synchronized(lock) {
            val current = state
            if (current !is RunState.Waiting && current !is RunState.Failed && current !is RunState.Stopped) {
                throw IllegalStateException("cannot go back: the run is ${current.describe()}")
            }
            // Look at the earlier steps, nearest first, for one that has a result.
            var target = -1
            var index = stepIndex - 1
            while (index >= 0) {
                if (results.containsKey(stepDefinition(workflow.steps[index].step).makes)) {
                    target = index
                    break
                }
                index = index - 1
            }
            if (target < 0) {
                throw IllegalStateException(
                    "cannot go back: no earlier step has a result (the run is ${current.describe()})")
            }
            steppedIn = true
            version = version + 1
            stepIndex = target
            val definition = stepDefinition(workflow.steps[target].step)
            val result = results.getValue(definition.makes)
            publish(RunState.Waiting(definition.id, result, definition.takesRejections, result.safetyNote))
        }
    }

    /**
     * The learner answers the follow-up question that waits with [text]: the question and the answer are kept, and the
     * understanding step runs again and reads them. A blank answer is refused with IllegalArgumentException (the
     * screen offers Skip for that); no waiting question gives IllegalStateException.
     */
    fun answer(text: String) {
        synchronized(lock) {
            val question = waitingQuestionFor("answer")
            if (text.isBlank()) {
                throw IllegalArgumentException("the answer to the question is empty: answer it, or skip the question")
            }
            answeredQuestions.add(FollowUp(question.question, text.trim()))
            pendingQuestion = null
            version = version + 1
            startStep(stepIndex)
        }
    }

    /**
     * The learner skips the follow-up question that waits: its draft becomes the situation (as if the model had not
     * asked), with no model call; no more questions are asked in this run, and the situation waits to be confirmed.
     * Everything made from an older situation is out of date. No waiting question gives IllegalStateException.
     */
    fun skip() {
        synchronized(lock) {
            val question = waitingQuestionFor("skip")
            pendingQuestion = null
            askingEnded = true
            dropLaterResults()
            val situation = StepResult.Situation(question.draft)
            results[StepData.SITUATION] = situation
            version = version + 1
            val takesRejections = stepDefinition(StepId.UNDERSTAND).takesRejections
            publish(RunState.Waiting(StepId.UNDERSTAND, situation, takesRejections, situation.safetyNote))
        }
    }

    /**
     * Stops the step in progress at once: the state becomes Stopped and the model call is cancelled. Nothing is
     * recorded (a stopped profile update gives no profile). A stop when no step runs does nothing: a stop that comes as
     * the step finishes is not an error.
     */
    fun stop() {
        var model: StepModel? = null
        synchronized(lock) {
            val current = state
            if (current !is RunState.Working) {
                return
            }
            version = version + 1
            model = runningModel
            publish(RunState.Stopped(current.step))
        }
        // Outside the lock, because ending a call may take a moment on some writers.
        val modelToStop = model
        if (modelToStop != null) {
            modelToStop.stop()
        }
    }

    // ----- Moving through the steps (always called while holding the lock) -----

    /** Starts the run at the step number [at]. Called once by the facade, right after the run is made. */
    internal fun begin(at: Int) {
        synchronized(lock) {
            startStep(at)
        }
    }

    // The Waiting state, when the run waits for a result to be confirmed or rejected. Otherwise the [event] is refused
    // with IllegalStateException, naming the state.
    private fun waitingStateFor(event: String): RunState.Waiting {
        val current = state
        if (current !is RunState.Waiting) {
            throw IllegalStateException("cannot $event: the run is ${current.describe()}")
        }
        if (current.result is StepResult.Question) {
            throw IllegalStateException("cannot $event: answer or skip the question first")
        }
        return current
    }

    // The follow-up question that waits. Otherwise the [event] is refused with IllegalStateException, naming the state.
    private fun waitingQuestionFor(event: String): StepResult.Question {
        val current = state
        if (current is RunState.Waiting) {
            val result = current.result
            if (result is StepResult.Question) {
                return result
            }
        }
        throw IllegalStateException(
            "cannot $event: the run is ${current.describe()}, not waiting for a follow-up answer")
    }

    /**
     * Starts the step number [at]: reads the step's model and setup now (they are kept to the end of the step), shows
     * the Working state, and gives the model call to the worker. With no model set for the step, the step fails at once
     * with "not ready".
     */
    internal fun startStep(at: Int) {
        stepIndex = at
        val step = workflow.steps[at].step
        version = version + 1
        val myVersion = version
        val model = environment.currentModelOf(step)
        if (model == null && step == StepId.PROFILE_UPDATE) {
            // No writer for the profile update: the session is recorded by the code alone, so the practice is saved.
            val inputs = inputsFor(step)
            publish(RunState.Working(step, "", System.currentTimeMillis()))
            worker.submit(Runnable {
                saveWithoutWriter(myVersion, inputs, "no model is set for the ${step.key} step")
            })
            return
        }
        if (model == null) {
            val problem = Problem(ProblemKind.NOT_READY, "no model is set for the ${step.key} step")
            publish(RunState.Failed(step, problem, true, readyFor(step, problem)))
            return
        }
        val setup = environment.setupOf(step)
        val inputs = inputsFor(step)
        publish(RunState.Working(step, model.text, System.currentTimeMillis()))
        worker.submit(Runnable { runOnWorker(step, myVersion, model, setup, inputs) })
    }

    // Goes on after a confirmed or automatic result. A later step that already has a result (kept after going back)
    // waits for the learner again, one that has none runs, and after the last step the run is done.
    private fun goToNextStep() {
        val next = stepIndex + 1
        if (next >= workflow.steps.size) {
            stepIndex = next
            publish(doneState())
            return
        }
        val definition = stepDefinition(workflow.steps[next].step)
        val saved = results[definition.makes]
        if (saved == null) {
            startStep(next)
        } else {
            stepIndex = next
            publish(RunState.Waiting(definition.id, saved, definition.takesRejections, saved.safetyNote))
        }
    }

    // A new result makes everything made from it out of date: the results of the later steps and their rejections are
    // dropped.
    private fun dropLaterResults() {
        for (index in stepIndex + 1 until workflow.steps.size) {
            val laterStep = workflow.steps[index].step
            results.remove(stepDefinition(laterStep).makes)
            rejectionsByStep.remove(laterStep)
        }
    }

    /** Makes [next] the state and hands it to the app, in the order it was entered (the lock is held). */
    internal fun publish(next: RunState) {
        currentState = next
        deliver(Runnable { listener(next) })
    }

    /** What the step [step] reads, as it is now (see StepInputs). */
    private fun inputsFor(step: StepId): StepInputs {
        var rejections: List<Rejection<StepResult>> = emptyList()
        if (stepDefinition(step).takesRejections) {
            val list = rejectionsByStep[step]
            if (list != null) {
                rejections = ArrayList(list)
            }
        }
        return StepInputs(input, situationResult(), conversationResult(), translationResult(), rejections,
            followUpsNow(), guardFiredIn(records()))
    }

    // The results kept so far, each one of its own kind, or null when it is not there.
    private fun situationResult(): ContextIssue? {
        val result = results[StepData.SITUATION]
        if (result is StepResult.Situation) {
            return result.issue
        }
        return null
    }

    private fun conversationResult(): Conversation? {
        val result = results[StepData.CONVERSATION]
        if (result is StepResult.Talk) {
            return result.conversation
        }
        return null
    }

    private fun translationResult(): Translation? {
        val result = results[StepData.TRANSLATION]
        if (result is StepResult.Translated) {
            return result.translation
        }
        return null
    }

    // What the understanding step is told about questions now: null when the workflow asks none; otherwise the
    // questions asked and how many are left. None are left after a skip, and none after the learner rejected a
    // situation (the reason already is more information, and a question after it would go round in a loop).
    private fun followUpsNow(): FollowUps? {
        if (workflow.followUps == 0) {
            return null
        }
        val understandRejections = rejectionsByStep[StepId.UNDERSTAND]
        val rejectedASituation = understandRejections != null && understandRejections.isNotEmpty()
        var left = 0
        if (!askingEnded && !rejectedASituation) {
            left = workflow.followUps - answeredQuestions.size
            if (left < 0) {
                left = 0
            }
        }
        return FollowUps(ArrayList(answeredQuestions), left)
    }

    /** The Done state: what the run made, and what the profile update added (null when the workflow has none). */
    internal fun doneState(): RunState.Done {
        var update: ProfileUpdate? = null
        val profileResult = results[StepData.PROFILE]
        if (profileResult is StepResult.ProfileChange) {
            update = profileResult.update
        }
        var phraseSet: PhraseSet? = null
        val phrasesResult = results[StepData.PHRASES]
        if (phrasesResult is StepResult.Phrases) {
            phraseSet = phrasesResult.set
        }
        var newProfile: Profile? = null
        var additions: ProfileAdditions? = null
        if (update != null) {
            newProfile = update.profile
            additions = update.additions
        }
        val outputs = RunOutputs(situationResult(), conversationResult(), translationResult(), phraseSet, newProfile)
        return RunState.Done(outputs, additions)
    }

    // ----- The worker's side -----

    // Runs the step on the worker thread: opens the model, runs the step, and records the result or the problem.
    // [myVersion] is the run's version when the step started: when it has changed, the learner moved on and the
    // job's result is thrown away.
    private fun runOnWorker(step: StepId, myVersion: Int, modelId: ModelId, setup: StepSetup, inputs: StepInputs) {
        if (myVersion != version) {
            return
        }
        var model: StepModel? = null
        try {
            val opened = environment.open(step, modelId)
            model = opened
            if (myVersion != version) {
                return
            }
            runningModel = opened
            // One wait for the whole step: a rate limit at any of its calls is waited out at that call, once.
            val wait = RateLimitWait(
                { secondsLeft -> announceWait(myVersion, modelId, step, secondsLeft) },
                { seconds -> environment.pause(seconds) },
            )
            val context = StepContext(
                prompts = environment.prompts,
                profile = profile,
                log = log,
                runId = id,
                workflowKey = workflow.id.key,
                today = environment.today(),
                isStopped = { myVersion != version },
                waitOutRateLimit = { rateLimit -> wait.waitOut(rateLimit) },
                safetyReminder = environment.safetyReminder(profile.preferredLanguage),
            )
            val result = runStep(context, opened, step, setup, inputs)
            finishStep(myVersion, step, result)
        } catch (stopped: StoppedException) {
            // stop() has already moved the run to Stopped (or the run moved on): there is nothing to show. A model that
            // says it was stopped when the run was not (a stop flag left over from an earlier call) is a failure,
            // never a run that hangs.
            if (myVersion == version) {
                failStep(myVersion, step, Problem(ProblemKind.OTHER, "the model stopped by itself. Try again."))
            }
        } catch (problem: ModelException) {
            if (step == StepId.PROFILE_UPDATE && myVersion == version) {
                // The profile update's model could not be opened (a missing file, a refused key): the session is
                // recorded by the code alone, so the practice is saved.
                saveWithoutWriter(myVersion, inputs, "the model could not be opened (${problem.message})")
            } else {
                failStep(myVersion, step, Problem.fromException(problem))
            }
        } catch (bug: Throwable) {
            // A bug in the app is not hidden from developers (the raw text is in the problem) and never ends the run
            // silently.
            failStep(myVersion, step,
                Problem(ProblemKind.OTHER, "something went wrong inside the app. Try again.", bug.toString()))
        } finally {
            // Forget the model, unless a later step has already taken its place.
            if (runningModel === model) {
                runningModel = null
            }
        }
    }

    // Records the session without a writer (ProfileUpdateStep.kt), on the worker thread, and finishes the profile update
    // with it. [reason] says why no writer wrote. [myVersion] is as in runOnWorker.
    private fun saveWithoutWriter(myVersion: Int, inputs: StepInputs, reason: String) {
        if (myVersion != version) {
            return
        }
        try {
            val result = profileUpdateWithoutWriter(profile, inputs, environment.today(), id, log, reason)
            finishStep(myVersion, StepId.PROFILE_UPDATE, result)
        } catch (bug: Throwable) {
            failStep(myVersion, StepId.PROFILE_UPDATE,
                Problem(ProblemKind.OTHER, "something went wrong inside the app. Try again.", bug.toString()))
        }
    }

    // Tells the app that the step waits [secondsLeft] more seconds for the free tier (null: the call is made again
    // now). Gives back false when the run has moved on (the learner stopped it), so the wait ends.
    private fun announceWait(myVersion: Int, modelId: ModelId, step: StepId, secondsLeft: Int?): Boolean {
        synchronized(lock) {
            if (myVersion != version) {
                return false
            }
            // The Working state keeps the time the step started.
            var startedAt = System.currentTimeMillis()
            val current = currentState
            if (current is RunState.Working) {
                startedAt = current.startedAt
            }
            publish(RunState.Working(step, modelId.text, startedAt, secondsLeft))
            return true
        }
    }

    // A result is ready. It is recorded only if the run is still at the step that asked for it.
    private fun finishStep(myVersion: Int, step: StepId, result: StepResult) {
        synchronized(lock) {
            if (myVersion != version) {
                return
            }
            // A question is not a result: the run waits for the answer, and the later results stay as they are until
            // a situation replaces them.
            if (result is StepResult.Question) {
                pendingQuestion = result
                version = version + 1
                publish(RunState.Waiting(step, result, false, ""))
                return
            }
            val definition = stepDefinition(step)
            dropLaterResults()
            results[definition.makes] = result
            version = version + 1
            // A step set to AUTO goes on by itself, unless the learner stepped in or the result has a safety note.
            val isAuto = workflow.steps[stepIndex].confirm == WhoConfirms.AUTO
            val goesOn = isAuto && !steppedIn && result.safetyNote.isBlank()
            if (goesOn) {
                goToNextStep()
            } else {
                publish(RunState.Waiting(step, result, definition.takesRejections, result.safetyNote))
            }
        }
    }

    // A step failed. Nothing is recorded; the learner may try again.
    private fun failStep(myVersion: Int, step: StepId, problem: Problem) {
        synchronized(lock) {
            if (myVersion != version) {
                return
            }
            version = version + 1
            publish(RunState.Failed(step, problem, true, readyFor(step, problem)))
        }
    }

    // The ready content to offer with the failure [problem] of [step] (ReadyContent.kt): only for a writing step that
    // no model could write (busy, unreachable, not set, refused, or never a usable reply); null otherwise, and for the
    // profile update, which never fails that way. The joke changes with each failure of the run.
    internal fun readyFor(step: StepId, problem: Problem): ReadyContent? {
        if (step == StepId.PROFILE_UPDATE) {
            return null
        }
        val kind = problem.kind
        val noWriter = kind == ProblemKind.RATE_LIMIT || kind == ProblemKind.UNREACHABLE ||
            kind == ProblemKind.NOT_READY || kind == ProblemKind.NOT_FOUND || kind == ProblemKind.KEY_REJECTED ||
            kind == ProblemKind.BAD_REPLY
        if (!noWriter) {
            return null
        }
        return environment.readyContent(profile, situationOf(records()), id.hashCode() + version)
    }
}

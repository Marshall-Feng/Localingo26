package com.localingo.ai.testkit

// TestModules.kt
//
// What this file does: it makes the AI module the way the app does (AiReadWrite.create), but for a test: the files come
// from the project folder, the keys are kept in memory, and every step is set to the model the test names. It also
// starts a run and gives it back with a log of every state it entered (WatchedRun).
//
// How it fits: every test of a workflow starts here. The fast tests run on the Demo (scripted replies, no model); the
// model tests run on the local models of AI_models/ (ModelTests.kt). Nothing here reaches the network: the Demo needs no
// key, and the key store is empty.

import com.localingo.ai.AiReadWrite
import com.localingo.ai.framework.AiFiles
import com.localingo.ai.framework.Keys
import com.localingo.ai.framework.ModelId
import com.localingo.ai.framework.Profile
import com.localingo.ai.framework.Run
import com.localingo.ai.framework.RunState
import com.localingo.ai.framework.StepId
import com.localingo.ai.framework.UserInput
import com.localingo.ai.framework.WorkflowId
import com.localingo.ai.llm.PhoneWriterFactory
import com.localingo.ai.llm.Writer
import java.io.File
import java.nio.file.Files
import java.util.concurrent.CopyOnWriteArrayList

/** The longest a fast test waits for a run to settle. The Demo answers at once, so this is only a guard. */
const val DEMO_TIMEOUT_SECONDS: Long = 20

/** A key store in memory. The tests never hold a real key: the Demo and the local models need none. */
class MemoryKeys : Keys {
    private val keys: MutableMap<String, String> = HashMap()

    override fun get(provider: String): String? {
        synchronized(keys) {
            return keys[provider]
        }
    }

    override fun put(provider: String, key: String) {
        synchronized(keys) {
            keys[provider] = key
        }
    }

    override fun remove(provider: String) {
        synchronized(keys) {
            keys.remove(provider)
        }
    }
}

/**
 * A run and every state it entered, in order. [settle] waits until the run stops working (it waits for the learner,
 * failed, was stopped or is done) and gives back that state.
 */
class WatchedRun(val run: Run, private val states: List<RunState>) {

    /** Every state the run entered so far, oldest first. */
    val history: List<RunState>
        get() {
            return ArrayList(states)
        }

    /**
     * Waits until the run is no longer Working and gives back its state. Throws AssertionError, naming the state, when
     * that takes longer than [timeoutSeconds].
     */
    fun settle(timeoutSeconds: Long = DEMO_TIMEOUT_SECONDS): RunState {
        val deadline = System.currentTimeMillis() + timeoutSeconds * 1000
        while (true) {
            val state = run.state
            if (state !is RunState.Working) {
                return state
            }
            if (System.currentTimeMillis() > deadline) {
                throw AssertionError("the run is still ${state.describe()} after $timeoutSeconds seconds")
            }
            Thread.sleep(5)
        }
    }
}

/**
 * Waits until [condition] is true, checking every few milliseconds. Throws AssertionError when it is still false after
 * [timeoutSeconds].
 */
fun waitUntil(timeoutSeconds: Long = DEMO_TIMEOUT_SECONDS, condition: () -> Boolean) {
    val deadline = System.currentTimeMillis() + timeoutSeconds * 1000
    while (!condition()) {
        if (System.currentTimeMillis() > deadline) {
            throw AssertionError("the condition is still false after $timeoutSeconds seconds")
        }
        Thread.sleep(5)
    }
}

/** Makes the AI module for tests and starts runs on it. */
object TestModules {

    /**
     * The module with every step on the Demo. [demoFolder] holds the scripted replies (the app's Demo by default);
     * [wrapDemo] may wrap the Demo's writer, to make it slow, fail or change a reply on purpose. The models folder is a
     * new empty one, so no downloaded model is installed. [fallbackFolder] holds the ready phrases and jokes (the app's
     * by default). Close the module after the test (use { }).
     */
    fun demo(
        demoFolder: File = ProjectFiles.appDemo,
        wrapDemo: (Writer) -> Writer = { writer -> writer },
        fallbackFolder: File = ProjectFiles.appFallback,
    ): AiReadWrite {
        val emptyModels = Files.createTempDirectory("ai-models").toFile()
        emptyModels.deleteOnExit()
        val files = AiFiles(ProjectFiles.prompts, ProjectFiles.understanding, emptyModels, fallbackFolder)
        val module = AiReadWrite.create(
            files = files,
            phone = null,
            keys = MemoryKeys(),
            deliver = { job -> job.run() },
            demo = demoFolder,
            wrapDemo = wrapDemo,
        )
        // The phrase set follows the translation step, as in the app, so it is not set here.
        setModel(module, ModelId.Demo, listOf(StepId.UNDERSTAND, StepId.CONVERSATION, StepId.TRANSLATE,
            StepId.PROFILE_UPDATE))
        return module
    }

    /**
     * The module on the local models of AI_models/: [phone] opens a language model file (null: none), and the steps are
     * set by the test. The Demo's replies are given too, so a step may still run on the Demo. Close it after the test.
     */
    fun local(phone: PhoneWriterFactory?): AiReadWrite {
        val files = AiFiles(ProjectFiles.prompts, ProjectFiles.understanding, ProjectFiles.aiModels)
        return AiReadWrite.create(
            files = files,
            phone = phone,
            keys = MemoryKeys(),
            deliver = { job -> job.run() },
            demo = ProjectFiles.appDemo,
        )
    }

    /** Sets [model] for each step of [steps]. */
    fun setModel(module: AiReadWrite, model: ModelId, steps: List<StepId>) {
        for (step in steps) {
            module.setModel(step, model)
        }
    }

    /** Starts a check-in of the learner [profile] on the learner's [words]; the run's id is [id]. */
    fun checkIn(module: AiReadWrite, profile: Profile, words: String, id: String = "test-check-in"): WatchedRun {
        return start(module, WorkflowId.CHECK_IN, UserInput.Words(words), profile, id)
    }

    /** Starts a run of the workflow [workflow] on [input] and gives it back with its log of states. */
    fun start(module: AiReadWrite, workflow: WorkflowId, input: UserInput, profile: Profile, id: String): WatchedRun {
        // The listener may be called from the worker thread: a "copy on write" list can be read by the test meanwhile.
        val states = CopyOnWriteArrayList<RunState>()
        val run = module.start(workflow, input, profile, id, { state -> states.add(state) })
        return WatchedRun(run, states)
    }
}

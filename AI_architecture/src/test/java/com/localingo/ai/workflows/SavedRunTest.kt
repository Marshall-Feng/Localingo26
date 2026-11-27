package com.localingo.ai.workflows

// SavedRunTest.kt
//
// What this file does: it checks that a run survives a restart. The app saves a run as JSON in its check-in's record
// (Run.toJson) and makes it live again after the app starts (AiReadWrite.resume): a run that waited still waits with
// the same results, and a run saved while a step was working runs that step again.
//
// How it fits: each test closes the first module and resumes the run on a new one, as a restart of the app does.

import com.localingo.ai.framework.RunState
import com.localingo.ai.framework.StepId
import com.localingo.ai.testkit.HoldingWriter
import com.localingo.ai.testkit.Learners
import com.localingo.ai.testkit.TestModules
import com.localingo.ai.testkit.WatchedRun
import com.localingo.ai.testkit.waitUntil
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class SavedRunTest {

    @Test
    fun `a run saved while the conversation waits resumes at the same conversation`() {
        // Before the restart: the learner confirmed the situation, and the conversation waits.
        var saved = ""
        var conversationBefore: Any? = null
        TestModules.demo().use { module ->
            val watched = TestModules.checkIn(module, Learners.alex(), GYM_WORDS, "alex-saved")
            watched.settle()
            watched.run.confirm()
            assertIs<RunState.Waiting>(watched.settle())
            conversationBefore = watched.run.conversation
            saved = watched.run.toJson()
        }
        // The saved text holds no profile: the profile is given again when the run resumes.
        assertFalse(saved.contains("learning_preferences"))
        assertFalse(saved.contains("display_name"))

        // After the restart: the same run, at the same place, with the same results.
        TestModules.demo().use { module ->
            val states = CopyOnWriteArrayList<RunState>()
            val run = module.resume(saved, Learners.alex(), { state -> states.add(state) })
            val watched = WatchedRun(run, states)
            assertEquals("alex-saved", run.id)
            val waiting = assertIs<RunState.Waiting>(watched.settle())
            assertEquals(StepId.CONVERSATION, waiting.step)
            assertEquals(conversationBefore, run.conversation)

            // The learner goes on as if nothing had happened.
            run.confirm()
            val done = assertIs<RunState.Done>(watched.settle())
            assertNotNull(done.outputs.profile)
        }
    }

    @Test
    fun `a run saved while a step was working runs that step again after the restart`() {
        var saved = ""
        var holding: HoldingWriter? = null
        val first = TestModules.demo(wrapDemo = { demo ->
            val writer = HoldingWriter(demo)
            holding = writer
            writer
        })
        first.use {
            val watched = TestModules.checkIn(first, Learners.alex(), GYM_WORDS, "alex-working")
            waitUntil {
                val writer = holding
                writer != null && writer.calls.get() == 1
            }
            assertIs<RunState.Working>(watched.run.state)
            saved = watched.run.toJson()
            watched.run.stop()
        }
        assertTrue(saved.isNotEmpty())

        TestModules.demo().use { module ->
            val states = CopyOnWriteArrayList<RunState>()
            val run = module.resume(saved, Learners.alex(), { state -> states.add(state) })
            val watched = WatchedRun(run, states)
            val waiting = assertIs<RunState.Waiting>(watched.settle())
            assertEquals(StepId.UNDERSTAND, waiting.step)
            assertNotNull(run.situation)
        }
    }
}

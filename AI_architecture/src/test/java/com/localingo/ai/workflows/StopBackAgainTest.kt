package com.localingo.ai.workflows

// StopBackAgainTest.kt
//
// What this file does: it checks the learner's three ways to move a run that are not confirm or reject. Stop ends a
// step that is working (nothing is kept); again runs it once more; back shows an earlier result again, and the later
// results are kept until an earlier one changes.
//
// How it fits: a HoldingWriter (TestWriters.kt) keeps the Demo's call waiting, so the test can press Stop while the
// step works, as a learner does on the thinking page.

import com.localingo.ai.framework.RunState
import com.localingo.ai.framework.StepId
import com.localingo.ai.testkit.Checks
import com.localingo.ai.testkit.HoldingWriter
import com.localingo.ai.testkit.Learners
import com.localingo.ai.testkit.TestModules
import com.localingo.ai.testkit.waitUntil
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class StopBackAgainTest {

    @Test
    fun `stop ends a working step and keeps nothing, and again runs it once more`() {
        var holding: HoldingWriter? = null
        val module = TestModules.demo(wrapDemo = { demo ->
            val writer = HoldingWriter(demo)
            holding = writer
            writer
        })
        module.use {
            val watched = TestModules.checkIn(module, Learners.alex(), GYM_WORDS)
            // Wait until the step's call has reached the writer, which keeps it waiting.
            waitUntil {
                val writer = holding
                writer != null && writer.calls.get() == 1
            }
            // The step works: confirm is not allowed now.
            val working = assertIs<RunState.Working>(watched.run.state)
            assertEquals(StepId.UNDERSTAND, working.step)
            val refused = assertFailsWith<IllegalStateException> { watched.run.confirm() }
            assertTrue(assertNotNull(refused.message).contains("working on understand"))

            // Stop: the run is Stopped at once and nothing was kept.
            watched.run.stop()
            assertIs<RunState.Stopped>(watched.run.state)
            assertNull(watched.run.situation)

            // Again: the step runs once more and this time answers.
            assertNotNull(holding).release()
            watched.run.again()
            val waiting = assertIs<RunState.Waiting>(watched.settle())
            assertEquals(StepId.UNDERSTAND, waiting.step)
            assertNotNull(watched.run.situation)
        }
    }

    @Test
    fun `back shows the situation again, and the conversation is kept until the situation changes`() {
        TestModules.demo().use { module ->
            val watched = TestModules.checkIn(module, Learners.alex(), GYM_WORDS)
            assertIs<RunState.Waiting>(watched.settle())
            val situation = assertNotNull(watched.run.situation)
            watched.run.confirm()
            assertIs<RunState.Waiting>(watched.settle())
            val conversation = assertNotNull(watched.run.conversation)

            // Back from the conversation: the situation waits again, with no model call.
            watched.run.back()
            val again = assertIs<RunState.Waiting>(watched.run.state)
            assertEquals(StepId.UNDERSTAND, again.step)
            assertEquals(situation, watched.run.situation)

            // Confirm it again: the kept conversation waits again, also with no model call.
            watched.run.confirm()
            val talk = assertIs<RunState.Waiting>(watched.run.state)
            assertEquals(StepId.CONVERSATION, talk.step)
            assertEquals(conversation, watched.run.conversation)
            assertEquals(2, Checks.writerCalls(watched.run).size)

            // Back once more and run the situation again: the conversation made from the old one is dropped.
            watched.run.back()
            watched.run.again()
            assertIs<RunState.Waiting>(watched.settle())
            assertNull(watched.run.conversation)
        }
    }

    @Test
    fun `back from the first step is refused, because no earlier step has a result`() {
        TestModules.demo().use { module ->
            val watched = TestModules.checkIn(module, Learners.alex(), GYM_WORDS)
            assertIs<RunState.Waiting>(watched.settle())
            val refused = assertFailsWith<IllegalStateException> { watched.run.back() }
            assertTrue(assertNotNull(refused.message).contains("no earlier step has a result"))
        }
    }
}

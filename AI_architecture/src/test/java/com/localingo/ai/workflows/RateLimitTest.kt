package com.localingo.ai.workflows

// RateLimitTest.kt
//
// What this file does: it checks what a step does when a free tier says "too many requests". A short wait is counted
// down on the screen and the refused call is made once more; a long wait, or a
// second refusal, is shown as a failure the learner can try again.
//
// How it fits: a RateLimitedWriter (TestWriters.kt) refuses the conversation step's first calls. The wait asked for is
// one second, so the test stays fast; the facade really waits it, as the app does.

import com.localingo.ai.framework.ProblemKind
import com.localingo.ai.framework.RunState
import com.localingo.ai.framework.StepId
import com.localingo.ai.testkit.Checks
import com.localingo.ai.testkit.Learners
import com.localingo.ai.testkit.RateLimitedWriter
import com.localingo.ai.testkit.TestModules
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class RateLimitTest {

    @Test
    fun `a short rate limit is counted down and the call is made once more`() {
        val module = TestModules.demo(wrapDemo = { demo -> RateLimitedWriter(demo, StepId.CONVERSATION, 1, 1) })
        module.use {
            val watched = TestModules.checkIn(module, Learners.alex(), GYM_WORDS)
            assertIs<RunState.Waiting>(watched.settle())
            watched.run.confirm()

            // The conversation waits one second for the free tier, then answers.
            val talk = assertIs<RunState.Waiting>(watched.settle())
            assertEquals(StepId.CONVERSATION, talk.step)

            // The screen saw the countdown (1 second left), then "trying again now" (no seconds), on the same step.
            val countdown = ArrayList<Int?>()
            for (state in watched.history) {
                if (state is RunState.Working && state.step == StepId.CONVERSATION) {
                    countdown.add(state.retryInSeconds)
                }
            }
            assertEquals(listOf(null, 1, null), countdown)

            // The refused call is recorded as a try that failed; the call made again keeps the try number 1.
            val calls = Checks.writerCalls(watched.run, "conversation")
            assertEquals(2, calls.size)
            assertTrue(assertNotNull(calls[0].error).contains("429"))
            assertEquals(1, calls[1].attempt)
            assertEquals(null, calls[1].error)
        }
    }

    @Test
    fun `a long rate limit is shown as a failure at once, and again tries the step once more`() {
        val module = TestModules.demo(wrapDemo = { demo -> RateLimitedWriter(demo, StepId.CONVERSATION, 120, 1) })
        module.use {
            val watched = TestModules.checkIn(module, Learners.alex(), GYM_WORDS)
            assertIs<RunState.Waiting>(watched.settle())
            watched.run.confirm()

            val failed = assertIs<RunState.Failed>(watched.settle())
            assertEquals(StepId.CONVERSATION, failed.step)
            assertEquals(ProblemKind.RATE_LIMIT, failed.problem.kind)
            assertEquals(120, failed.problem.retryAfterSeconds)
            assertTrue(failed.canRetry)

            // The learner presses "Try again" later: the free tier answers this time.
            watched.run.again()
            assertIs<RunState.Waiting>(watched.settle())
            assertNotNull(watched.run.conversation)
        }
    }

    @Test
    fun `a second rate limit in the same step is not waited out again`() {
        val module = TestModules.demo(wrapDemo = { demo -> RateLimitedWriter(demo, StepId.CONVERSATION, 1, 2) })
        module.use {
            val watched = TestModules.checkIn(module, Learners.alex(), GYM_WORDS)
            assertIs<RunState.Waiting>(watched.settle())
            watched.run.confirm()

            val failed = assertIs<RunState.Failed>(watched.settle())
            assertEquals(ProblemKind.RATE_LIMIT, failed.problem.kind)
            assertEquals(2, Checks.writerCalls(watched.run, "conversation").size)
        }
    }
}

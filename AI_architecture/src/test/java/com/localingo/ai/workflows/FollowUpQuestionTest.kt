package com.localingo.ai.workflows

// FollowUpQuestionTest.kt
//
// What this file does: it checks the follow-up questions of the understanding step. When the learner's words do not
// say where they were or with whom, the step may ask one short question. An answer runs the step again with it; a skip
// turns the model's best guess into the situation with no model call and ends the questions.
//
// How it fits: the app's Demo asks a question for the words "could not talk" and answers "Answer 1:" (the form an
// answer takes in the user message) with the gym situation.

import com.localingo.ai.framework.Json
import com.localingo.ai.framework.RunState
import com.localingo.ai.framework.StepId
import com.localingo.ai.framework.StepResult
import com.localingo.ai.testkit.Checks
import com.localingo.ai.testkit.Learners
import com.localingo.ai.testkit.TestModules
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** Words that do not say where the learner was or with whom. */
private const val UNCLEAR_WORDS: String = "I could not talk today and I felt stupid."

class FollowUpQuestionTest {

    @Test
    fun `an answer to the question runs the step again with it`() {
        TestModules.demo().use { module ->
            val watched = TestModules.checkIn(module, Learners.alex(), UNCLEAR_WORDS)
            val asking = assertIs<RunState.Waiting>(watched.settle())
            val question = assertIs<StepResult.Question>(asking.result)
            assertEquals("Where were you, and who were you talking to?", question.question)
            assertEquals(1, question.number)
            assertEquals(2, question.of)
            // A question cannot be turned down or confirmed: it is answered or skipped.
            assertFalse(asking.canReject)

            watched.run.answer("At the gym front desk, with the receptionist.")
            val waiting = assertIs<RunState.Waiting>(watched.settle())
            assertIs<StepResult.Situation>(waiting.result)
            assertTrue(assertNotNull(watched.run.situation).context.contains("front desk"))

            // The answer stays in the run and was sent with the second call.
            assertEquals(1, watched.run.followUps.size)
            val calls = Checks.writerCalls(watched.run, "understand")
            assertEquals(2, calls.size)
            assertTrue(calls[1].user.contains("At the gym front desk, with the receptionist."))
        }
    }

    @Test
    fun `a skip turns the best guess into the situation with no model call`() {
        TestModules.demo().use { module ->
            val watched = TestModules.checkIn(module, Learners.alex(), UNCLEAR_WORDS)
            assertIs<RunState.Waiting>(watched.settle())
            watched.run.skip()

            val waiting = assertIs<RunState.Waiting>(watched.run.state)
            assertEquals(StepId.UNDERSTAND, waiting.step)
            assertIs<StepResult.Situation>(waiting.result)
            assertEquals("Somewhere you go often, with someone you did not name.", assertNotNull(watched.run.situation).context)
            assertEquals(1, Checks.writerCalls(watched.run, "understand").size)
            assertTrue(watched.run.followUps.isEmpty())
        }
    }

    @Test
    fun `the answers to questions are never added to the profile`() {
        TestModules.demo().use { module ->
            val watched = TestModules.checkIn(module, Learners.alex(), UNCLEAR_WORDS)
            watched.settle()
            watched.run.answer("At the gym front desk, with the receptionist Carla.")
            watched.settle()
            watched.run.confirm()
            watched.settle()
            watched.run.confirm()
            val done = assertIs<RunState.Done>(watched.settle())
            val profileText = Json.stringify(assertNotNull(done.outputs.profile).json)
            assertFalse(profileText.contains("Carla"))
        }
    }
}

package com.localingo.ai.workflows

// CheckInTest.kt
//
// What this file does: it runs a whole check-in on the Demo, the way the app does, and checks each step: the situation
// and the conversation wait for the learner, the translation and the profile update go on by themselves, and the run
// ends with a new profile that holds the session.
//
// How it fits: it is the first test to read. Alex (a fictional learner of Mexican Spanish) says what he could not say
// at the gym. The other workflow tests change one thing in this same story (a rejection, a stop, a safety note, ...).

import com.localingo.ai.framework.RunState
import com.localingo.ai.framework.StepId
import com.localingo.ai.framework.StepResult
import com.localingo.ai.testkit.Checks
import com.localingo.ai.testkit.Learners
import com.localingo.ai.testkit.TestModules
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** Alex's words at the gym: the sentence the Demo answers (the check-in offers it in a debug build). */
const val GYM_WORDS: String =
    "At the gym I wanted to ask if anyone was using the squat rack, but I couldn't find the words."

class CheckInTest {

    @Test
    fun `a check-in waits for the situation and the conversation, then finishes by itself`() {
        TestModules.demo().use { module ->
            val watched = TestModules.checkIn(module, Learners.alex(), GYM_WORDS, "alex-gym")

            // Step 1: the situation waits for the learner, with no safety note.
            val situationState = assertIs<RunState.Waiting>(watched.settle())
            assertEquals(StepId.UNDERSTAND, situationState.step)
            assertTrue(situationState.canReject)
            assertEquals("", situationState.safetyNote)
            val situation = assertIs<StepResult.Situation>(situationState.result).issue
            assertTrue(situation.context.contains("gym"), situation.context)
            watched.run.confirm()

            // Step 2: the conversation waits for the learner.
            val talkState = assertIs<RunState.Waiting>(watched.settle())
            assertEquals(StepId.CONVERSATION, talkState.step)
            val conversation = assertIs<StepResult.Talk>(talkState.result).conversation
            assertTrue(conversation.turns.size >= 4)
            watched.run.confirm()

            // Steps 3 and 4 go on by themselves: the next state the run settles in is Done.
            val done = assertIs<RunState.Done>(watched.settle())
            val translation = assertNotNull(done.outputs.translation)
            assertEquals("Mexican Spanish", translation.varietyUsed)
            assertEquals(conversation.turns.size, translation.lines.size)
            assertTrue(translation.keyPhrases.size in 2..4)

            // The profile update added to the allowed lists, and the session is in the history under the run's id.
            val additions = assertNotNull(done.additions)
            assertFalse(additions.redirected)
            assertTrue(additions.applied.isNotEmpty())
            val profile = assertNotNull(done.outputs.profile)
            assertEquals(Checks.sessionCount(Learners.alex()) + 1, Checks.sessionCount(profile))
            assertEquals("alex-gym", Checks.lastSession(profile)["id"])
        }
    }

    @Test
    fun `every model call is recorded with the step, the model, the prompt file and the workflow`() {
        TestModules.demo().use { module ->
            val watched = TestModules.checkIn(module, Learners.alex(), GYM_WORDS)
            watched.settle()
            watched.run.confirm()
            watched.settle()
            watched.run.confirm()
            assertIs<RunState.Done>(watched.settle())

            val calls = Checks.writerCalls(watched.run)
            assertEquals(listOf("understand", "conversation", "translate", "profile_update"), Checks.stepsOf(calls))
            val promptFiles = ArrayList<String>()
            for (call in calls) {
                assertEquals("fake", call.model)
                assertEquals("check_in", call.workflow)
                assertEquals(1, call.attempt)
                assertEquals(null, call.error)
                // The safety rules come before every step's prompt.
                assertTrue(call.system.contains("safety", ignoreCase = true))
                promptFiles.add(call.promptFile)
            }
            assertEquals(
                listOf("llm1_infer_context_and_issue.md", "llm2_generate_conversation.md",
                    "llm3_translate_conversation.md", "llm4_merge_background.md"),
                promptFiles,
            )
        }
    }

    @Test
    fun `an event that the state does not allow is refused with the state's name`() {
        TestModules.demo().use { module ->
            val watched = TestModules.checkIn(module, Learners.alex(), GYM_WORDS)
            assertIs<RunState.Waiting>(watched.settle())
            // A situation waits: there is no follow-up question to answer.
            val problem = assertFailsWith<IllegalStateException> { watched.run.answer("at the gym") }
            val message = assertNotNull(problem.message)
            assertTrue(message.contains("waiting for the learner at understand"), message)
        }
    }
}

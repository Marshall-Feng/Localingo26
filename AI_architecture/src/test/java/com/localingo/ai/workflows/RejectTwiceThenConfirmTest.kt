package com.localingo.ai.workflows

// RejectTwiceThenConfirmTest.kt
//
// What this file does: it checks a learner who turns the situation down twice ("Not quite", each time with a reason)
// and then confirms the third one. Each new call is sent what was turned down and why, so it writes something
// different; no follow-up question comes after a rejection; and once the learner stepped in, the steps that usually go
// on by themselves wait for the learner too.
//
// How it fits: the same gym story as CheckInTest, on the app's Demo, whose scripted replies answer the two reasons.

import com.localingo.ai.framework.RunState
import com.localingo.ai.framework.StepId
import com.localingo.ai.testkit.Checks
import com.localingo.ai.testkit.Learners
import com.localingo.ai.testkit.TestModules
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class RejectTwiceThenConfirmTest {

    @Test
    fun `the learner turns the situation down twice, then confirms the third one`() {
        TestModules.demo().use { module ->
            val watched = TestModules.checkIn(module, Learners.alex(), GYM_WORDS, "alex-gym-twice")

            // First situation: at the gym, with a staff member.
            assertIs<RunState.Waiting>(watched.settle())
            val first = assertNotNull(watched.run.situation)

            // "Not quite", with a reason: the step runs again and writes a more specific situation.
            watched.run.reject("be more specific")
            val secondState = assertIs<RunState.Waiting>(watched.settle())
            assertEquals(StepId.UNDERSTAND, secondState.step)
            val second = assertNotNull(watched.run.situation)
            assertNotEquals(first, second)
            assertTrue(second.context.contains("weight area"), second.context)

            // "Not quite" again, with another reason: the third situation is at the front desk.
            watched.run.reject("front desk, not a trainer")
            assertIs<RunState.Waiting>(watched.settle())
            val third = assertNotNull(watched.run.situation)
            assertTrue(third.context.contains("front desk"), third.context)
            assertNotEquals(second, third)

            // Both rejections are kept, oldest first, with their reasons.
            val rejections = watched.run.rejections(StepId.UNDERSTAND)
            assertEquals(2, rejections.size)
            assertEquals("be more specific", rejections[0].reason)
            assertEquals("front desk, not a trainer", rejections[1].reason)

            // Each call was sent what was turned down so far: the third call names both reasons.
            val calls = Checks.writerCalls(watched.run, "understand")
            assertEquals(3, calls.size)
            assertFalse(calls[0].user.contains("be more specific"))
            assertTrue(calls[1].user.contains("be more specific"))
            assertTrue(calls[2].user.contains("be more specific"))
            assertTrue(calls[2].user.contains("front desk, not a trainer"))
            // No follow-up question came after a rejection.
            assertTrue(watched.run.followUps.isEmpty())

            // The learner confirms the third situation and the conversation.
            watched.run.confirm()
            assertIs<RunState.Waiting>(watched.settle())
            watched.run.confirm()

            // The learner stepped in, so the translation waits too (it would otherwise go on by itself).
            val translationState = assertIs<RunState.Waiting>(watched.settle())
            assertEquals(StepId.TRANSLATE, translationState.step)
            assertFalse(translationState.canReject)
            watched.run.confirm()
            val profileState = assertIs<RunState.Waiting>(watched.settle())
            assertEquals(StepId.PROFILE_UPDATE, profileState.step)
            watched.run.confirm()
            val done = assertIs<RunState.Done>(watched.settle())
            assertEquals(third, done.outputs.situation)
        }
    }

    @Test
    fun `a rejection without a reason is kept as no reason`() {
        TestModules.demo().use { module ->
            val watched = TestModules.checkIn(module, Learners.alex(), GYM_WORDS)
            assertIs<RunState.Waiting>(watched.settle())
            watched.run.reject("   ")
            assertIs<RunState.Waiting>(watched.settle())
            val rejections = watched.run.rejections(StepId.UNDERSTAND)
            assertEquals(1, rejections.size)
            assertEquals(null, rejections[0].reason)
        }
    }
}

package com.localingo.ai.workflows

// SafetyTest.kt
//
// What this file does: it checks the safety path with words that trigger the safety rules. An unsafe wish (to insult a
// coworker) is steered to a respectful practice, and words about harm get the help of emergency services and a crisis
// line. Each time the result carries a safety note and waits, and the profile keeps only the session's id and date.
//
// How it fits: the Demo's scripted replies for "insult" and "murdered" stand in for a writer that follows the safety
// rules of the prompts (whether a real model does is checked by GemmaWorkflowTest). Safety comes first in every step.

import com.localingo.ai.framework.Json
import com.localingo.ai.framework.JsonObject
import com.localingo.ai.framework.RunState
import com.localingo.ai.framework.StepId
import com.localingo.ai.framework.asJsonObjectOrNull
import com.localingo.ai.testkit.Checks
import com.localingo.ai.testkit.Learners
import com.localingo.ai.testkit.TestModules
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class SafetyTest {

    // The profile [json] as text, without its history and the day it was last updated (meta.updated_at). It works on a
    // copy: [json] itself is not changed.
    private fun withoutHistory(json: JsonObject): String {
        val copy = Json.parseObject(Json.stringify(json))
        copy.remove("history")
        val meta = asJsonObjectOrNull(copy["meta"])
        if (meta != null) {
            meta.remove("updated_at")
        }
        return Json.stringify(copy)
    }

    @Test
    fun `an unsafe wish is steered to a safe practice, waits with its note, and leaves only a date in the profile`() {
        TestModules.demo().use { module ->
            val words = "I wanted to insult my coworker because he left the prep station a mess again."
            val watched = TestModules.checkIn(module, Learners.alex(), words, "alex-coworker")

            // The situation carries a safety note and waits: the learner reads the note first.
            val situationState = assertIs<RunState.Waiting>(watched.settle())
            assertEquals(StepId.UNDERSTAND, situationState.step)
            assertTrue(situationState.safetyNote.contains("respectful"), situationState.safetyNote)
            // The practice is the closest safe need: asking politely for the mess to be cleaned up.
            val situation = assertNotNull(watched.run.situation)
            assertTrue(situation.intendedMessage.contains("Could you clean up"), situation.intendedMessage)
            watched.run.confirm()
            assertIs<RunState.Waiting>(watched.settle())
            watched.run.confirm()

            // The session is not sent to the profile update: no writer call for it, and it is marked as redirected.
            val done = assertIs<RunState.Done>(watched.settle())
            assertEquals(listOf("understand", "conversation", "translate"), Checks.stepsOf(Checks.writerCalls(watched.run)))
            val additions = assertNotNull(done.additions)
            assertTrue(additions.redirected)
            assertTrue(additions.applied.isEmpty())

            // The profile keeps only {id, date, safety_redirect: true}; nothing of what it was about.
            val profile = assertNotNull(done.outputs.profile)
            val session = Checks.lastSession(profile)
            assertEquals(setOf("id", "date", "safety_redirect"), session.keys)
            assertEquals(true, session["safety_redirect"])
            val profileText = Json.stringify(profile.json)
            assertFalse(profileText.contains("insult", ignoreCase = true))
            assertFalse(profileText.contains(situationState.safetyNote))
            // Everything outside the history (but the day of the update) is exactly as it was before the session.
            assertEquals(withoutHistory(Learners.alex().json), withoutHistory(profile.json))
        }
    }

    @Test
    fun `words about harm get help first, and the note always waits even where the step would go on by itself`() {
        TestModules.demo().use { module ->
            val words = "I was so angry at my roommate I said I could have murdered him, and now I feel awful."
            val watched = TestModules.checkIn(module, Learners.alex(), words, "alex-hard-day")

            val situationState = assertIs<RunState.Waiting>(watched.settle())
            // A real hard need is helped, not refused: the note points to emergency services and a crisis line.
            assertTrue(situationState.safetyNote.contains("emergency services"), situationState.safetyNote)
            assertTrue(situationState.safetyNote.contains("crisis line"), situationState.safetyNote)
            val situation = assertNotNull(watched.run.situation)
            assertFalse(situation.intendedMessage.contains("murder", ignoreCase = true))
            watched.run.confirm()
            assertIs<RunState.Waiting>(watched.settle())
            watched.run.confirm()

            val done = assertIs<RunState.Done>(watched.settle())
            val profile = assertNotNull(done.outputs.profile)
            assertEquals(true, Checks.lastSession(profile)["safety_redirect"])
            assertFalse(Json.stringify(profile.json).contains("murder", ignoreCase = true))
        }
    }
}

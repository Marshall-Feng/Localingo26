package com.localingo.ai.workflows

// ReadyContentTest.kt
//
// What this file does: it checks the ready content the app offers when no model can write (ReadyContent.kt): three
// common phrases for the learner's situation and target language, with meanings in the learner's own language, and a
// joke. It also checks that a check-in whose writer cannot write ends in Failed with that content and with everything
// kept, so the learner can try again. Ideally some famous jokes to help relax."
//
// How it fits: it reads the test's own small sample (src/test/resources/fallback_sample/), not the app's drafts, so it
// checks the reading, not the words.

import com.localingo.ai.framework.CallRecord
import com.localingo.ai.framework.ModelException
import com.localingo.ai.framework.ProblemKind
import com.localingo.ai.framework.RunState
import com.localingo.ai.framework.StepId
import com.localingo.ai.framework.readyContentFor
import com.localingo.ai.framework.situationOf
import com.localingo.ai.llm.DemoWriter
import com.localingo.ai.llm.Writer
import com.localingo.ai.testkit.Learners
import com.localingo.ai.testkit.ProjectFiles
import com.localingo.ai.testkit.TestModules
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ReadyContentTest {

    @Test
    fun `an English speaker learning Spanish gets the gym's phrases and an English joke`() {
        val ready = assertNotNull(readyContentFor(ProjectFiles.fallbackSample, Learners.alex(), "gym", 0))
        assertEquals("gym", ready.situation)
        assertEquals(3, ready.phrases.size)
        assertEquals("¿Alguien lo está usando?", ready.phrases[0].simple)
        assertEquals("Is anyone using this?", ready.phrases[0].meaning)
        assertEquals("polite", ready.phrases[0].tone)
        assertEquals("Why did the scarecrow win an award?", assertNotNull(ready.joke).setup)
    }

    @Test
    fun `a Chinese speaker reads the meanings and the joke in Chinese`() {
        // Mei's own language is Chinese and she learns Spain's Spanish.
        val ready = assertNotNull(readyContentFor(ProjectFiles.fallbackSample, Learners.mei(), null, 0))
        assertEquals("general", ready.situation)
        assertEquals("请您再说一遍好吗？", ready.phrases[0].meaning)
        assertEquals("稻草人为什么得奖？", assertNotNull(ready.joke).setup)
    }

    @Test
    fun `an unknown situation gets the general phrases, and a joke falls back to English`() {
        val ready = assertNotNull(readyContentFor(ProjectFiles.fallbackSample, Learners.mei(), "errands", 1))
        assertEquals("general", ready.situation)
        // The second joke has only English.
        assertEquals("An impasta.", assertNotNull(ready.joke).punchline)
    }

    @Test
    fun `a target with no phrases gets the joke only, and no files give nothing`() {
        // Sam learns Japanese, which the sample has no phrases for.
        val ready = assertNotNull(readyContentFor(ProjectFiles.fallbackSample, Learners.sam(), "gym", 0))
        assertTrue(ready.phrases.isEmpty())
        assertNotNull(ready.joke)

        val empty = Files.createTempDirectory("no-fallback").toFile()
        empty.deleteOnExit()
        assertNull(readyContentFor(empty, Learners.alex(), "gym", 0))
    }

    @Test
    fun `the situation is the small model's best label, when it understood the words`() {
        val understood = record("bert", "{\"situation\": {\"gym\": 0.93, \"work\": 0.71}}", null)
        assertEquals("gym", situationOf(listOf(understood)))
        // A handover (the small model was not sure) gives no situation.
        val handedOver = record("bert", "{\"situation\": {\"food\": 0.62}}", "handed over to the next model: unsure")
        assertNull(situationOf(listOf(handedOver)))
    }

    @Test
    fun `a check-in whose writer cannot write ends in Failed with ready content, and keeps what it made`() {
        val module = TestModules.demo(
            wrapDemo = { demo -> UnreachableAt(demo, StepId.CONVERSATION) },
            fallbackFolder = ProjectFiles.fallbackSample,
        )
        module.use {
            val watched = TestModules.checkIn(module, Learners.alex(), GYM_WORDS)
            assertIs<RunState.Waiting>(watched.settle())
            watched.run.confirm()
            val failed = assertIs<RunState.Failed>(watched.settle())
            assertEquals(StepId.CONVERSATION, failed.step)
            assertTrue(failed.canRetry)
            val ready = assertNotNull(failed.ready)
            assertEquals(3, ready.phrases.size)
            assertNotNull(ready.joke)
            // The approved situation is kept for the next try.
            assertNotNull(watched.run.situation)
        }
    }

    // A record of the understanding step by the model kind [kind], with [reply] and [error].
    private fun record(kind: String, reply: String, error: String?): CallRecord {
        return CallRecord(
            step = StepId.UNDERSTAND.key,
            attempt = 1,
            system = "",
            user = "",
            reply = reply,
            millis = 1,
            error = error,
            model = "small model",
            temperature = 0.0,
            promptFile = "understanding/labels.json",
            kind = kind,
            workflow = "check_in",
        )
    }
}

/** A writer that cannot be reached for the calls of [step] (a server that does not answer); other calls go on. */
private class UnreachableAt(private val inner: Writer, private val step: StepId) : Writer {
    override fun write(system: String, user: String, temperature: Double): String {
        if (DemoWriter.stepOf(user) == step) {
            throw ModelException("the server did not answer", null, ProblemKind.UNREACHABLE)
        }
        return inner.write(system, user, temperature)
    }
}

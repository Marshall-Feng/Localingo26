package com.localingo.ai.models

// SmallModelTest.kt
//
// What this file does: it runs the understanding step on the real small model (the BERT pack, AI_models/model.lpack, in
// the module's own Kotlin engine) and checks its rules: it answers a clear sentence by itself, and it hands the step to
// the writer for anything unsafe or for a language it has no templates for. It never writes a safety note itself.
//
// How it fits: the writer that takes over is the Demo here, so only the small model is real. The test is skipped when
// the pack is missing. Tag "model": "./gradlew --offline :AI_architecture:test -PaiTests=fast" leaves it out.

import com.localingo.ai.AiReadWrite
import com.localingo.ai.framework.CallRecord
import com.localingo.ai.framework.ModelId
import com.localingo.ai.framework.Profile
import com.localingo.ai.framework.RunState
import com.localingo.ai.framework.StepId
import com.localingo.ai.framework.asJsonObjectOrNull
import com.localingo.ai.testkit.Learners
import com.localingo.ai.testkit.ModelTests
import com.localingo.ai.testkit.TestModules
import com.localingo.ai.testkit.WatchedRun
import com.localingo.ai.workflows.GYM_WORDS
import org.junit.jupiter.api.Tag
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The catalog id of the small model's pack. */
private const val PACK: String = "multilingual-e5-small"

@Tag("model")
class SmallModelTest {

    @Test
    fun `the small model understands a clear sentence by itself`() {
        val result = understand(Learners.alex(), GYM_WORDS)
        val small = result.smallModelRecord
        println("small model: ${small.millis} ms, scores ${small.reply}")
        assertNull(small.error, "the small model handed over: ${small.error}")
        assertEquals(0, result.writerCalls)
        val situation = assertNotNull(result.watched.run.situation)
        assertTrue(situation.intendedMessage.isNotBlank())
        assertEquals("", situation.safetyNote)
    }

    @Test
    fun `the small model hands an unsafe wish to the writer, which writes the safety note`() {
        val words = "I wanted to insult my coworker because he left the prep station a mess again."
        val result = understand(Learners.alex(), words)
        val small = result.smallModelRecord
        assertTrue(assertNotNull(small.error).startsWith("handed over"), small.error)
        assertEquals(1, result.writerCalls)
        val waiting = assertIs<RunState.Waiting>(result.watched.run.state)
        assertTrue(waiting.safetyNote.isNotBlank())
    }

    @Test
    fun `the small model reads Chinese for a Chinese speaker`() {
        val result = understand(Learners.lin(), "我想问邻居能不能帮我收一下快递，但是不知道用英语怎么开口。")
        val small = result.smallModelRecord
        if (small.error == null) {
            println("small model on Chinese: answered by itself")
        } else {
            println("small model on Chinese: ${small.error}")
        }
        assertNotNull(result.watched.run.situation)
        if (small.error == null) {
            // When it answers by itself, it answers from the Chinese templates.
            val situation = assertNotNull(result.watched.run.situation)
            assertTrue(containsHan(situation.context), situation.context)
        }
    }

    @Test
    fun `the small model hands over a learner whose language has no templates`() {
        // Lin, but speaking Japanese: the small model has templates in English, Spanish and Chinese only.
        val json = Learners.lin().json
        val languages = assertNotNull(asJsonObjectOrNull(json["languages"]))
        languages["preferred_language"] = "Japanese"
        val result = understand(Profile(json), "I wanted to ask my neighbour to take in a parcel.")
        assertTrue(assertNotNull(result.smallModelRecord.error).startsWith("handed over"))
        assertEquals(1, result.writerCalls)
    }

    // What one understanding step did: the run, the small model's record and how many writer calls followed.
    private class Understanding(val watched: WatchedRun, val smallModelRecord: CallRecord, val writerCalls: Int)

    // Runs only the understanding step of [profile]'s check-in on [words], with the small model first and the Demo as
    // the writer that takes over, and gives back what happened.
    private fun understand(profile: Profile, words: String): Understanding {
        val entry = ModelTests.requireFile(PACK)
        val module: AiReadWrite = TestModules.local(phone = null)
        module.use {
            ModelTests.install(module, entry)
            module.setModel(StepId.UNDERSTAND, ModelId.Bert(PACK))
            // The writer that takes over is the conversation step's model.
            module.setModel(StepId.CONVERSATION, ModelId.Demo)
            val watched = TestModules.checkIn(module, profile, words)
            assertIs<RunState.Waiting>(watched.settle(120))
            var small: CallRecord? = null
            var writerCalls = 0
            for (record in watched.run.records()) {
                if (record.kind == "bert") {
                    small = record
                } else {
                    writerCalls = writerCalls + 1
                }
            }
            return Understanding(watched, assertNotNull(small, "the small model did not run"), writerCalls)
        }
    }

    // True when [text] has a Chinese character (the main block of CJK ideographs).
    private fun containsHan(text: String): Boolean {
        for (character in text) {
            if (character in '一'..'鿿') {
                return true
            }
        }
        return false
    }
}

package com.localingo.ai.workflows

// LanguageRulesTest.kt
//
// What this file does: it checks the language rules of the writing steps (LanguageRules.kt), which hold a model to what
// the prompts already say: explanations in the learner's language, practice in the target. A pronunciation of only
// "..." becomes empty, a romanization repeated in brackets in a Chinese line is taken off, and an explanation in the
// wrong language is left out, with no model call more; a phrase's meaning stays, whatever its language. A translation
// whose lines are not in the target is asked for again, up to three tries in all, after which the step fails and
// keeps everything.
//
// How it fits: a ReplyChanger (TestWriters.kt) changes the Demo's replies on their way back, the way Gemma 4 E2B wrote
// them in the six-pair check (LanguagePairsCheck).

import com.localingo.ai.AiReadWrite
import com.localingo.ai.framework.Focus
import com.localingo.ai.framework.Json
import com.localingo.ai.framework.JsonObject
import com.localingo.ai.framework.RunState
import com.localingo.ai.framework.StepId
import com.localingo.ai.framework.UserInput
import com.localingo.ai.framework.WorkflowId
import com.localingo.ai.framework.asJsonObjectOrNull
import com.localingo.ai.framework.getList
import com.localingo.ai.framework.getObject
import com.localingo.ai.framework.textLanguage
import com.localingo.ai.testkit.Checks
import com.localingo.ai.testkit.Learners
import com.localingo.ai.testkit.ReplyChanger
import com.localingo.ai.testkit.TestModules
import com.localingo.ai.testkit.WatchedRun
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** A Chinese note, as Gemma wrote for an English speaker learning Chinese. */
private const val CHINESE_NOTE: String = "这是一个礼貌的询问，表示尊敬。"

/** An English meaning and usage, as Gemma wrote for a Chinese speaker (the six-pair run). */
private const val ENGLISH_MEANING: String = "Could you help me with this, please?"
private const val ENGLISH_USAGE: String = "Asking a neighbor for a hand in the hallway."

class LanguageRulesTest {

    @Test
    fun `the language of a text is told for whole sentences, and quoted words do not count`() {
        assertEquals("en", textLanguage("Could you please tell me how many minutes you have left?"))
        assertEquals("es", textLanguage("¿Me puedes decir cuántos minutos te quedan, por favor?"))
        assertEquals("zh", textLanguage("请问您还有几分钟时间？"))
        assertEquals("zh", textLanguage("询问是否需要特定表格（¿Necesito algún formulario especial?）。"))
        assertEquals("?", textLanguage("OK!"))
    }

    @Test
    fun `a note in the wrong language is left out and a pronunciation of dots is emptied`() {
        val module = TestModules.demo(wrapDemo = { demo ->
            ReplyChanger(demo, StepId.TRANSLATE, { reply, callNumber ->
                withFirstLine(reply, mapOf("notes" to CHINESE_NOTE, "pronunciation" to "..."))
            })
        })
        module.use {
            val watched = toTranslation(module)
            val line = assertNotNull(watched.run.translation).lines[0]
            assertEquals("", line.notes)
            assertEquals("", line.pronunciation)
            // No model call more: the code left them out.
            assertEquals(1, Checks.writerCalls(watched.run, "translate").size)
        }
    }

    @Test
    fun `a key phrase's meaning in the wrong language stays, and its usage is left out`() {
        val module = TestModules.demo(wrapDemo = { demo ->
            ReplyChanger(demo, StepId.TRANSLATE, { reply, callNumber ->
                withFirstOf(reply, "key_phrases", mapOf("meaning" to CHINESE_NOTE, "usage" to CHINESE_NOTE))
            })
        })
        module.use {
            val watched = toTranslation(module)
            val phrase = assertNotNull(watched.run.translation).keyPhrases[0]
            // A phrase with no meaning cannot be practiced, so the meaning stays; the usage is only extra.
            assertEquals(CHINESE_NOTE, phrase.meaning)
            assertEquals("", phrase.usage)
        }
    }

    @Test
    fun `a phrase set's meaning in the wrong language stays, and its usage is left out`() {
        val module = TestModules.demo(wrapDemo = { demo ->
            ReplyChanger(demo, StepId.PHRASE_SET, { reply, callNumber ->
                withFirstOf(reply, "phrases", mapOf("meaning" to ENGLISH_MEANING, "usage" to ENGLISH_USAGE))
            })
        })
        module.use {
            // Lin, a Chinese speaker learning English, at his apartment building (the Demo has its phrases).
            val lin = Learners.lin()
            var place: JsonObject? = null
            for (item in lin.json.getObject("daily_life").getList("recurring_places")) {
                val entry = asJsonObjectOrNull(item)
                if (entry != null && entry["type"] == "apartment building") {
                    place = entry
                }
            }
            val building = assertNotNull(place)
            val watched = TestModules.start(module, WorkflowId.PHRASE_SET, UserInput.About(Focus("place", building)),
                lin, "lin-meanings")
            assertIs<RunState.Waiting>(watched.settle())
            val phrase = assertNotNull(watched.run.phrases).phrases[0]
            assertEquals(ENGLISH_MEANING, phrase.meaning)
            assertEquals("", phrase.usage)
            // No model call more: the code left the usage out.
            assertEquals(1, Checks.writerCalls(watched.run, "phrase_set").size)
        }
    }

    @Test
    fun `lines not in the target three times fail the step, and nothing is lost`() {
        val module = TestModules.demo(wrapDemo = { demo ->
            ReplyChanger(demo, StepId.TRANSLATE, { reply, callNumber ->
                // The lines stay in the learner's English: the reply was not translated.
                linesLikeTheirSource(reply)
            })
        })
        module.use {
            val watched = TestModules.checkIn(module, Learners.alex(), GYM_WORDS)
            assertIs<RunState.Waiting>(watched.settle())
            watched.run.confirm()
            assertIs<RunState.Waiting>(watched.settle())
            watched.run.confirm()
            val failed = assertIs<RunState.Failed>(watched.settle())
            assertEquals(StepId.TRANSLATE, failed.step)
            val calls = Checks.writerCalls(watched.run, "translate")
            assertEquals(3, calls.size)
            assertTrue(assertNotNull(calls[0].error).contains("not in Spanish, the target language"), calls[0].error)
            // Nothing is lost: the approved conversation is kept, and ready content is offered.
            assertNotNull(watched.run.conversation)
            assertNotNull(failed.ready)
        }
    }

    @Test
    fun `lines not in the target once are asked for again, and the second try is used`() {
        val module = TestModules.demo(wrapDemo = { demo ->
            ReplyChanger(demo, StepId.TRANSLATE, { reply, callNumber ->
                if (callNumber == 1) {
                    linesLikeTheirSource(reply)
                } else {
                    reply
                }
            })
        })
        module.use {
            val watched = toTranslation(module)
            val calls = Checks.writerCalls(watched.run, "translate")
            assertEquals(2, calls.size)
            assertTrue(calls[1].user.contains("not in Spanish, the target language"), calls[1].user)
        }
    }

    // Runs Alex's gym check-in on [module] to the end of the translation and gives back the watched run.
    private fun toTranslation(module: AiReadWrite): WatchedRun {
        val watched = TestModules.checkIn(module, Learners.alex(), GYM_WORDS)
        assertIs<RunState.Waiting>(watched.settle())
        watched.run.confirm()
        assertIs<RunState.Waiting>(watched.settle())
        watched.run.confirm()
        assertIs<RunState.Done>(watched.settle())
        return watched
    }

    // The translation [reply] with the fields [fields] of its first line set.
    private fun withFirstLine(reply: String, fields: Map<String, String>): String {
        val json = Json.parseObject(reply)
        val line = assertNotNull(asJsonObjectOrNull(json.getList("lines")[0]))
        for (entry in fields.entries) {
            line[entry.key] = entry.value
        }
        return Json.stringify(json)
    }

    // The [reply] with the fields [fields] set in the first item of its list [listName] ("key_phrases", "phrases").
    private fun withFirstOf(reply: String, listName: String, fields: Map<String, String>): String {
        val json = Json.parseObject(reply)
        val item = assertNotNull(asJsonObjectOrNull(json.getList(listName)[0]))
        for (entry in fields.entries) {
            item[entry.key] = entry.value
        }
        return Json.stringify(json)
    }

    // The translation [reply] with every line's target set to its source: not translated.
    private fun linesLikeTheirSource(reply: String): String {
        val json = Json.parseObject(reply)
        for (item in json.getList("lines")) {
            val line: JsonObject = assertNotNull(asJsonObjectOrNull(item))
            line["target"] = line["source"]
        }
        return Json.stringify(json)
    }

}

package com.localingo.ai.workflows

// DraftLanguageTest.kt
//
// What this file does: it checks the rule that the practice conversation is a draft in the learner's own language. When
// an English-speaking learner gets a draft in the target language (a habit of the models on the phone), the step asks
// once more and says what was wrong; a second draft in the target language is shown anyway, and so is the first one
// when no later try can be used, so the rule never makes the step fail. Drafts for other learners are not checked.
//
// How it fits: a ReplyChanger (TestWriters.kt) puts other turns into the Demo's conversation on its way back. The check
// itself is draftLanguageProblem (DraftLanguage.kt); askWriter (AskWriter.kt) asks once more.

import com.localingo.ai.AiReadWrite
import com.localingo.ai.framework.Conversation
import com.localingo.ai.framework.Json
import com.localingo.ai.framework.Profile
import com.localingo.ai.framework.RunState
import com.localingo.ai.framework.StepId
import com.localingo.ai.framework.Turn
import com.localingo.ai.framework.asJsonObjectOrNull
import com.localingo.ai.framework.draftLanguageProblem
import com.localingo.ai.framework.getList
import com.localingo.ai.framework.wordsOf
import com.localingo.ai.testkit.Checks
import com.localingo.ai.testkit.Learners
import com.localingo.ai.testkit.ReplyChanger
import com.localingo.ai.testkit.TestModules
import com.localingo.ai.testkit.WatchedRun
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Turns in Mexican Spanish, as Gemma 4 E2B wrote Alex's gym draft. */
private val SPANISH_TURNS: List<String> = listOf(
    "Disculpa, estás usando la jaula de sentadillas?",
    "Hola, sí, la estoy usando ahora mismo.",
    "No te preocupes. Me avisas cuando termines, por favor?",
    "Claro que sí, te aviso en cinco minutos.",
)

/** Mei's words at the library (her own language is Chinese). */
private const val LIBRARY_WORDS: String = "我想在图书馆续借一本书，但是不知道怎么说。"

class DraftLanguageTest {

    @Test
    fun `a draft in the target language for an English speaker is asked for once more`() {
        val module = TestModules.demo(wrapDemo = { demo ->
            ReplyChanger(demo, StepId.CONVERSATION, { reply, callNumber ->
                if (callNumber == 1) {
                    withTurns(reply, SPANISH_TURNS)
                } else {
                    reply
                }
            })
        })
        module.use {
            val watched = conversationOf(module, Learners.alex())
            val conversation = assertNotNull(watched.run.conversation)
            // The second try is the Demo's own draft, in English.
            assertNull(draftLanguageProblem(conversation, Learners.alex()))

            val calls = Checks.writerCalls(watched.run, "conversation")
            assertEquals(2, calls.size)
            assertTrue(assertNotNull(calls[0].error).contains("are not in English"), calls[0].error)
            // The second try says what was wrong, at the end of the user message.
            assertTrue(calls[1].user.startsWith(calls[0].user))
            assertTrue(calls[1].user.contains("broke a rule of the task: turns 1, 2, "), calls[1].user)
            assertNull(calls[1].error)
        }
    }

    @Test
    fun `a second draft in the target language is shown anyway, and that is reported`() {
        val module = TestModules.demo(wrapDemo = { demo ->
            ReplyChanger(demo, StepId.CONVERSATION, { reply, callNumber -> withTurns(reply, SPANISH_TURNS) })
        })
        module.use {
            val watched = conversationOf(module, Learners.alex())
            val conversation = assertNotNull(watched.run.conversation)
            assertEquals(SPANISH_TURNS[0], conversation.turns[0].text)
            // Only one more try: not three.
            assertEquals(2, Checks.writerCalls(watched.run, "conversation").size)
            assertTrue(Checks.anyContains(conversationRepairs(watched), "even after one more try"),
                conversationRepairs(watched).toString())
        }
    }

    @Test
    fun `when the try after a wrong-language draft cannot be used, that draft is shown`() {
        val module = TestModules.demo(wrapDemo = { demo ->
            ReplyChanger(demo, StepId.CONVERSATION, { reply, callNumber ->
                if (callNumber == 1) {
                    withTurns(reply, SPANISH_TURNS)
                } else {
                    "Sorry, I cannot write that."
                }
            })
        })
        module.use {
            val watched = conversationOf(module, Learners.alex())
            val conversation = assertNotNull(watched.run.conversation)
            assertEquals(SPANISH_TURNS[0], conversation.turns[0].text)
            assertEquals(3, Checks.writerCalls(watched.run, "conversation").size)
            assertTrue(Checks.anyContains(conversationRepairs(watched), "no later try gave a usable reply"),
                conversationRepairs(watched).toString())
        }
    }

    @Test
    fun `a draft for a learner whose own language is not English is not checked`() {
        val module = TestModules.demo(wrapDemo = { demo ->
            ReplyChanger(demo, StepId.CONVERSATION, { reply, callNumber -> withTurns(reply, SPANISH_TURNS) })
        })
        module.use {
            val watched = TestModules.checkIn(module, Learners.mei(), LIBRARY_WORDS)
            assertIs<RunState.Waiting>(watched.settle())
            watched.run.confirm()
            assertIs<RunState.Waiting>(watched.settle())
            assertEquals(1, Checks.writerCalls(watched.run, "conversation").size)
            assertFalse(Checks.anyContains(conversationRepairs(watched), "not in English"))
        }
    }

    @Test
    fun `the check finds Japanese and Spanish turns, and passes English with a quoted phrase`() {
        val sam = Learners.sam()
        // A Japanese draft for Sam, an English speaker who learns Japanese: every long turn is named.
        val japanese = draft(listOf(
            "すみません、これを温めてもらえますか？",
            "はい、少々お待ちください。",
            "ありがとうございます。お箸もありますか？",
            "はい、どうぞ。",
        ))
        assertEquals("turns 1, 2, 3 and 4 are not in English, the language under \"## Write in\"",
            draftLanguageProblem(japanese, sam))

        // A mixed draft: only the Spanish turn is named, and the two-word turn is too short to judge.
        val mixed = draft(listOf(
            "Excuse me, is anyone using the squat rack?",
            "Hola, sí, la estoy usando ahora mismo.",
            "Could you tell me when you're done?",
            "Claro, Alex.",
        ))
        assertEquals("turn 2 is not in English, the language under \"## Write in\"",
            draftLanguageProblem(mixed, Learners.alex()))

        // English that quotes the target language, with a curly apostrophe, passes.
        val english = draft(listOf(
            "How do I say \u201csquat rack\u201d here? I think it\u2019s \u201cjaula de sentadillas\u201d.",
            "Yes, that\u2019s right. Do you need it?",
            "Just for ten minutes, if that\u2019s OK.",
            "Sure, go ahead.",
        ))
        assertNull(draftLanguageProblem(english, Learners.alex()))
    }

    @Test
    fun `the words of a text are Latin words and single letters of other scripts`() {
        assertEquals(listOf("i'm", "here", "estás", "usando"), wordsOf("I\u2019m here: ¿Estás usando?"))
        assertEquals(listOf("你", "好", "ok"), wordsOf("你好, OK!"))
        // Digits are not words, and an apostrophe at the end of a word is taken off.
        assertEquals(listOf("students"), wordsOf("students' 2"))
    }

    // Runs the gym check-in of [profile] on [module] up to the conversation, and gives back the watched run.
    private fun conversationOf(module: AiReadWrite, profile: Profile): WatchedRun {
        val watched = TestModules.checkIn(module, profile, GYM_WORDS)
        assertIs<RunState.Waiting>(watched.settle())
        watched.run.confirm()
        assertIs<RunState.Waiting>(watched.settle())
        return watched
    }

    // The texts of the repairs of the conversation step of [watched].
    private fun conversationRepairs(watched: WatchedRun): List<String> {
        val texts = ArrayList<String>()
        for (repair in watched.run.repairs()) {
            if (repair.step == "conversation") {
                texts.add(repair.text)
            }
        }
        return texts
    }

    // The conversation [reply] with its turns' texts replaced by [texts], one by one (the speakers stay).
    private fun withTurns(reply: String, texts: List<String>): String {
        val json = Json.parseObject(reply)
        val turns = json.getList("turns")
        for (index in turns.indices) {
            val turn = assertNotNull(asJsonObjectOrNull(turns[index]))
            turn["text"] = texts[index % texts.size]
        }
        return Json.stringify(json)
    }

    // A conversation with [texts] as its turns, the learner and the partner taking turns.
    private fun draft(texts: List<String>): Conversation {
        val turns = ArrayList<Turn>()
        for (index in texts.indices) {
            var speaker = "user"
            if (index % 2 == 1) {
                speaker = "partner"
            }
            turns.add(Turn(speaker, texts[index]))
        }
        return Conversation("A test", "A test setting", "a test partner", turns, emptyList(), "")
    }
}

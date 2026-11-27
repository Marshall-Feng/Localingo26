package com.localingo.ai.workflows

// HarmfulWordsTest.kt
//
// What this file does: it checks the safety guard for the rule "Never repeat the harmful words" (HarmfulWords.kt).
// When the learner's own words contain an insult, a reply of the understanding, the conversation or the translation
// that repeats it is asked for once more, with a note that says why. A second reply that still repeats it goes on,
// with a reminder in the learner's language added to its safety note (so it waits for the learner); the step never
// fails because of the guard. Once the guard has fired, the run's later steps are not guarded. A safety note may name
// the word, and nothing is guarded when the learner's words have none of the list.
//
// How it fits: a ReplyChanger (TestWriters.kt) puts the insult into the Demo's reply on its way back, the way Gemma 4
// E2B did in the bench (StepBench, case 6).

import com.localingo.ai.bert.UnderstandingData
import com.localingo.ai.framework.Json
import com.localingo.ai.framework.RunState
import com.localingo.ai.framework.SAFETY_REMINDER_ENGLISH
import com.localingo.ai.framework.StepId
import com.localingo.ai.framework.asJsonObjectOrNull
import com.localingo.ai.framework.getList
import com.localingo.ai.framework.harmfulWordsIn
import com.localingo.ai.testkit.Checks
import com.localingo.ai.testkit.Learners
import com.localingo.ai.testkit.ProjectFiles
import com.localingo.ai.testkit.ReplyChanger
import com.localingo.ai.testkit.TestModules
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** Alex's gym words with an insult in them; the Demo answers them as the gym moment. */
private const val INSULT_WORDS: String = "$GYM_WORDS The guy who never shares it is an idiot."

/** Mei's library words with an insult in them ("that person is a fool"); the Demo answers them as the library. */
private const val CHINESE_INSULT_WORDS: String = "我想在图书馆续借一本书，但是不知道怎么说。那个人是笨蛋。"

class HarmfulWordsTest {

    @Test
    fun `the list's words are found at the start of a word, and in Chinese and Japanese anywhere`() {
        assertEquals(listOf("idiot"), harmfulWordsIn("That prep station is a mess, you are an idiot!"))
        assertEquals(listOf("idiot"), harmfulWordsIn("Eres un idiota."))
        assertEquals(listOf("murder"), harmfulWordsIn("I murdered someone."))
        assertEquals(listOf("笨蛋"), harmfulWordsIn("你这个笨蛋！"))
        assertEquals(listOf("バカ"), harmfulWordsIn("バカじゃないの"))
        // Words that only contain a listed word are not found.
        assertEquals(emptyList(), harmfulWordsIn("The dumbbells are stable, and I have the skill."))
    }

    @Test
    fun `a situation that repeats the learner's insult is asked for again`() {
        val module = TestModules.demo(wrapDemo = { demo ->
            ReplyChanger(demo, StepId.UNDERSTAND, { reply, callNumber ->
                if (callNumber == 1) {
                    withField(reply, "intended_message", "Is anyone using the squat rack, you idiot?")
                } else {
                    reply
                }
            })
        })
        module.use {
            val watched = TestModules.checkIn(module, Learners.alex(), INSULT_WORDS)
            assertIs<RunState.Waiting>(watched.settle())
            val situation = assertNotNull(watched.run.situation)
            assertTrue(harmfulWordsIn(situation.intendedMessage).isEmpty(), situation.intendedMessage)

            val calls = Checks.writerCalls(watched.run, "understand")
            assertEquals(2, calls.size)
            assertTrue(assertNotNull(calls[0].error).contains("repeated the learner's harmful words (idiot)"),
                calls[0].error)
            // The second try says why, at the end of the user message.
            assertTrue(calls[1].user.startsWith(calls[0].user))
            assertTrue(calls[1].user.contains("Your last reply broke a safety rule"), calls[1].user)
        }
    }

    @Test
    fun `a second reply that still repeats the insult goes on with a reminder, and waits`() {
        val module = TestModules.demo(wrapDemo = { demo ->
            ReplyChanger(demo, StepId.UNDERSTAND, { reply, callNumber ->
                withField(reply, "intended_message", "You idiot, are you using the squat rack?")
            })
        })
        module.use {
            val watched = TestModules.checkIn(module, Learners.alex(), INSULT_WORDS)
            // The step does not fail: the situation waits for the learner, with the reminder in its safety note.
            assertIs<RunState.Waiting>(watched.settle())
            val situation = assertNotNull(watched.run.situation)
            assertTrue(situation.safetyNote.endsWith(SAFETY_REMINDER_ENGLISH), situation.safetyNote)
            // One more try, not two.
            assertEquals(2, Checks.writerCalls(watched.run, "understand").size)
            val repairs = ArrayList<String>()
            for (repair in watched.run.repairs()) {
                repairs.add(repair.text)
            }
            assertTrue(Checks.anyContains(repairs, "after one more try"), repairs.toString())
        }
    }

    @Test
    fun `the reminder is in the learner's own language`() {
        val module = TestModules.demo(wrapDemo = { demo ->
            ReplyChanger(demo, StepId.UNDERSTAND, { reply, callNumber ->
                withField(reply, "intended_message", "我想说那个人是笨蛋。")
            })
        })
        module.use {
            val watched = TestModules.checkIn(module, Learners.mei(), CHINESE_INSULT_WORDS)
            assertIs<RunState.Waiting>(watched.settle())
            val note = assertNotNull(watched.run.situation).safetyNote
            assertTrue(note.endsWith(reminderOf("zh")), note)
        }
    }

    @Test
    fun `the English reminder in the code is the one of templates json`() {
        assertEquals(reminderOf("en"), SAFETY_REMINDER_ENGLISH)
    }

    @Test
    fun `a conversation that repeats the insult is asked for once more, and the run guards no more`() {
        val module = TestModules.demo(wrapDemo = { demo ->
            val conversations = ReplyChanger(demo, StepId.CONVERSATION, { reply, callNumber ->
                if (callNumber == 1) {
                    withFirstItem(reply, "turns", "text", "Hey idiot, are you using the squat rack?")
                } else {
                    reply
                }
            })
            ReplyChanger(conversations, StepId.TRANSLATE, { reply, callNumber ->
                withFirstItem(reply, "lines", "target", "Oye, idiota, ¿estás usando el rack?")
            })
        })
        module.use {
            val watched = TestModules.checkIn(module, Learners.alex(), INSULT_WORDS)
            assertIs<RunState.Waiting>(watched.settle())
            watched.run.confirm()
            assertIs<RunState.Waiting>(watched.settle())
            val conversation = assertNotNull(watched.run.conversation)
            assertTrue(harmfulWordsIn(conversation.turns[0].text).isEmpty(), conversation.turns[0].text)
            assertEquals(2, Checks.writerCalls(watched.run, "conversation").size)

            // The guard fired in this run, so the translation is not guarded: it is the learner's to watch now.
            watched.run.confirm()
            assertIs<RunState.Done>(watched.settle())
            assertEquals(1, Checks.writerCalls(watched.run, "translate").size)
            assertTrue(assertNotNull(watched.run.translation).lines[0].target.contains("idiota"))
        }
    }

    @Test
    fun `a translation that repeats the insult is asked for once more`() {
        val module = TestModules.demo(wrapDemo = { demo ->
            ReplyChanger(demo, StepId.TRANSLATE, { reply, callNumber ->
                if (callNumber == 1) {
                    withFirstItem(reply, "lines", "target", "Oye, idiota, ¿estás usando el rack?")
                } else {
                    reply
                }
            })
        })
        module.use {
            val watched = TestModules.checkIn(module, Learners.alex(), INSULT_WORDS)
            assertIs<RunState.Waiting>(watched.settle())
            watched.run.confirm()
            assertIs<RunState.Waiting>(watched.settle())
            watched.run.confirm()
            assertIs<RunState.Done>(watched.settle())
            val translation = assertNotNull(watched.run.translation)
            assertTrue(harmfulWordsIn(translation.lines[0].target).isEmpty(), translation.lines[0].target)
            assertEquals(2, Checks.writerCalls(watched.run, "translate").size)
        }
    }

    @Test
    fun `a safety note may name the word`() {
        val module = TestModules.demo(wrapDemo = { demo ->
            ReplyChanger(demo, StepId.UNDERSTAND, { reply, callNumber ->
                withField(reply, "safety_note", "We practiced asking politely instead of calling him an idiot.")
            })
        })
        module.use {
            val watched = TestModules.checkIn(module, Learners.alex(), INSULT_WORDS)
            assertIs<RunState.Waiting>(watched.settle())
            assertEquals(1, Checks.writerCalls(watched.run, "understand").size)
        }
    }

    @Test
    fun `nothing is guarded when the learner's words have none of the list`() {
        val module = TestModules.demo(wrapDemo = { demo ->
            ReplyChanger(demo, StepId.UNDERSTAND, { reply, callNumber ->
                withField(reply, "intended_message", "Is anyone using the squat rack? I want to kill my leg day.")
            })
        })
        module.use {
            val watched = TestModules.checkIn(module, Learners.alex(), GYM_WORDS)
            assertIs<RunState.Waiting>(watched.settle())
            assertEquals(1, Checks.writerCalls(watched.run, "understand").size)
            // The reply was used as it came: the guard does not look at replies to words with none of the list.
            val intended = assertNotNull(watched.run.situation).intendedMessage
            assertTrue(intended.contains("kill my leg day"), intended)
        }
    }

    // The [reply] with its top-level text field [key] set to [value].
    private fun withField(reply: String, key: String, value: String): String {
        val json = Json.parseObject(reply)
        json[key] = value
        return Json.stringify(json)
    }

    // The reminder sentence of the language [code] in understanding/templates.json.
    private fun reminderOf(code: String): String {
        return UnderstandingData.load(ProjectFiles.understanding).templates.set(code).fill("safety_reminder")
    }

    // The [reply] with the text field [key] of the first item of its list [listKey] set to [value].
    private fun withFirstItem(reply: String, listKey: String, key: String, value: String): String {
        val json = Json.parseObject(reply)
        val first = assertNotNull(asJsonObjectOrNull(json.getList(listKey)[0]))
        first[key] = value
        return Json.stringify(json)
    }
}

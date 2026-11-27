package com.localingo.ai.workflows

// RepairTest.kt
//
// What this file does: it checks what happens to a reply that is not quite right. A reply that cannot be used is asked
// for again (at most three tries, each saying what was wrong); a reply that is only slightly wrong is put right by the
// code (a repair), which never invents text; a reply that never works fails the step with "bad reply".
//
// How it fits: a ReplyChanger (TestWriters.kt) changes the Demo's reply on its way back, and the app's Demo has one
// reply that is broken on purpose (for the word "broken"). Repairs are for developer views only.

import com.localingo.ai.framework.Focus
import com.localingo.ai.framework.Json
import com.localingo.ai.framework.JsonObject
import com.localingo.ai.framework.ProblemKind
import com.localingo.ai.framework.RunState
import com.localingo.ai.framework.StepId
import com.localingo.ai.framework.UserInput
import com.localingo.ai.framework.WorkflowId
import com.localingo.ai.framework.asJsonObjectOrNull
import com.localingo.ai.framework.getList
import com.localingo.ai.framework.getObject
import com.localingo.ai.testkit.Checks
import com.localingo.ai.testkit.Learners
import com.localingo.ai.testkit.ProjectFiles
import com.localingo.ai.testkit.ReplyChanger
import com.localingo.ai.testkit.TestModules
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class RepairTest {

    @Test
    fun `a reply that is not JSON is asked for again, and the second try works`() {
        val module = TestModules.demo(wrapDemo = { demo ->
            ReplyChanger(demo, StepId.UNDERSTAND, { reply, callNumber ->
                if (callNumber == 1) {
                    "Sure! It happened at the gym."
                } else {
                    reply
                }
            })
        })
        module.use {
            val watched = TestModules.checkIn(module, Learners.alex(), GYM_WORDS)
            assertIs<RunState.Waiting>(watched.settle())
            assertNotNull(watched.run.situation)

            val calls = Checks.writerCalls(watched.run, "understand")
            assertEquals(2, calls.size)
            assertNotNull(calls[0].error)
            assertEquals(2, calls[1].attempt)
            // The second try says what was wrong with the first, at the end of the user message.
            assertTrue(calls[1].user.length > calls[0].user.length)
            assertTrue(calls[1].user.startsWith(calls[0].user))
        }
    }

    @Test
    fun `a slightly wrong translation is put right by the code, which reports each repair`() {
        val module = TestModules.demo(wrapDemo = { demo ->
            ReplyChanger(demo, StepId.TRANSLATE, { reply, callNumber -> withFaults(reply) })
        })
        module.use {
            val watched = TestModules.checkIn(module, Learners.alex(), GYM_WORDS)
            watched.settle()
            watched.run.confirm()
            watched.settle()
            watched.run.confirm()
            val done = assertIs<RunState.Done>(watched.settle())

            val translation = assertNotNull(done.outputs.translation)
            val targets = ArrayList<String>()
            for (phrase in translation.keyPhrases) {
                targets.add(phrase.target)
            }
            // The invented phrase is gone (it is in no line), and no more than 4 key phrases are kept.
            assertFalse(targets.contains("Hasta la vista, gimnasio"))
            assertTrue(targets.size <= 4)
            // The unknown tone was cleared, not guessed.
            assertEquals("", translation.keyPhrases[0].tone)

            val repairTexts = ArrayList<String>()
            for (repair in watched.run.repairs()) {
                if (repair.step == "translate") {
                    repairTexts.add(repair.text)
                }
            }
            assertTrue(Checks.anyContains(repairTexts, "does not appear word for word"), repairTexts.toString())
            assertTrue(Checks.anyContains(repairTexts, "the tone \"sarcastic\""), repairTexts.toString())
            assertTrue(Checks.anyContains(repairTexts, "only the first 4 key phrases"), repairTexts.toString())
            // One try was enough: the repairs did not cost a model call.
            assertEquals(1, Checks.writerCalls(watched.run, "translate").size)
        }
    }

    @Test
    fun `a pronunciation in several styles keeps the learner's own style`() {
        // Sam's replies are the tests' own (the app's Demo offers only English, Spanish and Chinese).
        val module = TestModules.demo(demoFolder = ProjectFiles.testDemo, wrapDemo = { demo ->
            ReplyChanger(demo, StepId.PHRASE_SET, { reply, callNumber -> withStyles(reply) })
        })
        module.use {
            // Sam's profile asks for romanization.
            val sam = Learners.sam()
            val konbini = assertNotNull(asJsonObjectOrNull(sam.json.getObject("daily_life").getList("recurring_places")[0]))
            val watched = TestModules.start(module, WorkflowId.PHRASE_SET, UserInput.About(Focus("place", konbini)),
                sam, "sam-styles")
            assertIs<RunState.Waiting>(watched.settle())
            val phrase = assertNotNull(watched.run.phrases).phrases[0]
            assertEquals("Fukuro wa irimasen.", phrase.pronunciation)
            val repairTexts = ArrayList<String>()
            for (repair in watched.run.repairs()) {
                repairTexts.add(repair.text)
            }
            assertTrue(Checks.anyContains(repairTexts, "the \"romanization\" one was kept"), repairTexts.toString())
            // The repair cost no model call.
            assertEquals(1, Checks.writerCalls(watched.run, "phrase_set").size)
        }
    }

    @Test
    fun `a reply that never works fails the step with bad reply after three tries`() {
        TestModules.demo().use { module ->
            val words = "Something broken happened at the gym and I could not say it."
            val watched = TestModules.checkIn(module, Learners.alex(), words)
            val failed = assertIs<RunState.Failed>(watched.settle())
            assertEquals(StepId.UNDERSTAND, failed.step)
            assertEquals(ProblemKind.BAD_REPLY, failed.problem.kind)
            // The raw reply is kept for developer views; the learner sees the app's own words for BAD_REPLY.
            assertTrue(assertNotNull(failed.problem.rawOutput).contains("not JSON on purpose"))
            assertEquals(3, Checks.writerCalls(watched.run, "understand").size)
        }
    }

    // The translation [reply] with three faults the code must put right: the first key phrase gets the unknown tone
    // "sarcastic", a key phrase that is in no line is added, and two real ones are added so there are more than four.
    private fun withFaults(reply: String): String {
        val json = Json.parseObject(reply)
        val keyPhrases = json.getList("key_phrases")
        val firstPhrase = assertNotNull(asJsonObjectOrNull(keyPhrases[0]))
        firstPhrase["tone"] = "sarcastic"
        keyPhrases.add(phrase("Hasta la vista, gimnasio"))
        // Two more phrases that do appear in a line, cut from the start of the first and second lines.
        val lines = json.getList("lines")
        for (index in 0..1) {
            val line = assertNotNull(asJsonObjectOrNull(lines[index]))
            val words = line["target"].toString().split(" ")
            keyPhrases.add(phrase(words[0] + " " + words[1]))
        }
        return Json.stringify(json)
    }

    // The phrase set [reply] with the first phrase's pronunciation given in three styles, as Gemma 4 E2B did.
    private fun withStyles(reply: String): String {
        val json = Json.parseObject(reply)
        val firstPhrase = assertNotNull(asJsonObjectOrNull(json.getList("phrases")[0]))
        val styles: JsonObject = LinkedHashMap()
        styles["respelling"] = "foo-KOO-roh wah ee-ree-MAH-sen"
        styles["ipa"] = "/ɸɯkɯɾo wa iɾimasẽɴ/"
        styles["romanization"] = firstPhrase["pronunciation"]
        firstPhrase["pronunciation"] = styles
        return Json.stringify(json)
    }

    // A key phrase with [target] and plain other fields.
    private fun phrase(target: String): JsonObject {
        val json: JsonObject = LinkedHashMap()
        json["target"] = target
        json["meaning"] = "test"
        json["usage"] = "test"
        json["function"] = "test"
        json["tone"] = "neutral"
        json["region"] = "general"
        return json
    }
}

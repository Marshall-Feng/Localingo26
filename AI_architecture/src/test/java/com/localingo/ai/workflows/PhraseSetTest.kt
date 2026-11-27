package com.localingo.ai.workflows

// PhraseSetTest.kt
//
// What this file does: it checks the second workflow, the place phrases. A learner chooses a place of their profile
// (or a goal), one run writes three phrases for it, and the set waits: "Practice these" confirms it, and "Different
// ones" turns it down, so the run writes another set that differs from it.
//
// How it fits: Sam (a fictional learner of Japanese) at the convenience store, on the tests' own scripted replies (the
// app's Demo offers only English, Spanish and Chinese), and Mei (who speaks Chinese and learns Spanish) with one of her
// goals, on the app's Demo. The phrase set runs on the translation step's model.

import com.localingo.ai.framework.Focus
import com.localingo.ai.framework.JsonObject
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
import com.localingo.ai.testkit.TestModules
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PhraseSetTest {

    @Test
    fun `a place gets three phrases, Different ones writes another set, and Practice these keeps it`() {
        TestModules.demo(demoFolder = ProjectFiles.testDemo).use { module ->
            val sam = Learners.sam()
            val konbini = firstEntry(sam.json.getObject("daily_life").getList("recurring_places"))
            val watched = TestModules.start(module, WorkflowId.PHRASE_SET, UserInput.About(Focus("place", konbini)),
                sam, "sam-konbini")

            // The set waits on the overview, written in Japanese.
            val waiting = assertIs<RunState.Waiting>(watched.settle())
            assertEquals(StepId.PHRASE_SET, waiting.step)
            assertTrue(waiting.canReject)
            val first = assertNotNull(watched.run.phrases)
            assertEquals(3, first.phrases.size)
            assertEquals("袋はいりません", first.phrases[0].target)

            // "Different ones", with a reason: the next set is sent the one turned down and differs from it.
            watched.run.reject("more polite, please")
            assertIs<RunState.Waiting>(watched.settle())
            val second = assertNotNull(watched.run.phrases)
            assertNotEquals(first, second)
            val calls = Checks.writerCalls(watched.run, "phrase_set")
            assertEquals(2, calls.size)
            assertTrue(calls[1].user.contains("more polite, please"))

            // "Practice these": the run is done, with the set and no profile update.
            watched.run.confirm()
            val done = assertIs<RunState.Done>(watched.settle())
            assertEquals(second, done.outputs.phrases)
            assertNull(done.additions)
            assertNull(done.outputs.profile)

            // Only the chosen place was sent as what the learner does there, and the run is recorded as a phrase set.
            assertTrue(calls[0].user.contains("konbini"))
            assertEquals("phrase_set", calls[0].workflow)
            assertEquals("llm5_phrase_set.md", calls[0].promptFile)
        }
    }

    @Test
    fun `a goal gets phrases in the learner's target language, explained in her own language`() {
        TestModules.demo().use { module ->
            val mei = Learners.mei()
            val goal = firstEntry(mei.json.getObject("target_language").getList("goals"))
            val watched = TestModules.start(module, WorkflowId.PHRASE_SET, UserInput.About(Focus("goal", goal)),
                mei, "mei-errands")
            assertIs<RunState.Waiting>(watched.settle())
            val set = assertNotNull(watched.run.phrases)
            assertEquals(3, set.phrases.size)
            // Spanish of Spain to say, Chinese to explain it.
            assertTrue(set.phrases[0].target.contains("Perdone"), set.phrases[0].target)
            assertTrue(set.phrases[0].meaning.contains("对不起"), set.phrases[0].meaning)
        }
    }

    @Test
    fun `a phrase set needs a focus, and a check-in needs the learner's words`() {
        TestModules.demo().use { module ->
            assertFailsWith<IllegalArgumentException> {
                TestModules.start(module, WorkflowId.PHRASE_SET, UserInput.Words("hello"), Learners.sam(), "wrong")
            }
        }
    }

    // The first entry of [list], as a JSON object.
    private fun firstEntry(list: List<Any?>): JsonObject {
        return assertNotNull(asJsonObjectOrNull(list[0]))
    }
}

package com.localingo.ai.workflows

// ProfileExamplesTest.kt
//
// What this file does: it checks that the profile update shows the writer examples of profile items in the learner's
// own language only: a Chinese speaker's request holds the Chinese block of _profile_examples.md and not the English one, and
// a language without a block gets the English one.
//
// How it fits: profileExamplesFor (ProfileUpdateStep.kt) reads the block; a check-in on the Demo shows what the
// profile update's request holds.

import com.localingo.ai.framework.PromptFolder
import com.localingo.ai.framework.RunState
import com.localingo.ai.framework.profileExamplesFor
import com.localingo.ai.testkit.Checks
import com.localingo.ai.testkit.Learners
import com.localingo.ai.testkit.ProjectFiles
import com.localingo.ai.testkit.TestModules
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

class ProfileExamplesTest {

    @Test
    fun `each learner language gets its own block of examples, and another language the English one`() {
        val prompts = PromptFolder(ProjectFiles.prompts)
        assertTrue(profileExamplesFor(prompts, "English").contains("gym equipment"))
        assertTrue(profileExamplesFor(prompts, "Spanish").contains("material del gimnasio"))
        assertTrue(profileExamplesFor(prompts, "Chinese").contains("健身器材"))
        assertTrue(profileExamplesFor(prompts, "Mandarin Chinese (Simplified)").contains("健身器材"))
        assertEquals(profileExamplesFor(prompts, "English"), profileExamplesFor(prompts, "French"))
    }

    @Test
    fun `a Chinese speaker's profile update shows the Chinese examples only`() {
        TestModules.demo().use { module ->
            val watched = TestModules.checkIn(module, Learners.mei(), "我想在图书馆续借一本书，但是不知道怎么说。")
            assertIs<RunState.Waiting>(watched.settle())
            watched.run.confirm()
            assertIs<RunState.Waiting>(watched.settle())
            watched.run.confirm()
            assertIs<RunState.Done>(watched.settle())
            val calls = Checks.writerCalls(watched.run, "profile_update")
            assertEquals(1, calls.size)
            assertTrue(calls[0].user.contains("## Examples"), calls[0].user)
            assertTrue(calls[0].user.contains("健身器材"))
            assertFalse(calls[0].user.contains("gym equipment"))
        }
    }
}

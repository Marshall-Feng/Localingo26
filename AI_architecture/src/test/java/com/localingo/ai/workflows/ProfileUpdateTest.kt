package com.localingo.ai.workflows

// ProfileUpdateTest.kt
//
// What this file does: it checks that the profile keeps no unsafe or sensitive topic, whatever the writer proposes. The
// writer only proposes additions; the code adds only those on the allowed lists (APPENDABLE), only practiced phrases
// that are key phrases of the session, and nothing at all when the profile update itself raises a safety note.
//
// How it fits: a ReplyChanger (TestWriters.kt) replaces the Demo's profile update with a reply a careless model might
// write. SafetyTest checks the other half: a session with a safety note in an earlier step is never sent to the writer.

import com.localingo.ai.AiReadWrite
import com.localingo.ai.framework.Json
import com.localingo.ai.framework.RunState
import com.localingo.ai.framework.StepId
import com.localingo.ai.testkit.Checks
import com.localingo.ai.testkit.Learners
import com.localingo.ai.testkit.ReplyChanger
import com.localingo.ai.testkit.TestModules
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** A profile update that proposes one allowed addition and three the code must refuse. */
private const val CARELESS_UPDATE: String = """
{
  "additions": [
    {"path": "target_language.vocabulary.gap_domains", "value": "names of gym machines",
     "evidence": "He did not know the word for the squat rack."},
    {"path": "identity.health_conditions", "value": "a sore knee",
     "evidence": "He mentioned training carefully."},
    {"path": "identity.home_address", "value": "near the campus gym",
     "evidence": "He goes to the gym near home."},
    {"path": "target_language.vocabulary.phrases_practicing", "value": "Me duele la rodilla",
     "evidence": "A useful phrase for the gym."}
  ],
  "observations": "Needs gym vocabulary.",
  "safety_note": ""
}
"""

/** A profile update whose writer raised a safety note at the last step. */
private const val UPDATE_WITH_SAFETY_NOTE: String = """
{
  "additions": [
    {"path": "target_language.vocabulary.gap_domains", "value": "names of gym machines",
     "evidence": "He did not know the word for the squat rack."}
  ],
  "observations": "",
  "safety_note": "Part of this session touched on a risky topic, so nothing about it is kept."
}
"""

class ProfileUpdateTest {

    @Test
    fun `only additions to the allowed lists are kept, and a practiced phrase must be a key phrase`() {
        val module = TestModules.demo(wrapDemo = { demo ->
            ReplyChanger(demo, StepId.PROFILE_UPDATE, { reply, callNumber -> CARELESS_UPDATE })
        })
        module.use {
            val done = runToDone(module)
            val additions = assertNotNull(done.additions)
            assertEquals(1, additions.applied.size)
            assertEquals("target_language.vocabulary.gap_domains", additions.applied[0].path)
            assertEquals("names of gym machines", additions.applied[0].value)

            // Nothing refused reached the profile.
            val profileText = Json.stringify(assertNotNull(done.outputs.profile).json)
            assertTrue(profileText.contains("names of gym machines"))
            assertFalse(profileText.contains("sore knee"))
            assertFalse(profileText.contains("health_conditions"))
            assertFalse(profileText.contains("home_address"))
            assertFalse(profileText.contains("Me duele la rodilla"))
        }
    }

    @Test
    fun `a safety note from the profile update keeps nothing but the session's id and date`() {
        val module = TestModules.demo(wrapDemo = { demo ->
            ReplyChanger(demo, StepId.PROFILE_UPDATE, { reply, callNumber -> UPDATE_WITH_SAFETY_NOTE })
        })
        module.use {
            val done = runToDone(module)
            val additions = assertNotNull(done.additions)
            assertTrue(additions.redirected)
            assertTrue(additions.applied.isEmpty())
            val profile = assertNotNull(done.outputs.profile)
            assertEquals(setOf("id", "date", "safety_redirect"), Checks.lastSession(profile).keys)
            val profileText = Json.stringify(profile.json)
            assertFalse(profileText.contains("names of gym machines"))
            assertFalse(profileText.contains("risky topic"))
        }
    }

    // Runs Alex's gym check-in to its end (the learner confirms both results) and gives back the Done state.
    private fun runToDone(module: AiReadWrite): RunState.Done {
        val watched = TestModules.checkIn(module, Learners.alex(), GYM_WORDS)
        watched.settle()
        watched.run.confirm()
        watched.settle()
        watched.run.confirm()
        return assertIs<RunState.Done>(watched.settle())
    }
}

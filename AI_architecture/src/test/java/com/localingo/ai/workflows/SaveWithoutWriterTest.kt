package com.localingo.ai.workflows

// SaveWithoutWriterTest.kt
//
// What this file does: it checks that the last step of a check-in, the profile update, always saves the learner's
// practice. When its writer is busy (a free model's "too many requests"), cannot be reached, or is not set at all, the
// session is still recorded in the profile, without the writer's additions, and the run ends Done. A busy free model is
// not waited for at this step. Fix that."
//
// How it fits: a RateLimitedWriter (TestWriters.kt) or the UnreachableWriter below stands in for the free model; the
// fallback is recordSessionWithoutWriter (ProfileUpdateStep.kt), used by RunOneStep.kt and Run.kt.

import com.localingo.ai.AiReadWrite
import com.localingo.ai.framework.ModelException
import com.localingo.ai.framework.ProblemKind
import com.localingo.ai.framework.RunState
import com.localingo.ai.framework.StepId
import com.localingo.ai.llm.DemoWriter
import com.localingo.ai.llm.Writer
import com.localingo.ai.testkit.Checks
import com.localingo.ai.testkit.Learners
import com.localingo.ai.testkit.RateLimitedWriter
import com.localingo.ai.testkit.TestModules
import com.localingo.ai.testkit.WatchedRun
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class SaveWithoutWriterTest {

    @Test
    fun `a busy free model at the last step does not stop the save, and is not waited for`() {
        // The free model says "too many requests, wait 90 seconds" at every profile update call.
        val module = TestModules.demo(wrapDemo = { demo -> RateLimitedWriter(demo, StepId.PROFILE_UPDATE, 90, 99) })
        module.use {
            val started = System.currentTimeMillis()
            val watched = checkInToDone(module)
            // Saved at once: the 90 seconds were not waited.
            assertTrue(System.currentTimeMillis() - started < 30_000)
            assertSessionSaved(watched)
            val repairs = profileRepairs(watched)
            assertTrue(Checks.anyContains(repairs, "recorded without additions"), repairs.toString())
        }
    }

    @Test
    fun `a writer that cannot be reached at the last step does not stop the save`() {
        val module = TestModules.demo(wrapDemo = { demo -> UnreachableWriter(demo, StepId.PROFILE_UPDATE) })
        module.use {
            assertSessionSaved(checkInToDone(module))
        }
    }

    @Test
    fun `with no model set for the last step the session is still saved`() {
        TestModules.demo().use { module ->
            module.setModel(StepId.PROFILE_UPDATE, null)
            val watched = checkInToDone(module)
            assertSessionSaved(watched)
            val repairs = profileRepairs(watched)
            assertTrue(Checks.anyContains(repairs, "no model is set"), repairs.toString())
        }
    }

    // Runs Alex's gym check-in on [module], confirming the situation and the conversation, checks that it ends Done,
    // and gives back the watched run.
    private fun checkInToDone(module: AiReadWrite): WatchedRun {
        val watched = TestModules.checkIn(module, Learners.alex(), GYM_WORDS)
        assertIs<RunState.Waiting>(watched.settle())
        watched.run.confirm()
        assertIs<RunState.Waiting>(watched.settle())
        watched.run.confirm()
        assertIs<RunState.Done>(watched.settle())
        return watched
    }

    // Checks that the run of [watched] ended with a new profile that has one more session than Alex's profile had.
    private fun assertSessionSaved(watched: WatchedRun) {
        val done = assertIs<RunState.Done>(watched.run.state)
        val profile = assertNotNull(done.outputs.profile)
        assertEquals(Checks.sessionCount(Learners.alex()) + 1, Checks.sessionCount(profile))
    }

    // The repair texts of the profile update of the run of [watched].
    private fun profileRepairs(watched: WatchedRun): List<String> {
        val texts = ArrayList<String>()
        for (repair in watched.run.repairs()) {
            if (repair.step == StepId.PROFILE_UPDATE.key) {
                texts.add(repair.text)
            }
        }
        return texts
    }
}

/** A writer that cannot be reached for the calls of [step] (a server that does not answer); other calls go on. */
private class UnreachableWriter(private val inner: Writer, private val step: StepId) : Writer {
    override fun write(system: String, user: String, temperature: Double): String {
        if (DemoWriter.stepOf(user) == step) {
            throw ModelException("the server did not answer", null, ProblemKind.UNREACHABLE)
        }
        return inner.write(system, user, temperature)
    }
}

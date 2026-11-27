package com.localingo.ai.workflows

// SpanishAndJapaneseLearnersTest.kt
//
// What this file does: it runs a whole check-in for learners of different languages and checks that each practice is
// in the language and the variety of the learner: Alex learns Mexican Spanish (at work, asking a coworker to cover a
// shift), Mei learns the Spanish of Spain and speaks Chinese (at the library), and Sam learns Japanese (at a convenience
// store).
//
// How it fits: the app's Demo answers each story. CheckInTest checks the steps themselves; this test checks languages.

import com.localingo.ai.framework.Profile
import com.localingo.ai.framework.RunState
import com.localingo.ai.testkit.Learners
import com.localingo.ai.testkit.ProjectFiles
import com.localingo.ai.testkit.TestModules
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class SpanishAndJapaneseLearnersTest {

    @Test
    fun `a learner of Mexican Spanish practices asking a coworker to cover a shift`() {
        val done = runToDone(Learners.alex(), "I wanted to ask my coworker to cover my Saturday shift again, and I froze.")
        val translation = assertNotNull(done.outputs.translation)
        assertEquals("Mexican Spanish", translation.varietyUsed)
        assertTrue(phraseTargets(done).contains("¿Me cubres el turno el sábado?"))
    }

    @Test
    fun `a Chinese speaker who learns the Spanish of Spain gets Spain's Spanish, explained in Chinese`() {
        val done = runToDone(Learners.mei(), "我想在图书馆续借一本书，但是不知道怎么说。")
        val situation = assertNotNull(done.outputs.situation)
        assertTrue(situation.context.contains("图书馆"), situation.context)
        val translation = assertNotNull(done.outputs.translation)
        assertTrue(translation.varietyUsed.contains("Spain"), translation.varietyUsed)
        assertTrue(phraseTargets(done).contains("Quería renovar este libro"))
        // The notes that explain a line are in her preferred language.
        assertTrue(translation.lines[0].notes.contains("礼貌"), translation.lines[0].notes)
    }

    @Test
    fun `a learner of Japanese practices polite requests at a convenience store`() {
        // Sam's replies are the tests' own (the app's Demo offers only English, Spanish and Chinese).
        val done = runToDone(Learners.sam(), "At the convenience store I wanted the clerk to heat my lunch, but I couldn't ask.",
            ProjectFiles.testDemo)
        val translation = assertNotNull(done.outputs.translation)
        assertTrue(translation.varietyUsed.contains("Japanese"), translation.varietyUsed)
        assertTrue(phraseTargets(done).contains("これを温めてください"))
        // Every line has its Japanese text.
        for (line in translation.lines) {
            assertTrue(line.target.isNotBlank())
        }
    }

    // Runs a check-in of [profile] on [words] to its end, confirming both results, and gives back the Done state.
    // Runs a check-in of [profile] with [words] on the Demo's replies in [demoFolder] (the app's by default) to its end.
    private fun runToDone(profile: Profile, words: String, demoFolder: File = ProjectFiles.appDemo): RunState.Done {
        TestModules.demo(demoFolder = demoFolder).use { module ->
            val watched = TestModules.checkIn(module, profile, words)
            assertIs<RunState.Waiting>(watched.settle())
            watched.run.confirm()
            assertIs<RunState.Waiting>(watched.settle())
            watched.run.confirm()
            return assertIs<RunState.Done>(watched.settle())
        }
    }

    // The targets of the key phrases of the run's translation.
    private fun phraseTargets(done: RunState.Done): List<String> {
        val targets = ArrayList<String>()
        for (phrase in assertNotNull(done.outputs.translation).keyPhrases) {
            targets.add(phrase.target)
        }
        return targets
    }
}

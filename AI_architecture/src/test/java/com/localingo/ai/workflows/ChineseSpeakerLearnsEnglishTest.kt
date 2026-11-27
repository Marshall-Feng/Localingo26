package com.localingo.ai.workflows

// ChineseSpeakerLearnsEnglishTest.kt
//
// What this file does: it runs a check-in for Lin, a fictional learner who speaks Mandarin Chinese and learns Canadian
// English. He types in Chinese. The situation and the conversation are in Chinese (his preferred language), the
// translation is in English, and every step is told both languages.
//
// How it fits: the tests' own scripted replies (AI_architecture/src/test/resources/demo/) answer his words, because the
// app's Demo has no learner of English.

import com.localingo.ai.framework.RunState
import com.localingo.ai.framework.StepId
import com.localingo.ai.testkit.Checks
import com.localingo.ai.testkit.Learners
import com.localingo.ai.testkit.ProjectFiles
import com.localingo.ai.testkit.TestModules
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class ChineseSpeakerLearnsEnglishTest {

    @Test
    fun `a Chinese speaker gets the situation in Chinese and the practice in English`() {
        TestModules.demo(demoFolder = ProjectFiles.testDemo).use { module ->
            val profile = Learners.lin()
            assertEquals("Mandarin Chinese (Simplified)", profile.preferredLanguage)
            // No variety is read: this version has no dialects.
            assertEquals("English", profile.targetLanguage)
            val words = "我想问邻居能不能帮我收一下快递，但是不知道用英语怎么开口。"
            val watched = TestModules.checkIn(module, profile, words, "lin-parcel")

            // The situation is in Chinese.
            val situationState = assertIs<RunState.Waiting>(watched.settle())
            assertEquals(StepId.UNDERSTAND, situationState.step)
            val situation = assertNotNull(watched.run.situation)
            assertTrue(situation.context.contains("邻居"), situation.context)
            watched.run.confirm()

            // The conversation is in Chinese too.
            assertIs<RunState.Waiting>(watched.settle())
            val conversation = assertNotNull(watched.run.conversation)
            assertTrue(conversation.turns[0].text.contains("晚上好"), conversation.turns[0].text)
            watched.run.confirm()

            // The translation is Canadian English, and its notes stay in Chinese.
            val done = assertIs<RunState.Done>(watched.settle())
            val translation = assertNotNull(done.outputs.translation)
            assertTrue(translation.varietyUsed.contains("Canadian English"), translation.varietyUsed)
            assertEquals(conversation.turns.size, translation.lines.size)
            assertTrue(translation.lines[2].target.contains("Could you take it in for me?"))
            assertFalse(translation.lines[2].target.contains("快递"))
            // The code puts the approved Chinese turn in each line's source, so the writer cannot change it.
            assertEquals(conversation.turns[2].text, translation.lines[2].source)

            // What the profile keeps is in his own language, and the practiced phrase is a key phrase.
            val additions = assertNotNull(done.additions)
            val values = ArrayList<String>()
            for (addition in additions.applied) {
                values.add(addition.value.toString())
            }
            assertTrue(values.contains("Could you take it in for me?"), values.toString())
            assertTrue(values.contains("请人帮忙的说法"), values.toString())
        }
    }

    @Test
    fun `every step is told that the learner speaks Chinese and learns English, with no variety`() {
        TestModules.demo(demoFolder = ProjectFiles.testDemo).use { module ->
            val words = "我想问邻居能不能帮我收一下快递，但是不知道用英语怎么开口。"
            val watched = TestModules.checkIn(module, Learners.lin(), words)
            watched.settle()
            watched.run.confirm()
            watched.settle()
            watched.run.confirm()
            assertIs<RunState.Done>(watched.settle())

            val calls = Checks.writerCalls(watched.run)
            assertEquals(4, calls.size)
            for (call in calls) {
                assertTrue(call.user.contains("Mandarin Chinese"), "${call.step} is not told the preferred language")
                assertTrue(call.user.contains("English"), "${call.step} is not told the target language")
                // Lin's profile still holds "Canadian English" as its variety, and it is never sent: this version has
                // no dialects. The profile update is left out of this check: its message
                // carries the translation, whose "variety_used" the writer chose itself.
                if (call.step != "profile_update") {
                    assertFalse(call.user.contains("Canadian English"), "${call.step} is told a variety")
                }
            }
        }
    }
}

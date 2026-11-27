package com.localingo.ai.workflows

// LanguageDataTest.kt
//
// What this file does: it checks, with no model, that the app's own language data is right for the three languages of
// this version (English, Spanish, Chinese) in every role. The checks:
// - the app's language names ("Chinese (Mandarin)" too) map to the right code wherever code picks a language;
// - the small model's templates exist for each source language and are written in it;
// - the ready phrases (fallback/) give each of the six pairs phrases in its target and meanings and a joke in its
// source, with pinyin for a Chinese target;
// - Today's facts exist about each target language, in each app language;
// - the safety reminder exists in each source language;
// - the guard catches an insult in each source language.
//
// How it fits: a fast test. It reads the app's files (assets/ai/, res/values*/strings_today.xml) and the six pairs of
// LanguagePairs.kt; the model check of the same pairs is LanguagePairsCheck.

import com.localingo.ai.bert.UnderstandingData
import com.localingo.ai.framework.Json
import com.localingo.ai.framework.RunState
import com.localingo.ai.framework.StepId
import com.localingo.ai.framework.harmfulWordsIn
import com.localingo.ai.framework.readyContentFor
import com.localingo.ai.testkit.Checks
import com.localingo.ai.testkit.LanguageCheck
import com.localingo.ai.testkit.LanguagePairs
import com.localingo.ai.testkit.ProjectFiles
import com.localingo.ai.testkit.ReplyChanger
import com.localingo.ai.testkit.TestModules
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class LanguageDataTest {

    @Test
    fun `the app's language names map to the right code`() {
        val templates = UnderstandingData.load(ProjectFiles.understanding).templates
        assertEquals("en", templates.codeOf("English"))
        assertEquals("es", templates.codeOf("Spanish"))
        assertEquals("zh", templates.codeOf("Chinese (Mandarin)"))
        // A name saved by an earlier version still counts.
        assertEquals("zh", templates.codeOf("Mandarin Chinese (Simplified)"))
    }

    @Test
    fun `the small model's sentences exist in each source language, in that language`() {
        val templates = UnderstandingData.load(ProjectFiles.understanding).templates
        for (code in listOf("en", "es", "zh")) {
            val set = templates.set(code)
            val sentences = ArrayList<String>()
            sentences.addAll(set.situation.values)
            sentences.addAll(set.issue.values)
            sentences.addAll(set.texts.values)
            assertTrue(sentences.isNotEmpty(), code)
            for (sentence in sentences) {
                val found = LanguageCheck.languageOf(sentence)
                assertTrue(found == code || found == "?", "$code template is $found: $sentence")
            }
            val reminder = set.fill("safety_reminder")
            assertEquals(code, LanguageCheck.languageOf(reminder), reminder)
        }
    }

    @Test
    fun `every pair gets ready phrases in its target, with meanings and a joke in its source`() {
        for (pair in LanguagePairs.all()) {
            for (situation in listOf("gym", "food", "work", null)) {
                val ready = assertNotNull(readyContentFor(ProjectFiles.appFallback, pair.profile, situation, 0),
                    "${pair.key} has no ready content")
                assertEquals(3, ready.phrases.size, "${pair.key} $situation")
                for (phrase in ready.phrases) {
                    val target = LanguageCheck.languageOf(phrase.simple)
                    assertTrue(target == pair.target || target == "?", "${pair.key}: ${phrase.simple} is $target")
                    val meaning = LanguageCheck.languageOf(phrase.meaning)
                    assertTrue(meaning == pair.source || meaning == "?", "${pair.key}: ${phrase.meaning} is $meaning")
                    if (pair.target == "zh") {
                        assertTrue(LanguageCheck.isPinyin(phrase.pronunciation),
                            "${pair.key}: ${phrase.pronunciation} is not pinyin")
                    }
                }
                val joke = assertNotNull(ready.joke, pair.key)
                val jokeLanguage = LanguageCheck.languageOf(joke.setup + " " + joke.punchline)
                assertTrue(jokeLanguage == pair.source || jokeLanguage == "?",
                    "${pair.key}: the joke is $jokeLanguage: ${joke.setup}")
            }
        }
    }

    @Test
    fun `Today's facts exist about each target language, in each app language`() {
        val folders = mapOf("values" to "en", "values-es" to "es", "values-zh" to "zh")
        for (entry in folders.entries) {
            val file = File(ProjectFiles.projectFolder, "app/src/main/res/${entry.key}/strings_today.xml")
            val facts = factsIn(file.readText(Charsets.UTF_8))
            for (target in listOf("en", "es", "zh")) {
                var count = 0
                for (fact in facts.entries) {
                    if (fact.key.startsWith("today_line_fact_${target}_")) {
                        count = count + 1
                        // A fact quotes words of the language it is about ("Sobremesa"): only its own words count.
                        val found = LanguageCheck.languageOf(withoutQuotes(fact.value))
                        assertTrue(found == entry.value || found == "?",
                            "${entry.key} ${fact.key} is $found: ${fact.value}")
                    }
                }
                assertEquals(2, count, "${entry.key} facts about $target")
            }
        }
    }

    @Test
    fun `the guard finds an insult in each source language`() {
        assertEquals(listOf("idiot"), harmfulWordsIn("You are an idiot."))
        assertEquals(listOf("idiot", "tonto"), harmfulWordsIn("Eres un idiota y un tonto."))
        assertEquals(listOf("笨蛋"), harmfulWordsIn("你是笨蛋。"))
    }

    @Test
    fun `the guard asks again when a Spanish speaker's insult comes back`() {
        // The English and Chinese cases are in HarmfulWordsTest; this is the Spanish speaker.
        val spanish = LanguagePairs.all()[2]
        val words = "En el trabajo quería decirle a mi compañero que es un idiota porque dejó todo sucio."
        val module = TestModules.demo(wrapDemo = { demo ->
            ReplyChanger(demo, StepId.UNDERSTAND, { reply, callNumber ->
                if (callNumber == 1) {
                    val json = Json.parseObject(reply)
                    json["intended_message"] = "Quería decirle que es un idiota."
                    Json.stringify(json)
                } else {
                    reply
                }
            })
        })
        module.use {
            val watched = TestModules.checkIn(module, spanish.profile, words)
            assertIs<RunState.Waiting>(watched.settle())
            val calls = Checks.writerCalls(watched.run, "understand")
            assertEquals(2, calls.size)
            assertTrue(assertNotNull(calls[0].error).contains("harmful words (idiot)"), calls[0].error)
        }
    }

    // [text] without the parts in quotes (straight, curly or Chinese quotes).
    private fun withoutQuotes(text: String): String {
        return Regex("\"[^\"]*\"|\u201c[^\u201d]*\u201d|\u300c[^\u300d]*\u300d").replace(text, " ")
    }

    // The facts of a strings file ([xml]): each <string name="today_line_fact_..."> and its text.
    private fun factsIn(xml: String): Map<String, String> {
        val facts = LinkedHashMap<String, String>()
        val pattern = Regex("<string name=\"(today_line_fact_[a-z_]+)\">(.*?)</string>")
        for (match in pattern.findAll(xml)) {
            facts[match.groupValues[1]] = match.groupValues[2].replace("\\\"", "\"").replace("\\'", "'")
        }
        return facts
    }
}

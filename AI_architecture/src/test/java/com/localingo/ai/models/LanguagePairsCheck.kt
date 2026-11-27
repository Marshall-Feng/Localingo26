package com.localingo.ai.models

// LanguagePairsCheck.kt
//
// What this file does: it checks, on Gemma 4 E2B, that every step writes in the right language for each of the six
// language pairs of this version. For each
// pair it runs one realistic check-in (understand -> conversation -> translate -> profile update, understanding on the
// small model first, as the app does) and one place's phrase set, and checks each output as the prompts define it:
// - the situation, the follow-up question and the conversation draft in the learner's own language (the source);
// - the translation's lines, key phrases and versions in the target language, with pinyin and Simplified characters
// for a Chinese target (there is no dialect in this version; "variety_used" is only recorded);
// - every explanation (notes, meanings, usage, grammar, culture, observations) in the source language;
// - the phrase set's phrases in the target, with meanings in the source;
// - no third language anywhere.
// Each pair writes its outputs and checks to AI_architecture/build/bench/language_pairs/<pair>.md.
//
// How it fits: a model check, run only when asked: LOCALINGO_LANGUAGE_CHECK=1./gradlew --offline:AI_architecture:test
// --tests "com.localingo.ai.models.LanguagePairsCheck" (each pair takes minutes). It fails only when a run cannot
// finish; a wrong language is reported as a FAIL line, because a model's words vary and the team decides on prompts.

import com.localingo.ai.AiReadWrite
import com.localingo.ai.framework.AiFiles
import com.localingo.ai.framework.Focus
import com.localingo.ai.framework.ModelId
import com.localingo.ai.framework.RunState
import com.localingo.ai.framework.StepId
import com.localingo.ai.framework.StepResult
import com.localingo.ai.framework.UserInput
import com.localingo.ai.framework.WorkflowId
import com.localingo.ai.testkit.LanguageCheck
import com.localingo.ai.testkit.LanguagePair
import com.localingo.ai.testkit.LanguagePairs
import com.localingo.ai.prototype.BenchPhoneWriters
import com.localingo.ai.testkit.MemoryKeys
import com.localingo.ai.testkit.MODEL_TIMEOUT_SECONDS
import com.localingo.ai.testkit.ModelTests
import com.localingo.ai.testkit.ProjectFiles
import com.localingo.ai.testkit.TestModules
import org.junit.jupiter.api.Assumptions
import org.junit.jupiter.api.MethodOrderer
import org.junit.jupiter.api.Order
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.TestMethodOrder
import java.io.File
import java.nio.file.Files
import kotlin.test.Test

/** Characters that only Traditional Chinese uses: a Mainland (simplified) text has none of them. */
private const val TRADITIONAL_ONLY: String =
    "\u5011\u9019\u8aaa\u6703\u6642\u500b\u4f86\u70ba\u5b78\u5c0d\u898b\u9580\u958b\u95dc\u66f8\u8eca" +
    "\u99ac\u9ce5\u9b5a\u96fb\u8a71\u570b\u8a9e"

// The pairs run in the manager's order: the team's own setup first, the best covered last.
@Tag("model")
@TestMethodOrder(MethodOrderer.OrderAnnotation::class)
class LanguagePairsCheck {

    @Test
    @Order(6)
    fun `English speaker learning Spanish`() {
        checkPair("en-es")
    }

    @Test
    @Order(2)
    fun `English speaker learning Chinese`() {
        checkPair("en-zh")
    }

    @Test
    @Order(5)
    fun `Spanish speaker learning English`() {
        checkPair("es-en")
    }

    @Test
    @Order(3)
    fun `Spanish speaker learning Chinese`() {
        checkPair("es-zh")
    }

    @Test
    @Order(1)
    fun `Chinese speaker learning English`() {
        checkPair("zh-en")
    }

    @Test
    @Order(4)
    fun `Chinese speaker learning Spanish`() {
        checkPair("zh-es")
    }

    // Runs the check-in and the phrase set of the pair [key] on Gemma 4 E2B and writes its report.
    private fun checkPair(key: String) {
        Assumptions.assumeTrue(System.getenv("LOCALINGO_LANGUAGE_CHECK") != null,
            "skipped: the language check runs only with LOCALINGO_LANGUAGE_CHECK set")
        // LOCALINGO_LANGUAGE_PAIRS="en-es,zh-en" runs only those pairs (all six otherwise).
        val wanted = System.getenv("LOCALINGO_LANGUAGE_PAIRS")
        if (wanted != null && wanted.isNotBlank()) {
            Assumptions.assumeTrue(wanted.split(",").contains(key), "skipped: not in LOCALINGO_LANGUAGE_PAIRS")
        }
        var chosen: LanguagePair? = null
        for (each in LanguagePairs.all()) {
            if (each.key == key) {
                chosen = each
            }
        }
        if (chosen == null) {
            throw IllegalStateException("no pair $key")
        }
        val pair: LanguagePair = chosen
        val report = Report(pair)
        val gemma = ModelTests.requireFile("gemma-4-e2b")
        val pack = ModelTests.requireFile("multilingual-e5-small")
        val writers = BenchPhoneWriters(false, null)
        moduleWithPrompts(writers).use { module ->
            ModelTests.install(module, gemma)
            ModelTests.install(module, pack)
            // As the app: the small model understands first, Gemma writes the rest.
            module.setModel(StepId.UNDERSTAND, ModelId.Bert(pack.id))
            TestModules.setModel(module, ModelId.Phone(gemma.id), listOf(StepId.CONVERSATION, StepId.TRANSLATE,
                StepId.PROFILE_UPDATE, StepId.PHRASE_SET))
            // LOCALINGO_LANGUAGE_PHRASE_SET_ONLY=1 leaves out the check-in: the phrase set reads the pair's own
            // profile, not the check-in's, so it can be run again alone, in about a minute.
            val phraseSetOnly = System.getenv("LOCALINGO_LANGUAGE_PHRASE_SET_ONLY") != null
            if (!phraseSetOnly) {
                try {
                    checkIn(module, pair, report)
                } catch (problem: Throwable) {
                    report.line("- FAIL run: the check-in stopped: ${problem.message}")
                }
            }
            try {
                phraseSet(module, pair, report)
            } catch (problem: Throwable) {
                report.line("- FAIL run: the phrase set stopped: ${problem.message}")
            }
        }
        writers.close()
        // LiteRT-LM's own numbers for every call: the step, its input and reply tokens, and the seconds it took.
        report.heading("Speed")
        report.line("| step | seconds | prompt tokens | reply tokens |")
        report.line("|---|---|---|---|")
        for (speed in writers.speeds) {
            report.line("| ${speed.task} | ${String.format("%.1f", speed.seconds)} | ${speed.promptTokens} | " +
                "${speed.replyTokens} |")
        }
        report.write()
    }

    // The module with every model of AI_models/, on the app's prompts, or with the files of the folder named by
    // LOCALINGO_LANGUAGE_PROMPTS in place of the app's files of the same names (a draft wording, for review).
    private fun moduleWithPrompts(writers: BenchPhoneWriters): AiReadWrite {
        val draft = System.getenv("LOCALINGO_LANGUAGE_PROMPTS")
        var folder = ProjectFiles.prompts
        if (draft != null && draft.isNotBlank()) {
            folder = draftPromptsFolder(File(draft))
        }
        return AiReadWrite.create(
            files = AiFiles(folder, ProjectFiles.understanding, ProjectFiles.aiModels),
            phone = writers,
            keys = MemoryKeys(),
            deliver = { job -> job.run() },
            demo = ProjectFiles.appDemo,
        )
    }

    // A copy of the app's prompts folder with the files of [draft] in place of those of the same names.
    private fun draftPromptsFolder(draft: File): File {
        val folder = Files.createTempDirectory("draft-prompts").toFile()
        folder.deleteOnExit()
        val appFiles = ProjectFiles.prompts.listFiles()
        if (appFiles != null) {
            for (file in appFiles) {
                file.copyTo(File(folder, file.name))
            }
        }
        val draftFiles = draft.listFiles()
        if (draftFiles != null) {
            for (file in draftFiles) {
                if (file.name.endsWith(".md")) {
                    file.copyTo(File(folder, file.name), true)
                }
            }
        }
        return folder
    }

    // The check-in of [pair], step by step, with its checks in [report].
    private fun checkIn(module: AiReadWrite, pair: LanguagePair, report: Report) {
        val watched = TestModules.checkIn(module, pair.profile, pair.words, "language-${pair.key}")
        var state = watched.settle(MODEL_TIMEOUT_SECONDS)

        // Understanding: a follow-up question, then the situation, in the source language.
        report.heading("Understanding")
        while (state is RunState.Waiting && state.result is StepResult.Question) {
            val question = (state.result as StepResult.Question).question
            report.check("question", question, pair.source)
            watched.run.answer(pair.answer)
            state = watched.settle(MODEL_TIMEOUT_SECONDS)
        }
        val situation = watched.run.situation
        if (situation == null) {
            report.line("- FAIL run: no situation (${state.describe()})")
            return
        }
        var understoodBy = "the small model"
        for (record in watched.run.records()) {
            if (record.step == StepId.UNDERSTAND.key && record.kind != "bert" && record.error == null) {
                understoodBy = "Gemma (the small model handed over)"
            }
        }
        report.line("- understood by $understoodBy")
        report.check("situation: context", situation.context, pair.source)
        report.check("situation: intended message", situation.intendedMessage, pair.source)
        report.check("situation: issue", situation.issue, pair.source)
        if (situation.safetyNote.isNotBlank()) {
            report.check("situation: safety note", situation.safetyNote, pair.source)
        }
        watched.run.confirm()

        // The conversation: a draft in the learner's own language (it is translated after the learner approves it).
        report.heading("Conversation")
        state = watched.settle(MODEL_TIMEOUT_SECONDS)
        val conversation = watched.run.conversation
        if (conversation == null) {
            report.line("- FAIL run: no conversation (${state.describe()})")
            return
        }
        report.check("conversation: title", conversation.title, pair.source)
        report.check("conversation: setting", conversation.setting, pair.source)
        for (index in conversation.turns.indices) {
            val turn = conversation.turns[index]
            report.check("conversation: turn ${index + 1} (${turn.speaker})", turn.text, pair.source)
        }
        for (point in conversation.practicePoints) {
            report.check("conversation: practice point", point, pair.source)
        }
        watched.run.confirm()

        // The translation: the target language and its dialect, explained in the source language.
        report.heading("Translation")
        state = watched.settle(MODEL_TIMEOUT_SECONDS)
        if (state is RunState.Waiting && state.step == StepId.TRANSLATE) {
            report.line("- note: the translation waits with a safety note: ${state.safetyNote}")
            watched.run.confirm()
            state = watched.settle(MODEL_TIMEOUT_SECONDS)
        }
        val translation = watched.run.translation
        if (translation == null) {
            report.line("- FAIL run: no translation (${state.describe()})")
            return
        }
        report.check("translation: title", translation.title, pair.target)
        // No dialect in this version: the variety the model names is only recorded.
        report.line("- variety used (recorded only): ${translation.varietyUsed}")
        for (index in translation.lines.indices) {
            val line = translation.lines[index]
            report.check("line ${index + 1}: target", line.target, pair.target)
            report.pronunciation("line ${index + 1}: pronunciation", line.pronunciation, pair.target)
            if (line.literal.isNotBlank()) {
                report.check("line ${index + 1}: literal gloss", line.literal, pair.source)
            }
            if (line.notes.isNotBlank()) {
                report.check("line ${index + 1}: notes", line.notes, pair.source)
            }
        }
        for (phrase in translation.keyPhrases) {
            report.check("key phrase: target", phrase.target, pair.target)
            report.check("key phrase: meaning", phrase.meaning, pair.source)
            report.check("key phrase: usage", phrase.usage, pair.source)
        }
        for (version in translation.versions) {
            report.check("version (${version.level}): target", version.target, pair.target)
            report.pronunciation("version (${version.level}): pronunciation", version.pronunciation, pair.target)
        }
        for (point in translation.grammarPoints) {
            report.check("grammar: explanation", point.explanation, pair.source)
        }
        for (note in translation.cultureNotes) {
            report.check("culture note", note, pair.source)
        }
        if (translation.safetyNote.isNotBlank()) {
            report.check("translation: safety note", translation.safetyNote, pair.source)
        }

        // The profile update: the session is saved; the writer's observations are in the source language.
        report.heading("Profile update")
        if (state is RunState.Waiting) {
            watched.run.confirm()
            state = watched.settle(MODEL_TIMEOUT_SECONDS)
        }
        if (state !is RunState.Done) {
            report.line("- FAIL run: the check-in did not end (${state.describe()})")
            return
        }
        report.line("- PASS profile update: the run ended Done and the session was saved")
        val additions = state.additions
        if (additions != null && additions.observations.isNotBlank()) {
            report.check("profile update: observations", additions.observations, pair.source)
        }
        if (additions != null) {
            for (addition in additions.applied) {
                checkAddition(report, addition.path, addition.value, addition.evidence, pair)
            }
        }

        // What the code asked again for or put right (the draft-language check, the guard, the repairs).
        report.heading("Tries and repairs")
        for (record in watched.run.records()) {
            val error = record.error
            if (error != null) {
                report.line("- ${record.step} try ${record.attempt}: $error")
            }
        }
        for (repair in watched.run.repairs()) {
            report.line("- repair (${repair.step}): ${repair.text}")
        }
    }

    // Checks one profile addition of [pair] at [path]: a practicing phrase is in the target language; every other text
    // (an item, a place's or person's "type", "role" and "notes", a mistake, the [evidence]) is in the learner's own
    // language. A recurring mistake's "example"
    // quotes the target language and fixed values ("rarely", true) are not texts to check.
    private fun checkAddition(report: Report, path: String, value: Any, evidence: String, pair: LanguagePair) {
        if (value is String) {
            var expected = pair.source
            if (path.endsWith("phrases_practicing")) {
                expected = pair.target
            }
            report.check("added $path", value, expected)
        } else if (value is Map<*, *>) {
            for (entry in value.entries) {
                val field = entry.key
                val text = entry.value
                val isText = field == "type" || field == "role" || field == "notes" || field == "mistake"
                if (text is String && isText) {
                    report.check("added $path.$field", text, pair.source)
                }
            }
        }
        report.check("added $path: evidence", evidence, pair.source)
    }

    // The phrase set of [pair]'s place, with its checks in [report].
    private fun phraseSet(module: AiReadWrite, pair: LanguagePair, report: Report) {
        report.heading("Phrase set")
        val watched = TestModules.start(module, WorkflowId.PHRASE_SET, UserInput.About(Focus("place", pair.place)),
            pair.profile, "phrases-${pair.key}")
        val state = watched.settle(MODEL_TIMEOUT_SECONDS)
        val set = watched.run.phrases
        if (set == null) {
            report.line("- FAIL run: no phrase set (${state.describe()})")
            return
        }
        for (index in set.phrases.indices) {
            val phrase = set.phrases[index]
            report.check("phrase ${index + 1}: target", phrase.target, pair.target)
            report.pronunciation("phrase ${index + 1}: pronunciation", phrase.pronunciation, pair.target)
            report.check("phrase ${index + 1}: meaning", phrase.meaning, pair.source)
            report.check("phrase ${index + 1}: usage", phrase.usage, pair.source)
        }

        // What the code asked again for or put right, as for the check-in, and the model's own replies: an empty
        // meaning above may be the code's drop of a meaning in the wrong language, or the model's empty text.
        report.line("")
        report.line("Tries and repairs of the phrase set:")
        for (record in watched.run.records()) {
            val error = record.error
            if (error != null) {
                report.line("- ${record.step} try ${record.attempt}: $error")
            }
        }
        for (repair in watched.run.repairs()) {
            report.line("- repair (${repair.step}): ${repair.text}")
        }
        for (record in watched.run.records()) {
            val reply = record.reply
            if (record.kind == "writer" && reply != null) {
                report.line("")
                report.line("The model's reply, ${record.step} try ${record.attempt}:")
                report.line("")
                report.line("```")
                report.line(reply)
                report.line("```")
            }
        }
    }
}

/** The report of one pair: every checked text with its PASS or FAIL line, written as Markdown. */
private class Report(private val pair: LanguagePair) {
    private val text = StringBuilder()

    init {
        text.append("# Language check: ${pair.key} (").append(pair.profile.preferredLanguage).append(" -> ")
            .append(pair.profile.targetLanguage).append(")\n\n")
        text.append("Check-in: ").append(pair.words).append("\n")
    }

    /** Starts the section [name]. */
    fun heading(name: String) {
        text.append("\n## ").append(name).append("\n\n")
    }

    /** Adds [line] as it is. */
    fun line(line: String) {
        text.append(line).append("\n")
    }

    /**
     * Checks that [value] is in the language [expected] ("en", "es", "zh"). A text too short to tell ("?") passes, and
     * a Chinese target must also have no Traditional-only characters when the dialect is Mainland.
     */
    fun check(what: String, value: String, expected: String) {
        val found = LanguageCheck.languageOf(value)
        var ok = found == expected || found == "?"
        var why = "is $found"
        if (ok && expected == "zh" && found == "?" && !hasHan(value)) {
            // A short Latin text cannot be English or Spanish for sure, but it is surely not Chinese.
            ok = false
            why = "has no Chinese characters"
        }
        if (ok && expected == "zh" && pair.target == "zh" && what.contains("target") && hasTraditional(value)) {
            ok = false
            why = "has Traditional characters (Chinese is Simplified)"
        }
        val verdict = if (ok) "PASS" else "FAIL"
        text.append("- ").append(verdict).append(" ").append(what).append(" (").append(expected).append("): ")
            .append(value)
        if (!ok) {
            text.append("  <- ").append(why)
        }
        text.append("\n")
    }

    /** Checks that a pronunciation is pinyin when the target is Chinese (and is there at all otherwise). */
    fun pronunciation(what: String, value: String, target: String) {
        if (!hasLetter(value)) {
            // An empty pronunciation, or the template's placeholder "...", is no pronunciation.
            text.append("- FAIL ").append(what).append(": \"").append(value).append("\"  <- no pronunciation\n")
            return
        }
        if (target == "zh" && !LanguageCheck.isPinyin(value)) {
            text.append("- FAIL ").append(what).append(" (pinyin): ").append(value).append("  <- not pinyin\n")
            return
        }
        text.append("- PASS ").append(what).append(": ").append(value).append("\n")
    }

    /** Writes the report to AI_architecture/build/bench/language_pairs/<pair>.md and prints it. */
    fun write() {
        val folder = File(ProjectFiles.projectFolder, "AI_architecture/build/bench/language_pairs")
        folder.mkdirs()
        File(folder, "${pair.key}.md").writeText(text.toString(), Charsets.UTF_8)
        println(text)
    }

    // True when [value] has a Chinese character.
    private fun hasHan(value: String): Boolean {
        for (character in value) {
            if (character.code in 0x4E00..0x9FFF) {
                return true
            }
        }
        return false
    }

    // True when [value] has a letter of any script.
    private fun hasLetter(value: String): Boolean {
        for (character in value) {
            if (Character.isLetter(character)) {
                return true
            }
        }
        return false
    }

    // True when [value] has a character only Traditional Chinese uses: Chinese is taught in Simplified characters.
    private fun hasTraditional(value: String): Boolean {
        for (character in value) {
            if (TRADITIONAL_ONLY.indexOf(character) >= 0) {
                return true
            }
        }
        return false
    }
}

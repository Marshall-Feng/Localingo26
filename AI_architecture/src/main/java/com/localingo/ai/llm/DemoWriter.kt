package com.localingo.ai.llm

// DemoWriter.kt
//
// What this file does: it is the Demo, a writer that answers from files of scripted replies instead of a model, so the
// whole workflow can run with no model, no key and no network. There is one file for each step, named
// `<step key>.json`. Each file is a JSON list of {"match", "output"} pairs: the first pair whose "match" text appears in
// the user message (in any case) gives the reply, and "*" always matches. An object "output" is sent back as JSON text;
// a text "output" is sent back as it is (that is how a broken reply is tried).
//
// How it fits: only a debug build has the Demo. ModelRegistry offers it as the model "fake" when the app gives a folder
// of scripted replies (`app/src/debug/assets/ai/demo/`), and makes a DemoWriter when a step runs on it. The app may wrap it to
// make it slow or fail on purpose (Developer options).

import com.localingo.ai.framework.Json
import com.localingo.ai.framework.JsonException
import com.localingo.ai.framework.ModelException
import com.localingo.ai.framework.StepId
import java.io.File

// The "## User background" section of a user message, up to the next "## " section. It is not searched for a match:
// a learner's history (which holds earlier sessions) would otherwise pick a pair by accident. In the pattern, "(?s)"
// lets "." match line breaks too, and ".*?" takes as little text as possible, up to a blank line followed by "## " (the
// next section) or the end of the text ("\z").
private val BACKGROUND_SECTION: Regex = Regex("(?s)## User background\n.*?(?=\n\n## |\\z)")

// The heading of the reply template, the last section of every user message. The keys of the blank reply after it
// tell which step asks.
private const val TEMPLATE_HEADING: String = "## Reply template"

/** One file of scripted replies, read again on every call, so editing it needs no restart. */
class ScriptedReplies(private val file: File) {

    /**
     * The scripted reply for the user message [user]. Throws ModelException, naming the file, for a missing or broken
     * file, or when no pair matches.
     */
    fun replyTo(user: String): String {
        val pairs = readPairs()
        val searched = user.replace(BACKGROUND_SECTION, "")
        for (index in pairs.indices) {
            // Each pair is checked as it is reached, so an error names the pair's number (counted from 1).
            val number = index + 1
            val pair = pairs[index]
            if (pair !is Map<*, *>) {
                throw ModelException("pair #$number in ${file.path} must be an object")
            }
            val match = pair["match"]
            if (match !is String) {
                throw ModelException("pair #$number in ${file.path} needs a \"match\" string")
            }
            if (match != "*" && !searched.contains(match, ignoreCase = true)) {
                continue
            }
            val output = pair["output"]
            if (output is String) {
                return output
            }
            if (output is Map<*, *>) {
                return Json.stringify(output)
            }
            throw ModelException("pair #$number in ${file.path} needs an \"output\" object or string")
        }
        throw ModelException("no scripted pair matches; add one to ${file.path}")
    }

    // Reads and parses the file of pairs. Every problem becomes a ModelException that names the file.
    private fun readPairs(): List<*> {
        if (!file.isFile) {
            throw ModelException("scripted pairs file not found: ${file.path}")
        }
        val parsed: Any?
        try {
            parsed = Json.parse(file.readText(Charsets.UTF_8))
        } catch (problem: JsonException) {
            throw ModelException("${file.path} is not valid JSON: ${problem.message}")
        }
        if (parsed !is List<*>) {
            throw ModelException("${file.path} must be a JSON array of {\"match\", \"output\"} pairs")
        }
        return parsed
    }
}

/**
 * The Demo writer: one file of scripted replies for each step in [folder]. It tells the step from the keys of the
 * reply template in the user message (see stepOf), so one writer serves every step.
 */
class DemoWriter(private val folder: File) : Writer {

    override fun write(system: String, user: String, temperature: Double): String {
        val step = stepOf(user)
        if (step == null) {
            throw ModelException("the fake writer cannot tell which step asks: no reply template")
        }
        return ScriptedReplies(File(folder, step.key + ".json")).replyTo(user)
    }

    companion object {
        /**
         * The step the user message [user] is for, from the keys of its reply template: "additions" is the profile
         * update, "variety_used" the translation, "partner_role" the conversation, "intended_message" the
         * understanding and "phrases" the phrase set. Null when there is no reply template or no known key.
         */
        fun stepOf(user: String): StepId? {
            // Everything after the heading; "" when the message has no reply template.
            val template = user.substringAfter(TEMPLATE_HEADING, "")
            if (template.isEmpty()) {
                return null
            }
            if (template.contains("\"additions\"")) {
                return StepId.PROFILE_UPDATE
            }
            if (template.contains("\"variety_used\"")) {
                return StepId.TRANSLATE
            }
            if (template.contains("\"partner_role\"")) {
                return StepId.CONVERSATION
            }
            if (template.contains("\"intended_message\"")) {
                return StepId.UNDERSTAND
            }
            if (template.contains("\"phrases\"")) {
                return StepId.PHRASE_SET
            }
            return null
        }
    }
}

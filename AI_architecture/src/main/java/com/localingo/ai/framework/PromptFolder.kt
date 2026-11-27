package com.localingo.ai.framework

// PromptFolder.kt
//
// What this file does: it reads the prompt files from their folder and builds a step's system prompt (the shared
// safety rules, then the step's own file). It also lists a step's prompt variants and checks that a chosen file is
// really a prompt of the step.
//
// How it fits: the prompts are the team's text (reviewed: the module never changes a word of them). They live as
// files in one folder: _shared_rules.md (the safety rules, put before every step's role), one file for each step (and
// its variants), _reply_template.md, _languages.md, _rejected_attempts.md and _profile_examples.md (the profile
// update's examples, one block per learner language). The files are read on every call, so an edit of a prompt needs
// no rebuild. AskWriter.kt builds each call's prompts with this folder; UserMessage.kt reads the
// smaller files; the facade (AiReadWrite.kt) shows the prompts to the developer options.

import java.io.File

/**
 * What a developer view may look at of a step's prompt (prompts are read-only while the app runs): the [step], the
 * prompt [file] in use, the whole system prompt [system] as it is sent (the shared rules, a blank line, the step's
 * file), and the names of the [variants] that exist for the step.
 */
data class PromptInfo(val step: StepId, val file: String, val system: String, val variants: List<String>)

/** The prompt files in [folder]. */
class PromptFolder(val folder: File) {

    /**
     * The text of the prompt file named [name]. Throws ModelException (kind NOT_READY) when the file is not there, so
     * the step fails with "not ready" instead of crashing.
     */
    fun read(name: String): String {
        val file = File(folder, name)
        if (!file.isFile) {
            throw ModelException("prompt file not found: ${file.path}", kind = ProblemKind.NOT_READY)
        }
        return file.readText(Charsets.UTF_8)
    }

    /**
     * The system prompt of a step that uses the file [promptFile]: the shared safety rules, a blank line, then the
     * step's own file. Spaces and line breaks at the end of the rules and around the step's file are removed.
     */
    fun system(promptFile: String): String {
        val sharedRules = read("_shared_rules.md").trimEnd()
        val stepRole = read(promptFile).trim()
        return sharedRules + "\n\n" + stepRole
    }

    /**
     * The variants of the step [definition] that are in the folder, as file names in alphabetical order. The step's own
     * file is not one of them.
     */
    fun variantsOf(definition: StepDefinition): List<String> {
        val variants = ArrayList<String>()
        // folder.list() gives null when the folder cannot be read; then there are no variants.
        val names = folder.list()
        if (names == null) {
            return variants
        }
        for (name in names) {
            if (name != definition.promptFile && definition.ownsPrompt(name)) {
                variants.add(name)
            }
        }
        variants.sort()
        return variants
    }

    /** What a developer view may see of the step [definition] when it uses the file [promptFile]. */
    fun info(definition: StepDefinition, promptFile: String): PromptInfo {
        return PromptInfo(definition.id, promptFile, system(promptFile), variantsOf(definition))
    }

    /**
     * Throws IllegalArgumentException, naming the step, unless [file] is the step's own prompt or one of its variants
     * and is in the folder. A variant is a prompt like any other: only the team writes or approves one.
     */
    fun checkFile(definition: StepDefinition, file: String) {
        val key = definition.id.key
        if (!definition.ownsPrompt(file)) {
            throw IllegalArgumentException(
                "$key: \"$file\" is not a prompt of this step. Use ${definition.promptFile} or a variant such as " +
                    "${definition.promptFile.removeSuffix(".md")}.<name>.md")
        }
        if (!File(folder, file).isFile) {
            throw IllegalArgumentException("$key: there is no file \"$file\" in ${folder.path}")
        }
    }
}

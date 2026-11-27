package com.localingo.ai.framework

// UserMessage.kt
//
// What this file does: it builds the user message a step sends to a writer. The message is a list of sections, each
// written as a "## Name" line followed by its text. The last section is always the reply template: the wording of
// _reply_template.md, the languages line of _languages.md with the learner's own language and the target language filled
// in, and then a blank JSON reply built from the result classes (so it can never drift from what the code reads back).
//
// How it fits: each step (UnderstandStep.kt, ConversationStep.kt, ...) collects its sections with profileSections and
// rejectionSections; askWriter (AskWriter.kt) calls buildUserMessage. Every section is data, never an instruction to
// the model: the shared safety rules say so.

/** One section of a user message: a [name] (written as "## name") and its [body] text. */
data class MessageSection(val name: String, val body: String)

/**
 * The three sections every user message starts with: the language to write in, the language being learned, and the
 * learner's profile. Only the summary of the profile is ever sent to a writer (ProfileSummary.kt).
 */
internal fun profileSections(profile: Profile): List<MessageSection> {
    val sections = ArrayList<MessageSection>()
    sections.add(MessageSection("Write in", profile.preferredLanguage))
    sections.add(MessageSection("Target language", profile.targetLanguage))
    val summary = profileSummary(profile)
    sections.add(MessageSection("User background", Json.stringify(summary.json, pretty = true)))
    return sections
}

/**
 * The "Rejected attempts" section: each earlier result the learner turned down, numbered from 1, with the reason, and
 * then the fixed hint of _rejected_attempts.md (make the next one different, above all when no reason was given).
 * [toJson] writes one rejected output as JSON. Gives back an empty list (no section at all) when nothing was rejected.
 */
internal fun <T> rejectionSections(
    prompts: PromptFolder,
    rejections: List<Rejection<T>>,
    toJson: (T) -> JsonObject,
): List<MessageSection> {
    val sections = ArrayList<MessageSection>()
    if (rejections.isEmpty()) {
        return sections
    }
    val entries = ArrayList<String>()
    for (index in rejections.indices) {
        val rejection = rejections[index]
        // A reason written on several lines is folded onto one line, so every rejected attempt stays a two-line entry
        // of the numbered list. "\R" matches any kind of line break.
        var reason = ""
        if (rejection.reason != null) {
            reason = rejection.reason.trim().replace(Regex("\\s*\\R\\s*"), " ")
        }
        // Without a reason the model would see nothing to fix, and it tends to send the same reply again.
        var shownReason = reason
        if (reason.isEmpty()) {
            shownReason = "none given (the learner just did not like it)"
        }
        val number = index + 1
        entries.add("$number. ${Json.stringify(toJson(rejection.output))}\n   Reason: $shownReason")
    }
    val body = entries.joinToString("\n") + "\n\n" + prompts.read("_rejected_attempts.md").trim()
    sections.add(MessageSection("Rejected attempts", body))
    return sections
}

/**
 * The user message: the [sections] as "## Name" blocks with a blank line between them, and last of all the reply
 * template: the fixed instructions of _reply_template.md, the languages line of _languages.md with {write_in} and
 * {target_language} filled in from [profile], and then [template] (the blank reply) as JSON. The languages are named
 * right before the template, the last thing the model reads before it writes, so it never has to work out which
 * language to use.
 */
internal fun buildUserMessage(
    prompts: PromptFolder,
    sections: List<MessageSection>,
    template: JsonObject,
    profile: Profile,
): String {
    val instructions = prompts.read("_reply_template.md").trim()
    var languages = prompts.read("_languages.md").trim()
    languages = languages.replace("{write_in}", profile.preferredLanguage)
    languages = languages.replace("{target_language}", profile.targetLanguage)
    val templateText = Json.stringify(template, pretty = true)
    val replyTemplate = MessageSection("Reply template", instructions + "\n\n" + languages + "\n\n" + templateText)

    val blocks = ArrayList<String>()
    for (section in sections) {
        blocks.add("## ${section.name}\n${section.body}")
    }
    blocks.add("## ${replyTemplate.name}\n${replyTemplate.body}")
    return blocks.joinToString("\n\n")
}

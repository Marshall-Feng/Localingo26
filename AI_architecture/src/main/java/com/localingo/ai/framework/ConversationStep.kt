package com.localingo.ai.framework

// ConversationStep.kt
//
// What this file does: it runs the conversation step: a writer writes a practice conversation for the situation the
// learner approved, entirely in the learner's preferred language (it is translated only after the learner approves it).
//
// How it fits: RunOneStep.kt calls writeConversation with the approved situation. It says what to ask for; askWriter
// (AskWriter.kt) does the asking, and asks once more for a draft that is not in the learner's own language
// (DraftLanguage.kt). The prompt is llm2_generate_conversation.md.

/**
 * Asks [writer] for a practice conversation for the approved [contextIssue], for the learner of [profile].
 * [rejections] are earlier conversations the learner turned down. [guard] is the safety guard (HarmfulWords.kt), null
 * when there is nothing to guard. Gives back the conversation. Throws ModelException when no try gives a
 * usable reply.
 */
internal fun writeConversation(
    writer: PreparedWriter,
    contextIssue: ContextIssue,
    profile: Profile,
    rejections: List<Rejection<Conversation>>,
    guard: HarmfulWordsGuard?,
): Conversation {
    // The sections: the profile, the approved situation, the rejected conversations (when there are any).
    val sections = ArrayList<MessageSection>()
    sections.addAll(profileSections(profile))
    sections.add(MessageSection("Context", Json.stringify(contextIssue.toJson(), pretty = true)))
    sections.addAll(rejectionSections(writer.prompts, rejections, { conversation -> conversation.toJson() }))

    // The template has no turns: how many there are depends on the learner's settings, so the writer decides.
    val template = Conversation("", "", "", emptyList(), emptyList(), "").toJson()
    val rejected = ArrayList<Conversation>()
    for (rejection in rejections) {
        rejected.add(rejection.output)
    }

    val request = WriterRequest(
        step = stepDefinition(StepId.CONVERSATION),
        sections = sections,
        template = template,
        defaults = listOf(DefaultValue("safety_note", "")),
        rejected = rejected,
        fallback = null,
        readReply = { replyJson, repairs -> Conversation.fromJson(replyJson) },
        // The draft must be in the learner's own language (DraftLanguage.kt): a draft that is not is asked for once
        // more.
        ruleCheck = { conversation -> draftLanguageProblem(conversation, profile) },
        // The safety guard (HarmfulWords.kt): a reply that repeats the learner's harmful words is asked for once more.
        safetyGuard = guard,
    )
    return askWriter(writer, request, profile)
}

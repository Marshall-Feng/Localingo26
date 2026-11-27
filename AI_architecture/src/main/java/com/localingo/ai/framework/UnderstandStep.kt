package com.localingo.ai.framework

// UnderstandStep.kt
//
// What this file does: it runs the understanding step on a writer (a language model): from the learner's own words it
// works out the situation, what they wanted to say and why they could not, and it may ask one follow-up question.
//
// How it fits: RunOneStep.kt calls writeUnderstandingReply when the step runs on a writer, or when the small
// understanding model hands the step over. It says what to ask for; askWriter (AskWriter.kt) does the asking. The
// question rules are in FollowUpQuestions.kt. The prompt is llm1_infer_context_and_issue.md.

/**
 * Asks [writer] to understand the learner's words [input], for the learner of [profile]. [rejections] are earlier
 * situations the learner turned down, so the writer can do better. [followUps] says which questions were asked and
 * answered and how many may still be asked; null means the workflow asks none (the user message then has no
 * "Follow-up" section). [guard] is the safety guard (HarmfulWords.kt), null when there is nothing to guard. Gives back
 * the situation (the model's best guess when it asks) and the question, which is ""
 * when there is none or the code dropped it (the drop is reported as a repair). Throws IllegalArgumentException for
 * empty words, ModelException when no try works.
 */
internal fun writeUnderstandingReply(
    writer: PreparedWriter,
    input: String,
    profile: Profile,
    rejections: List<Rejection<ContextIssue>>,
    followUps: FollowUps?,
    guard: HarmfulWordsGuard?,
): UnderstandReply {
    if (input.isBlank()) {
        throw IllegalArgumentException("user input is empty")
    }

    // The sections of the user message, in this order: the profile, the learner's words, the follow-up questions so
    // far (when the workflow asks any), the rejected situations (when there are any).
    val sections = ArrayList<MessageSection>()
    sections.addAll(profileSections(profile))
    sections.add(MessageSection("User input", input.trim()))
    if (followUps != null) {
        sections.add(followUpSection(followUps))
    }
    sections.addAll(rejectionSections(writer.prompts, rejections, { issue -> issue.toJson() }))

    // The template is a blank reply written as JSON, so it has exactly the keys the code reads. A reply without the
    // optional keys is still accepted: they are filled in (and the question is then "").
    val blankIssue = ContextIssue("", "", "", emptyList(), emptyList(), "")
    val template = UnderstandReply(blankIssue, "").toJson()
    val defaults = listOf(
        DefaultValue("assumptions", emptyList<String>()),
        DefaultValue("safety_note", ""),
    )
    // A reply equal to a rejected situation (and with no question) is asked for again.
    val rejected = ArrayList<UnderstandReply>()
    for (rejection in rejections) {
        rejected.add(UnderstandReply(rejection.output, ""))
    }

    val request = WriterRequest(
        step = stepDefinition(StepId.UNDERSTAND),
        sections = sections,
        template = template,
        defaults = defaults,
        rejected = rejected,
        fallback = null,
        readReply = { replyJson, repairs ->
            // Read the reply, then keep its question only when the rules allow it.
            val parsed = UnderstandReply.fromJson(replyJson)
            val question = checkedQuestion(parsed, followUps, repairs)
            UnderstandReply(parsed.issue, question)
        },
        ruleCheck = null,
        // The safety guard (HarmfulWords.kt): a reply that repeats the learner's harmful words is asked for once more.
        safetyGuard = guard,
    )
    return askWriter(writer, request, profile)
}

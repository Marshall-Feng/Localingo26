package com.localingo.ai.framework

// ProfileUpdateStep.kt
//
// What this file does: it runs the last step of a check-in, the profile update. The writer only PROPOSES additions to
// the allowed lists of the profile (APPENDABLE); our own code checks them and applies them to the learner's full
// profile (ProfileMerge.kt). A session with a safety note in any step is never sent to the writer: the profile keeps
// only its date and a marker, never what it was about. The step never fails because of the writer: when it is busy,
// cannot be reached, gives no usable reply or is not set at all, the session is still recorded, without additions
// (recordSessionWithoutWriter), so the learner's practice is always saved.
//
// How it fits: RunOneStep.kt calls updateProfile with the three approved results. The new profile reaches the app in
// the Done state of the run (RunOutputs.profile), and the app saves it. The prompt is llm4_merge_background.md.

import java.time.LocalDate

/**
 * What the profile update did, for the learner: the additions that were [applied] to a list of the profile, the ones
 * that were already there ([confirmed]), the writer's [observations] for a future tutor, and whether the session was
 * [redirected] for safety (then nothing was added and nothing but its date is kept).
 */
data class ProfileAdditions(
    val applied: List<Addition>,
    val confirmed: List<Addition>,
    val observations: String,
    val redirected: Boolean,
)

/** The result of the profile update: the new [profile] (a new object; the old one is not changed) and [additions]. */
data class ProfileUpdate(val profile: Profile, val additions: ProfileAdditions)

/**
 * Runs the profile update. [profile] is the learner's full profile before this session; the writer is sent only its
 * summary. The session entry is dated [today] and carries [sessionId], so the session can be removed later
 * (SessionRemoval.kt). This step never fails the session because of the writer: an addition the code refuses is
 * dropped, and when the writer gives no usable reply, is busy or cannot be reached, the session is still recorded,
 * without additions (each is reported as a Repair). Only a stop (StoppedException) ends the step.
 */
internal fun updateProfile(
    writer: PreparedWriter,
    profile: Profile,
    contextIssue: ContextIssue,
    conversation: Conversation,
    translation: Translation,
    today: LocalDate,
    sessionId: String,
): ProfileUpdate {
    val noAdditions = ProfileUpdateReply(emptyList(), "", "")

    // A session steered to a safer practice (a safety note in any step) is never sent to the writer: the profile keeps
    // only its date, so there is nothing to propose and nothing sensitive is sent.
    var reply = noAdditions
    if (!steeredForSafety(contextIssue, conversation, translation)) {
        try {
            reply = proposeAdditions(writer, profile, contextIssue, conversation, translation, noAdditions)
        } catch (stopped: StoppedException) {
            // The learner stopped the run: nothing is recorded.
            throw stopped
        } catch (problem: ModelException) {
            // The writer is busy, offline or refused: the additions are only a bonus, so the session is recorded
            // without them rather than lost.
            writer.log.repair(Repair(StepId.PROFILE_UPDATE.key,
                "the writer could not write (${problem.message}), so the session was recorded without additions"))
        }
    }

    // The writer only proposed. Our own code checks the additions and applies them. An addition the profile cannot
    // take (something else is where the list should be) is skipped and reported.
    val skipped = ArrayList<String>()
    val merged = mergeSession(profile, contextIssue, conversation, translation, reply, today, skipped, sessionId)
    for (text in skipped) {
        writer.log.repair(Repair(StepId.PROFILE_UPDATE.key, text))
    }
    val additions = ProfileAdditions(merged.applied, merged.confirmed, reply.observations, merged.redirected)
    return ProfileUpdate(merged.profile, additions)
}

// Asks the writer for additions and gives back its reply. [noAdditions] is the reply used when no try gives a usable
// one: the session is recorded anyway, from the first three steps' results.
private fun proposeAdditions(
    writer: PreparedWriter,
    profile: Profile,
    contextIssue: ContextIssue,
    conversation: Conversation,
    translation: Translation,
    noAdditions: ProfileUpdateReply,
): ProfileUpdateReply {
    // The "Allowed paths" section repeats the paths of APPENDABLE exactly, next to the template, because a path that is
    // invented or shortened is the most common mistake. It is built from APPENDABLE, so it can never drift from it.
    val allowedPaths = ArrayList<String>()
    for (entry in APPENDABLE.entries) {
        val path = entry.key
        val keyField = entry.value
        if (keyField == null) {
            allowedPaths.add("- $path (a string)")
        } else {
            allowedPaths.add("- $path (an object with \"$keyField\")")
        }
    }
    val sections = ArrayList<MessageSection>()
    sections.addAll(profileSections(profile))
    sections.add(MessageSection("Context", Json.stringify(contextIssue.toJson(), pretty = true)))
    sections.add(MessageSection("Conversation", Json.stringify(conversation.toJson(), pretty = true)))
    sections.add(MessageSection("Translation", Json.stringify(translation.toJson(), pretty = true)))
    sections.add(MessageSection("Allowed paths", allowedPaths.joinToString("\n")))
    // Examples of items in the learner's own language only, so the
    // writer sees how an item looks in the language it must write in.
    sections.add(MessageSection("Examples", profileExamplesFor(writer.prompts, profile.preferredLanguage)))

    // The key phrases are given to the reading of the reply: an addition to phrases_practicing must be one of them.
    val keyPhrases = ArrayList<String>()
    for (keyPhrase in translation.keyPhrases) {
        keyPhrases.add(keyPhrase.target)
    }

    val template: JsonObject = LinkedHashMap()
    template["additions"] = ArrayList<Any?>()
    template["observations"] = ""
    template["safety_note"] = ""
    val defaults = listOf(
        DefaultValue("additions", emptyList<Any?>()),
        DefaultValue("observations", ""),
        DefaultValue("safety_note", ""),
    )

    val request = WriterRequest(
        step = stepDefinition(StepId.PROFILE_UPDATE),
        sections = sections,
        template = template,
        defaults = defaults,
        rejected = emptyList(),
        fallback = { noAdditions },
        readReply = { replyJson, repairs -> ProfileUpdateReply.read(replyJson, keyPhrases, repairs) },
        ruleCheck = null,
        safetyGuard = null,
    )
    return askWriter(writer, request, profile)
}

/**
 * The profile update without a writer: the session of [contextIssue], [conversation] and [translation] is recorded in
 * [profile] with no additions, dated [today] and carrying [sessionId], and [reason] (why no writer wrote) is reported to
 * [log] as a Repair. The run uses it when no writer is set for the step or the writer cannot be opened, so the learner's
 * practice is always saved. Gives back the update.
 */
internal fun recordSessionWithoutWriter(
    profile: Profile,
    contextIssue: ContextIssue,
    conversation: Conversation,
    translation: Translation,
    today: LocalDate,
    sessionId: String,
    log: CallLog,
    reason: String,
): ProfileUpdate {
    log.repair(Repair(StepId.PROFILE_UPDATE.key, "$reason, so the session was recorded without additions"))
    val noAdditions = ProfileUpdateReply(emptyList(), "", "")
    val skipped = ArrayList<String>()
    val merged = mergeSession(profile, contextIssue, conversation, translation, noAdditions, today, skipped, sessionId)
    for (text in skipped) {
        log.repair(Repair(StepId.PROFILE_UPDATE.key, text))
    }
    val additions = ProfileAdditions(merged.applied, merged.confirmed, "", merged.redirected)
    return ProfileUpdate(merged.profile, additions)
}

/**
 * The examples of profile items for a learner whose own language is [learnerLanguage]: the block of
 * _profile_examples.md under "# en", "# es" or "# zh" (reviewed text, read from [prompts]), the English one for
 * a language that has none. Gives back the block's lines, without its heading.
 */
internal fun profileExamplesFor(prompts: PromptFolder, learnerLanguage: String): String {
    var code = languageCodeOfName(learnerLanguage)
    if (code == null) {
        code = ENGLISH_CODE
    }
    val blocks = HashMap<String, StringBuilder>()
    var current: StringBuilder? = null
    for (line in prompts.read("_profile_examples.md").lines()) {
        if (line.startsWith("# ")) {
            // A heading starts the block of the language it names.
            val block = StringBuilder()
            blocks[line.removePrefix("# ").trim()] = block
            current = block
        } else if (current != null && line.isNotBlank()) {
            current.append(line).append('\n')
        }
    }
    var chosen = blocks[code]
    if (chosen == null) {
        chosen = blocks[ENGLISH_CODE]
    }
    if (chosen == null) {
        return ""
    }
    return chosen.toString().trim()
}

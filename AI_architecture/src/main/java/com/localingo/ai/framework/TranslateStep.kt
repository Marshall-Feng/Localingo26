package com.localingo.ai.framework

// TranslateStep.kt
//
// What this file does: it runs the translation step: a writer translates the approved conversation into the target
// language, with the learner's main message in a simple and a fuller version and 2 to 4 key phrases. Nobody approves
// the translation, so the code checks it (checkTranslation): a wrong number of lines makes the step ask again, and
// small slips are put right.
//
// How it fits: RunOneStep.kt calls writeTranslation with the approved conversation. It says what to ask for; askWriter
// (AskWriter.kt) does the asking. The prompt is llm3_translate_conversation.md.

/** The most key phrases a translation keeps: fewer, better phrases are more useful than a pile of cards. */
private const val MAX_KEY_PHRASES: Int = 4

/**
 * Asks [writer] to translate the approved [conversation] for the learner of [profile], and gives back the checked
 * translation. [guard] is the safety guard (HarmfulWords.kt), null when there is nothing to guard.
 * Throws ModelException when no try gives a usable reply.
 */
internal fun writeTranslation(
    writer: PreparedWriter,
    conversation: Conversation,
    profile: Profile,
    guard: HarmfulWordsGuard?,
): Translation {
    val pronunciationStyle = pronunciationStyleOf(profile)
    // The codes of the learner's language and of the target ("en", "es", "zh"; null for another language), for the
    // language rules (LanguageRules.kt).
    val learnerCode = languageCodeOfName(profile.preferredLanguage)
    val targetCode = languageCodeOfName(profile.targetLanguage)
    val sections = ArrayList<MessageSection>()
    sections.addAll(profileSections(profile))
    sections.add(MessageSection("Conversation", Json.stringify(conversation.toJson(), pretty = true)))

    // The template already has one blank line for each turn, with the turn's speaker and text. That fixes how many
    // lines there are and who speaks them, which is where small models go wrong most often.
    val blankLines = ArrayList<TranslatedLine>()
    for (turn in conversation.turns) {
        blankLines.add(TranslatedLine(turn.speaker, turn.text, "", "", "", ""))
    }
    val template = Translation("", "", blankLines, emptyList(), emptyList(), emptyList(), "").toJson()
    val defaults = listOf(
        DefaultValue("versions", emptyList<Any?>()),
        DefaultValue("culture_notes", emptyList<String>()),
        DefaultValue("safety_note", ""),
    )

    val request = WriterRequest(
        step = stepDefinition(StepId.TRANSLATE),
        sections = sections,
        template = template,
        defaults = defaults,
        rejected = emptyList(),
        fallback = null,
        readReply = { replyJson, repairs ->
            // A pronunciation that came in several styles keeps the learner's one.
            pickPronunciationStyle(replyJson, "lines", pronunciationStyle, repairs)
            pickPronunciationStyle(replyJson, "versions", pronunciationStyle, repairs)
            // The labels of the key phrases and the optional parts of the versions may be missing: they are filled in
            // (and reported) before the reply is read.
            fillItemDefaults(replyJson, "key_phrases", listOf("function", "tone", "region"), repairs)
            fillItemDefaults(replyJson, "versions", listOf("pronunciation", "tone", "region"), repairs)
            val checked = checkTranslation(Translation.fromJson(replyJson), conversation, repairs)
            // Pronunciations of only "..." and a romanization repeated inside a line are tidied (no model call).
            val tidy = withTidyPronunciations(checked, targetCode, repairs)
            // Lines that are not in the target language make the reply unusable: it is asked for again, like a broken
            // reply, up to three tries in all.
            if (targetCode != null) {
                val problem = linesProblem(tidy, targetCode, profile.targetLanguage)
                if (problem != null) {
                    throw JsonException(problem)
                }
            }
            tidy
        },
        ruleCheck = null,
        // The safety guard (HarmfulWords.kt): a reply that repeats the learner's harmful words is asked for once more.
        safetyGuard = guard,
    )
    val translation = askWriter(writer, request, profile)

    // An explanation still in the wrong language is left out, so the learner never reads a note they cannot read.
    if (learnerCode == null) {
        return translation
    }
    val repairs = ArrayList<String>()
    val kept = withoutWrongLanguageExplanations(translation, learnerCode, repairs)
    for (text in repairs) {
        writer.log.repair(Repair(StepId.TRANSLATE.key, text))
    }
    return kept
}

/**
 * Checks and tidies a [translation] of [conversation], writing each repair to [repairs], and gives back the tidy
 * translation:
 * - It must have one line per turn, each with the turn's speaker; otherwise JsonException is thrown, which makes the
 *   step ask again.
 * - The "source" of each line is set to the approved turn text, so the writer cannot change it.
 * - A key phrase that does not appear word for word in a line is dropped, and so are the key phrases beyond the
 *   fourth.
 * - A version whose level is not "simple" or "fuller", that repeats a level, or that has no text is dropped.
 * - A tone that is not casual, neutral, polite or formal becomes empty.
 */
internal fun checkTranslation(
    translation: Translation,
    conversation: Conversation,
    repairs: MutableList<String>,
): Translation {
    val turns = conversation.turns
    if (translation.lines.size != turns.size) {
        throw JsonException(
            "\"lines\" must have one entry per conversation turn " +
                "(expected ${turns.size}, found ${translation.lines.size})",
        )
    }
    // Line number i must belong to the same speaker as turn number i.
    for (index in translation.lines.indices) {
        val line = translation.lines[index]
        if (line.speaker != turns[index].speaker) {
            throw JsonException(
                "\"lines[$index].speaker\" must be \"${turns[index].speaker}\" like turns[$index], " +
                    "found \"${line.speaker}\"",
            )
        }
    }

    // The key phrases. They are compared with the lines in normalized form, so capital letters, punctuation and
    // spacing do not matter.
    val normalizedLines = ArrayList<String>()
    for (line in translation.lines) {
        normalizedLines.add(normalizeText(line.target))
    }
    val keptKeyPhrases = ArrayList<KeyPhrase>()
    for (index in translation.keyPhrases.indices) {
        val phrase = translation.keyPhrases[index]
        val wanted = normalizeText(phrase.target)
        // An empty phrase would be "found" in every line, so it never counts.
        var found = false
        if (wanted.isNotEmpty()) {
            for (lineText in normalizedLines) {
                if (lineText.contains(wanted)) {
                    found = true
                }
            }
        }
        if (!found) {
            repairs.add("dropped key_phrases[$index] (${phrase.target}): it does not appear word for word in a line")
        } else if (keptKeyPhrases.size >= MAX_KEY_PHRASES) {
            repairs.add("dropped key_phrases[$index] (${phrase.target}): " +
                "only the first $MAX_KEY_PHRASES key phrases are kept")
        } else {
            val tone = cleanTone(phrase.tone, "key_phrases[$index]", repairs)
            // "copy" makes a new KeyPhrase with the same fields, except the ones named.
            keptKeyPhrases.add(phrase.copy(tone = tone))
        }
    }

    // The versions of the learner's main message.
    val keptVersions = ArrayList<Version>()
    for (index in translation.versions.indices) {
        val version = translation.versions[index]
        // The level is compared without capital letters or spaces, and kept in that plain form.
        val level = version.level.trim().lowercase()
        var problem: String? = null
        if (level !in VERSION_LEVELS) {
            problem = "its level \"${version.level}\" is not simple or fuller"
        } else if (hasVersionLevel(keptVersions, level)) {
            problem = "there is already a $level version"
        } else if (version.target.isBlank()) {
            problem = "it has no text"
        }
        if (problem != null) {
            repairs.add("dropped versions[$index]: $problem")
        } else {
            val tone = cleanTone(version.tone, "versions[$index]", repairs)
            keptVersions.add(version.copy(level = level, tone = tone))
        }
    }

    // Each line's source becomes the approved turn text.
    val checkedLines = ArrayList<TranslatedLine>()
    for (index in translation.lines.indices) {
        checkedLines.add(translation.lines[index].copy(source = turns[index].text))
    }
    return translation.copy(lines = checkedLines, keyPhrases = keptKeyPhrases, versions = keptVersions)
}

// True when [versions] already has a version of the level [level].
private fun hasVersionLevel(versions: List<Version>, level: String): Boolean {
    for (version in versions) {
        if (version.level == level) {
            return true
        }
    }
    return false
}

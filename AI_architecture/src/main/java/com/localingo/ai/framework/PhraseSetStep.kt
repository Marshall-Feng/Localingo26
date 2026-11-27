package com.localingo.ai.framework

// PhraseSetStep.kt
//
// What this file does: it runs the one step of the phrase set workflow: a writer writes three phrases to practice
// before a moment that comes again and again, for a goal, a role or a place of the profile (even on days without a
// check-in). The code then drops the phrases that cannot be kept (tidyPhraseSet).
//
// How it fits: RunOneStep.kt calls writePhraseSet with the run's Focus. It says what to ask for; askWriter
// (AskWriter.kt) does the asking. The prompt is llm5_phrase_set.md.

/**
 * Asks [writer] for a phrase set of PHRASE_SET_SIZE phrases for [focus], none of which the learner of [profile] already
 * has (their phrases_mastered and phrases_practicing). [rejections] are earlier sets the learner turned down ("new
 * set"), so the writer chooses other moments and other phrases for the same focus. A reply that is only slightly wrong
 * is put right and reported as a repair, never asked again (see [tidyPhraseSet]); a reply with no phrase left is asked
 * again like any other reply that cannot be used. Throws ModelException when no try works.
 */
internal fun writePhraseSet(
    writer: PreparedWriter,
    focus: Focus,
    profile: Profile,
    rejections: List<Rejection<PhraseSet>>,
): PhraseSet {
    // The "Focus" section starts with the kind on one line, then the entry from the profile, as the prompt describes.
    val sections = ArrayList<MessageSection>()
    sections.addAll(profileSections(profile))
    sections.add(MessageSection("Focus", "Kind: ${focus.kind}\n" + Json.stringify(focus.item, pretty = true)))
    sections.addAll(rejectionSections(writer.prompts, rejections, { set -> set.toJson() }))

    // The code of the learner's language ("en", "es", "zh"; null for another), for the language rules (LanguageRules.kt).
    val learnerCode = languageCodeOfName(profile.preferredLanguage)

    // What the learner already has, in the form phrases are compared in.
    val known = HashSet<String>()
    for (listName in listOf("phrases_mastered", "phrases_practicing")) {
        val list = profile.json.valueAtPath("target_language.vocabulary.$listName")
        if (list is List<*>) {
            for (item in list) {
                if (item is String) {
                    known.add(normalizeText(item))
                }
            }
        }
    }

    val rejected = ArrayList<PhraseSet>()
    for (rejection in rejections) {
        rejected.add(rejection.output)
    }
    val request = WriterRequest(
        step = stepDefinition(StepId.PHRASE_SET),
        sections = sections,
        template = PhraseSet("", emptyList(), "").toJson(),
        defaults = listOf(DefaultValue("safety_note", "")),
        rejected = rejected,
        fallback = null,
        readReply = { replyJson, repairs ->
            // A pronunciation that came in several styles keeps the learner's one.
            pickPronunciationStyle(replyJson, "phrases", pronunciationStyleOf(profile), repairs)
            fillItemDefaults(replyJson, "phrases", listOf("pronunciation", "function", "tone"), repairs)
            tidyPhraseSet(PhraseSet.fromJson(replyJson), known, repairs)
        },
        ruleCheck = null,
        safetyGuard = null,
    )
    val set = askWriter(writer, request, profile)

    // A usage still in the wrong language is left out, and a pronunciation of only "..." too. A meaning always stays:
    // a phrase with no meaning cannot be practiced.
    val repairs = ArrayList<String>()
    val kept = withoutWrongLanguageUsages(set, learnerCode, repairs)
    for (text in repairs) {
        writer.log.repair(Repair(StepId.PHRASE_SET.key, text))
    }
    return kept
}


/**
 * Drops the phrases of [set] that cannot be kept and writes each drop to [repairs]: a phrase with no text, one the
 * learner already has ([known], in the form of normalizeText), a repeat of an earlier phrase of the set, and any
 * phrase beyond the PHRASE_SET_SIZE-th. A tone that is not one of the four becomes empty. Gives back the tidy set.
 * Throws JsonException, which makes the step ask again with the problem stated, when no phrase is left.
 */
internal fun tidyPhraseSet(set: PhraseSet, known: Set<String>, repairs: MutableList<String>): PhraseSet {
    val seen = HashSet<String>()
    val kept = ArrayList<Phrase>()
    for (index in set.phrases.indices) {
        val phrase = set.phrases[index]
        val plain = normalizeText(phrase.target)
        var problem: String? = null
        if (plain.isEmpty()) {
            problem = "it has no text"
        } else if (plain in known) {
            problem = "the learner already has it"
        } else if (!seen.add(plain)) {
            // "add" gives false when the phrase was already in the set of phrases seen.
            problem = "it repeats an earlier phrase of the set"
        } else if (kept.size >= PHRASE_SET_SIZE) {
            problem = "only the first $PHRASE_SET_SIZE phrases are kept"
        }
        if (problem != null) {
            repairs.add("dropped phrases[$index] (${phrase.target}): $problem")
        } else {
            val tone = cleanTone(phrase.tone, "phrases[$index]", repairs)
            kept.add(phrase.copy(tone = tone))
        }
    }
    if (kept.isEmpty()) {
        throw JsonException(
            "\"phrases\" has no usable phrase: each one is empty, already known to the learner or a repeat",
        )
    }
    return set.copy(phrases = kept)
}

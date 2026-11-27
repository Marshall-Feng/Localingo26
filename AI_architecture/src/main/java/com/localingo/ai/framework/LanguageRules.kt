package com.localingo.ai.framework

// LanguageRules.kt
//
// What this file does: it holds the language rules of the translation and the phrase set that a model can break, and
// what the code does about each. The prompts already state the rules: explanations are in the learner's own language
// ("## Write in"), practice lines are in the target language. The six-pair check on Gemma 4 E2B found them
// broken: explanations in Chinese for English and Spanish speakers, a translation left in Spanish for a Spanish
// speaker learning English, pronunciations of only "..." and pinyin repeated in brackets inside a Chinese line.
// - With no new words to the model: a pronunciation with no letters becomes empty; a romanization repeated in brackets
// at the end of a target line is taken off; an explanation surely in the wrong language is left out, so the learner
// sees no note rather than one they cannot read.
// - A phrase's meaning always stays, even in the wrong language (a key phrase of the translation, a phrase of a phrase
// set): a phrase with no meaning cannot be practiced. The six-pair run of left a Chinese speaker learning
// Spanish with three phrases and no meanings, because Gemma wrote them in English (manager).
// - A translation whose lines are not in the target language is unusable: it is asked for again like a broken reply
// (up to three tries in all, then the step fails with the usual problem page). The design uses this as
// the only language retry: "Only the untranslated one".
//
// How it fits: TranslateStep.kt and PhraseSetStep.kt call these functions; askWriter (AskWriter.kt) does the asking.
// The language of a text is told by TextLanguage.kt; a text it cannot be sure about is always left alone.

/**
 * [translation] without the explanations that are surely not in the learner's language [learnerCode]: such a note,
 * gloss or usage becomes empty, and such a grammar point or culture note is left out. A key phrase's meaning stays,
 * whatever its language. Each drop is written to [repairs]. A translation with nothing in the wrong language is given
 * back unchanged.
 */
internal fun withoutWrongLanguageExplanations(
    translation: Translation,
    learnerCode: String,
    repairs: MutableList<String>,
): Translation {
    val lines = ArrayList<TranslatedLine>()
    for (index in translation.lines.indices) {
        var line = translation.lines[index]
        if (isSurelyNotIn(line.notes, learnerCode)) {
            repairs.add("lines[$index].notes are not in the learner's language, so they were left out")
            line = line.copy(notes = "")
        }
        if (isSurelyNotIn(line.literal, learnerCode)) {
            repairs.add("lines[$index].literal is not in the learner's language, so it was left out")
            line = line.copy(literal = "")
        }
        lines.add(line)
    }
    val phrases = ArrayList<KeyPhrase>()
    for (index in translation.keyPhrases.indices) {
        var phrase = translation.keyPhrases[index]
        // The meaning is not checked: a key phrase with no meaning cannot be practiced.
        if (isSurelyNotIn(phrase.usage, learnerCode)) {
            repairs.add("key_phrases[$index].usage is not in the learner's language, so it was left out")
            phrase = phrase.copy(usage = "")
        }
        phrases.add(phrase)
    }
    val grammar = ArrayList<GrammarPoint>()
    for (index in translation.grammarPoints.indices) {
        val point = translation.grammarPoints[index]
        if (isSurelyNotIn(point.explanation, learnerCode)) {
            repairs.add("grammar_points[$index] is not in the learner's language, so it was left out")
        } else {
            grammar.add(point)
        }
    }
    val culture = ArrayList<String>()
    for (index in translation.cultureNotes.indices) {
        val note = translation.cultureNotes[index]
        if (isSurelyNotIn(note, learnerCode)) {
            repairs.add("culture_notes[$index] is not in the learner's language, so it was left out")
        } else {
            culture.add(note)
        }
    }
    return translation.copy(lines = lines, keyPhrases = phrases, grammarPoints = grammar, cultureNotes = culture)
}

/**
 * The problem of a [translation] whose lines are surely not in the target language [targetCode] (named
 * [targetName]), or null: then the step was not translated, and the reply cannot be used.
 */
internal fun linesProblem(translation: Translation, targetCode: String, targetName: String): String? {
    val wrong = ArrayList<Int>()
    for (index in translation.lines.indices) {
        if (isSurelyNotIn(translation.lines[index].target, targetCode)) {
            wrong.add(index + 1)
        }
    }
    if (wrong.isEmpty()) {
        return null
    }
    var verb = "are"
    if (wrong.size == 1) {
        verb = "is"
    }
    return numbered("line", wrong) + " $verb not in ${plainName(targetName)}, the target language under " +
        "\"## Target language\""
}

/**
 * [translation] with its pronunciations tidied (each repair is written to [repairs]): a pronunciation with no letters
 * (the template's "...") becomes empty, and a romanization repeated in brackets at the end of a line's target (the
 * same as its pronunciation, or, for a Chinese target, any bracket with no Chinese character) is taken off the target.
 */
internal fun withTidyPronunciations(
    translation: Translation,
    targetCode: String?,
    repairs: MutableList<String>,
): Translation {
    val lines = ArrayList<TranslatedLine>()
    for (index in translation.lines.indices) {
        var line = translation.lines[index]
        if (line.pronunciation.isNotEmpty() && !hasLetter(line.pronunciation)) {
            repairs.add("lines[$index].pronunciation \"${line.pronunciation}\" has no letters, so it was left out")
            line = line.copy(pronunciation = "")
        }
        val target = withoutRepeatedRomanization(line.target, line.pronunciation, targetCode)
        if (target != line.target) {
            repairs.add("lines[$index].target repeated its romanization in brackets, so that part was taken off")
            line = line.copy(target = target)
        }
        lines.add(line)
    }
    val versions = ArrayList<Version>()
    for (index in translation.versions.indices) {
        var version = translation.versions[index]
        if (version.pronunciation.isNotEmpty() && !hasLetter(version.pronunciation)) {
            repairs.add("versions[$index].pronunciation has no letters, so it was left out")
            version = version.copy(pronunciation = "")
        }
        versions.add(version)
    }
    return translation.copy(lines = lines, versions = versions)
}

/**
 * [set] with the usages that are surely not in the learner's language [learnerCode] left out (each drop written to
 * [repairs]), and with pronunciations of no letters made empty. A phrase's meaning stays, whatever its language: a
 * phrase with no meaning cannot be practiced.
 */
internal fun withoutWrongLanguageUsages(
    set: PhraseSet,
    learnerCode: String?,
    repairs: MutableList<String>,
): PhraseSet {
    val phrases = ArrayList<Phrase>()
    for (index in set.phrases.indices) {
        var phrase = set.phrases[index]
        if (learnerCode != null && isSurelyNotIn(phrase.usage, learnerCode)) {
            repairs.add("phrases[$index].usage is not in the learner's language, so it was left out")
            phrase = phrase.copy(usage = "")
        }
        if (phrase.pronunciation.isNotEmpty() && !hasLetter(phrase.pronunciation)) {
            repairs.add("phrases[$index].pronunciation has no letters, so it was left out")
            phrase = phrase.copy(pronunciation = "")
        }
        phrases.add(phrase)
    }
    return set.copy(phrases = phrases)
}

// [target] without a romanization repeated in brackets at its end: the bracket is taken off when its words are the
// same as [pronunciation]'s, or, for a Chinese target ([targetCode] "zh"), when it has no Chinese character.
private fun withoutRepeatedRomanization(target: String, pronunciation: String, targetCode: String?): String {
    val trimmed = target.trim()
    if (!trimmed.endsWith(")")) {
        return target
    }
    val open = trimmed.lastIndexOf('(')
    if (open <= 0) {
        return target
    }
    val inside = trimmed.substring(open + 1, trimmed.length - 1)
    val before = trimmed.substring(0, open).trim()
    val samePronunciation = pronunciation.isNotBlank() && normalizeText(inside) == normalizeText(pronunciation)
    val chineseRomanization = targetCode == CHINESE_CODE && hasChineseCharacter(before) &&
        !hasChineseCharacter(inside) && hasLetter(inside)
    if (before.isNotEmpty() && (samePronunciation || chineseRomanization)) {
        return before
    }
    return target
}

// "line 2", "lines 1 and 3" or "phrases 1, 2 and 3", from the word [singular] and the [numbers].
private fun numbered(singular: String, numbers: List<Int>): String {
    if (numbers.size == 1) {
        return "$singular ${numbers[0]}"
    }
    val text = StringBuilder()
    text.append(singular).append("s ")
    for (index in numbers.indices) {
        if (index > 0 && index == numbers.size - 1) {
            text.append(" and ")
        } else if (index > 0) {
            text.append(", ")
        }
        text.append(numbers[index])
    }
    return text.toString()
}

// [name] without a note in brackets: "Chinese (Mandarin)" becomes "Chinese".
private fun plainName(name: String): String {
    val bracket = name.indexOf(" (")
    if (bracket >= 0) {
        return name.substring(0, bracket)
    }
    return name.trim()
}

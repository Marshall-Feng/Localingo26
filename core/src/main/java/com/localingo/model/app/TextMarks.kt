package com.localingo.model.app

// TextMarks.kt
//
// What this file does: it finds the keyword highlights of a text: in a text of the language being learned, the key phrases of this talk that the learner does not keep yet
// ("new phrase") and the phrases the learner already keeps ("you know this"); in a text of the learner's own language,
// the words of the language being learned ("language word"). Every mark comes from data the app already holds, found
// word for word, so the same text always gets the same marks; no model is asked. A mark is only a place in the text:
// the words never change. Sometimes the highlight could go wrong, that is
// acceptable"): so every phrase of the learner is looked for, one word of the learned language counts, and a small
// list of keywords of the learned language (question words, "you", "not") is marked too ("keyword").
//
// How it fits: a presenter makes a Highlights with highlightsOf (or none, when the learner turned "Highlight key words"
// off) and puts it in its state; the screen asks targetMarks or ownLanguageMarks for each text it draws and turns the
// marks into colors and underlines (the app's MarkedText.kt). The buttons named in the app's own words are not found
// here: they are marked by hand in the string files.

import com.localingo.ai.framework.Translation
import java.text.Normalizer

/** What a mark says about the letters under it. */
enum class MarkRole { NEW_PHRASE, KNOWN_PHRASE, LANGUAGE_WORD, KEYWORD }

/** One mark: the letters of a text from [start] (included) to [end] (not included), and its [role]. */
data class TextMark(val start: Int, val end: Int, val role: MarkRole)

/**
 * What the marks of one screen are found from:
 * - [newPhrases]: the phrases this talk offers that the learner does not keep yet (its key phrases and the two versions
 *   of the learner's main message), and the learner's other phrases of the language that are not kept (waiting or
 *   skipped);
 * - [keptPhrases]: the texts of the phrases the learner keeps, in the language being learned;
 * - [lines]: the lines of this talk in the language being learned (empty before there is a translation);
 * - [language]: the key of the language being learned ("spanish"), which chooses its keyword list ("" for none).
 */
data class Highlights(
    val newPhrases: List<String>,
    val keptPhrases: List<String>,
    val lines: List<String>,
    val language: String = "",
)

/**
 * The highlights for a screen of the language with the key [language]: the learner's kept [phrases] of that language,
 * and, when there is one, what the [translation] of the check-in [checkInId] offers. A phrase kept from this same
 * check-in still counts as this talk's (the practice keeps them when it starts); a key phrase the learner kept from
 * somewhere else counts as known, not new, as the drafts do (a phrase already kept is not drafted again).
 */
fun highlightsOf(
    phrases: List<PhraseItem>,
    language: String,
    translation: Translation?,
    checkInId: String,
): Highlights {
    // 1. The kept phrases of this language, each by the text of its chosen version, except this check-in's own.
    val kept = ArrayList<String>()
    val keptForms = HashSet<String>()
    for (phrase in phrases) {
        val fromThisCheckIn = phrase.source.kind == SourceKind.CHECK_IN && phrase.source.id == checkInId
        if (phrase.status == PhraseStatus.KEPT && phrase.language == language && phrase.text.isNotBlank() &&
            !fromThisCheckIn) {
            kept.add(phrase.text)
            keptForms.add(comparableForm(phrase.text))
        }
    }
    // 2. What this talk offers (the versions of the main message and the key phrases), then every other phrase of the
    // learner in this language that is not kept (waiting or skipped; a reported one is left out), each once and
    // without the kept ones.
    val offered = ArrayList<String>()
    val lines = ArrayList<String>()
    if (translation != null) {
        for (version in translation.versions) {
            offered.add(version.target)
        }
        for (keyPhrase in translation.keyPhrases) {
            offered.add(keyPhrase.target)
        }
        for (line in translation.lines) {
            lines.add(line.target)
        }
    }
    for (phrase in phrases) {
        val waitingOrSkipped = phrase.status == PhraseStatus.NEW || phrase.status == PhraseStatus.SKIPPED
        if (waitingOrSkipped && phrase.language == language) {
            for (version in phrase.versions) {
                offered.add(version.text)
            }
        }
    }
    val newPhrases = ArrayList<String>()
    val newForms = HashSet<String>()
    for (text in offered) {
        val form = comparableForm(text)
        if (form.isNotEmpty() && !keptForms.contains(form) && newForms.add(form)) {
            newPhrases.add(text)
        }
    }
    return Highlights(newPhrases, kept, lines, language)
}

/**
 * The highlights for a screen of the language with the key [language], as highlightsOf makes them from [store]'s
 * phrases, or null when the learner turned "Highlight key words" off. [translation] and [checkInId] are the check-in
 * the screen shows ("" and null when it shows none).
 */
fun highlightsFor(store: AppStore, language: String, translation: Translation?, checkInId: String): Highlights? {
    if (!store.settings.highlights) {
        return null
    }
    return highlightsOf(store.phrases, language, translation, checkInId)
}

/** The highlights for a screen of [store]'s active language that shows no check-in, or null when they are off. */
fun highlightsForActiveLanguage(store: AppStore): Highlights? {
    var language = store.activeLanguage
    if (language == null) {
        language = ""
    }
    return highlightsFor(store, language, null, "")
}

/**
 * The marks of [text], a text in the language being learned. [isItem]: the text is itself one phrase (a phrase card),
 * so a phrase that is the whole text is not marked (the card would turn all one color); the other phrases inside it
 * are. Then the keywords of the language's list. The marks never overlap: a new phrase comes
 * first, then kept phrases, the longest first, then keywords.
 */
fun targetMarks(text: String, highlights: Highlights, isItem: Boolean): List<TextMark> {
    // A text that is not in the composed form (NFC) would put the marks on the wrong letters: it gets none.
    if (!Normalizer.isNormalized(text, Normalizer.Form.NFC)) {
        return emptyList()
    }
    val found = ArrayList<TextMark>()
    val wholeText = comparableForm(text)
    for (phrase in highlights.newPhrases) {
        // On a phrase card, the card's own phrase is not marked.
        if (isItem && comparableForm(phrase) == wholeText) {
            continue
        }
        for (span in placesOf(phrase, text)) {
            found.add(TextMark(span.first, span.second, MarkRole.NEW_PHRASE))
        }
    }
    for (phrase in highlights.keptPhrases) {
        // On a phrase card, the card's own phrase is not marked as known.
        if (isItem && comparableForm(phrase) == wholeText) {
            continue
        }
        for (span in placesOf(phrase, text)) {
            found.add(TextMark(span.first, span.second, MarkRole.KNOWN_PHRASE))
        }
    }
    found.addAll(keywordMarks(text, highlights.language))
    return withoutOverlaps(found)
}

/**
 * The marks of [text], a text in the learner's own language (a tip, a meaning, what Gallito understood): the words of
 * the language being learned inside it. Two rules, both word for word:
 * - when [text] is written in another script than the language being learned (Chinese about Spanish, English about
 * Japanese), every run of the learned language's script is such a word; a run that touches a digit ("B1", a level) is
 * not;
 * - when both are written in the same script (English about Spanish), a run of whole words counts only when the same
 * words appear in this talk's lines or in one of the learner's phrases; one word alone needs four letters or more
 *.
 */
fun ownLanguageMarks(text: String, highlights: Highlights): List<TextMark> {
    if (!Normalizer.isNormalized(text, Normalizer.Form.NFC)) {
        return emptyList()
    }
    // 1. Which script the language being learned is written in, from the texts the app has in it.
    val learnedTexts = ArrayList<String>()
    learnedTexts.addAll(highlights.lines)
    learnedTexts.addAll(highlights.keptPhrases)
    learnedTexts.addAll(highlights.newPhrases)
    // Before a translation, a new learner has no such text yet (the first focus page): the language's own script then.
    var learnedScript = mainScriptOf(learnedTexts)
    if (learnedScript == null) {
        learnedScript = scriptOfLanguage(highlights.language)
    }
    if (learnedScript == null) {
        return emptyList()
    }
    // 2. The rule that fits: the text is in another script when it has letters of a script other than the learned
    // one (two or more, so one stray letter does not decide). Counting letters would mislead: a short Chinese tip
    // about Spanish, with "que" and "manana" (in their accents) among a few Chinese characters, has more Latin letters
    // than Chinese characters.
    if (lettersOutsideScript(text, learnedScript) >= 2) {
        return runsOfScript(text, learnedScript)
    }
    return wordsFoundIn(text, learnedTexts)
}

// The script the language with the key [language] is written in, by a name inside the key ("mandarin_chinese" is
// Chinese characters), or null for a language the app does not know.
private fun scriptOfLanguage(language: String): Script? {
    val key = language.lowercase()
    if (key.contains("chinese") || key.contains("mandarin") || key.contains("japanese")) {
        return Script.CJK
    }
    if (key.contains("spanish") || key.contains("english")) {
        return Script.LATIN
    }
    return null
}

// How many letters of [text] belong to a script other than [script] (characters of no script are not counted).
private fun lettersOutsideScript(text: String, script: Script): Int {
    var count = 0
    var index = 0
    while (index < text.length) {
        val codePoint = text.codePointAt(index)
        val letterScript = scriptOf(codePoint)
        if (letterScript != null && letterScript != script) {
            count = count + 1
        }
        index = index + Character.charCount(codePoint)
    }
    return count
}

// ---------------------------------------------------------------------------------------------------------------
// Comparing texts word for word.

// The comparable form of a text with, for each of its letters, where that letter is in the original text.
private class Comparable(val form: String, val placeInOriginal: List<Int>)

// The comparable form of [original], as normalizeText makes it (lower case, punctuation removed in any script, every
// run of spaces one space, none at the ends), and where each of its letters came from. [original] is in NFC already.
private fun comparableWithPlaces(original: String): Comparable {
    val form = StringBuilder()
    val places = ArrayList<Int>()
    var lastWasSpace = true
    for (index in original.indices) {
        val letter = original[index]
        if (isPunctuation(letter)) {
            continue
        }
        if (Character.isWhitespace(letter) || Character.isSpaceChar(letter)) {
            // A run of spaces becomes one space, and none is kept at the start.
            if (!lastWasSpace) {
                form.append(' ')
                places.add(index)
            }
            lastWasSpace = true
            continue
        }
        // A letter in lower case may be more than one letter ("I" with a dot becomes two); each points back here.
        val lowerCase = letter.lowercase()
        for (part in lowerCase) {
            form.append(part)
            places.add(index)
        }
        lastWasSpace = false
    }
    // No space at the end.
    while (form.isNotEmpty() && form[form.length - 1] == ' ') {
        form.deleteCharAt(form.length - 1)
        places.removeAt(places.size - 1)
    }
    return Comparable(form.toString(), places)
}

// The comparable form of [text] alone.
private fun comparableForm(text: String): String {
    val composed = Normalizer.normalize(text, Normalizer.Form.NFC)
    return comparableWithPlaces(composed).form
}

// True for a punctuation character of any script: the Unicode class P, the same class normalizeText removes.
private fun isPunctuation(letter: Char): Boolean {
    val type = Character.getType(letter).toByte()
    if (type == Character.CONNECTOR_PUNCTUATION || type == Character.DASH_PUNCTUATION) {
        return true
    }
    if (type == Character.START_PUNCTUATION || type == Character.END_PUNCTUATION) {
        return true
    }
    if (type == Character.INITIAL_QUOTE_PUNCTUATION || type == Character.FINAL_QUOTE_PUNCTUATION) {
        return true
    }
    return type == Character.OTHER_PUNCTUATION
}

// Every place of [phrase] in [text], word for word in the comparable form, as (start, end) in [text]. A phrase that
// starts or ends with a letter of a spaced script (Latin, Cyrillic, ...) must match whole words there; Chinese and
// Japanese have no spaces, so a phrase matches anywhere. The mark keeps the phrase's own opening and closing marks
// (the inverted question mark and "?") when the text has them right there.
private fun placesOf(phrase: String, text: String): List<Pair<Int, Int>> {
    val places = ArrayList<Pair<Int, Int>>()
    val wanted = comparableForm(phrase)
    if (wanted.isEmpty()) {
        return places
    }
    val haystack = comparableWithPlaces(text)
    val form = haystack.form
    var from = 0
    while (true) {
        val at = form.indexOf(wanted, from)
        if (at < 0) {
            break
        }
        val end = at + wanted.length
        // A match may not cut a word of a spaced script in two.
        var cutsWord = false
        if (at > 0 && isSpacedWordLetter(wanted[0]) && isSpacedWordLetter(form[at - 1])) {
            cutsWord = true
        }
        if (end < form.length && isSpacedWordLetter(wanted[wanted.length - 1]) && isSpacedWordLetter(form[end])) {
            cutsWord = true
        }
        if (!cutsWord) {
            var start = haystack.placeInOriginal[at]
            var stop = haystack.placeInOriginal[end - 1] + 1
            // Keep the phrase's own opening mark (an inverted "?" or "!") and closing mark ("?", "!") when they are
            // right there.
            val trimmed = phrase.trim()
            if (trimmed.isNotEmpty()) {
                val first = trimmed[0]
                val last = trimmed[trimmed.length - 1]
                if (isPunctuation(first) && start > 0 && text[start - 1] == first) {
                    start = start - 1
                }
                if (isPunctuation(last) && stop < text.length && text[stop] == last) {
                    stop = stop + 1
                }
            }
            places.add(Pair(start, stop))
        }
        from = at + 1
    }
    return places
}

// True for a letter or digit of a script written with spaces between words (not Chinese, Japanese or Thai).
private fun isSpacedWordLetter(letter: Char): Boolean {
    if (!Character.isLetterOrDigit(letter)) {
        return false
    }
    val script = scriptOf(letter.code)
    return script != Script.CJK && script != Script.OTHER_UNSPACED
}

// The marks that do not overlap: the new phrases first, then the kept ones, then language words; among marks of one
// kind, the longer first, then the one that starts earlier. The result is in the order of the text.
private fun withoutOverlaps(found: List<TextMark>): List<TextMark> {
    val ordered = ArrayList<TextMark>(found)
    ordered.sortWith({ first, second -> compareForChoice(first, second) })
    val kept = ArrayList<TextMark>()
    for (mark in ordered) {
        var overlaps = false
        for (other in kept) {
            if (mark.start < other.end && other.start < mark.end) {
                overlaps = true
            }
        }
        if (!overlaps) {
            kept.add(mark)
        }
    }
    kept.sortWith({ first, second -> first.start - second.start })
    return kept
}

// Which of two marks is chosen first: the role (in the order of MarkRole), then the longer, then the earlier.
private fun compareForChoice(first: TextMark, second: TextMark): Int {
    if (first.role != second.role) {
        return first.role.ordinal - second.role.ordinal
    }
    val firstLength = first.end - first.start
    val secondLength = second.end - second.start
    if (firstLength != secondLength) {
        return secondLength - firstLength
    }
    return first.start - second.start
}

// ---------------------------------------------------------------------------------------------------------------
// Scripts.

// The kinds of script the rules tell apart. CJK is Chinese characters and Japanese kana; OTHER_UNSPACED is Thai, Lao,
// Khmer and Myanmar, also written without spaces.
private enum class Script { LATIN, CJK, HANGUL, CYRILLIC, GREEK, ARABIC, HEBREW, DEVANAGARI, OTHER_UNSPACED, OTHER }

// The kind of script of the character [codePoint], or null for one that belongs to no script (a digit, a space, a mark
// of punctuation, an accent that joins the letter before it).
private fun scriptOf(codePoint: Int): Script? {
    // The long vowel mark and the repeat mark of Japanese belong to the text around them.
    if (codePoint == 0x30FC || codePoint == 0x3005) {
        return Script.CJK
    }
    val unicodeScript = Character.UnicodeScript.of(codePoint)
    return when (unicodeScript) {
        Character.UnicodeScript.LATIN -> Script.LATIN
        Character.UnicodeScript.HAN, Character.UnicodeScript.HIRAGANA, Character.UnicodeScript.KATAKANA -> Script.CJK
        Character.UnicodeScript.HANGUL -> Script.HANGUL
        Character.UnicodeScript.CYRILLIC -> Script.CYRILLIC
        Character.UnicodeScript.GREEK -> Script.GREEK
        Character.UnicodeScript.ARABIC -> Script.ARABIC
        Character.UnicodeScript.HEBREW -> Script.HEBREW
        Character.UnicodeScript.DEVANAGARI -> Script.DEVANAGARI
        Character.UnicodeScript.THAI, Character.UnicodeScript.LAO, Character.UnicodeScript.KHMER,
        Character.UnicodeScript.MYANMAR -> Script.OTHER_UNSPACED
        Character.UnicodeScript.COMMON, Character.UnicodeScript.INHERITED -> null
        else -> Script.OTHER
    }
}

// The script most of the letters of [texts] are written in, or null when they have no letters.
private fun mainScriptOf(texts: List<String>): Script? {
    val counts = HashMap<Script, Int>()
    for (text in texts) {
        var index = 0
        while (index < text.length) {
            val codePoint = text.codePointAt(index)
            val script = scriptOf(codePoint)
            if (script != null) {
                val before = counts[script]
                if (before == null) {
                    counts[script] = 1
                } else {
                    counts[script] = before + 1
                }
            }
            index = index + Character.charCount(codePoint)
        }
    }
    var best: Script? = null
    var bestCount = 0
    for (entry in counts.entries) {
        if (entry.value > bestCount) {
            best = entry.key
            bestCount = entry.value
        }
    }
    return best
}

// The marks of rule 1: every run of [script] in [text]. For a spaced script a run may hold several words joined by one
// space, an apostrophe or a hyphen ("take it in"); a run that touches a digit is left out.
private fun runsOfScript(text: String, script: Script): List<TextMark> {
    val marks = ArrayList<TextMark>()
    val spaced = script != Script.CJK && script != Script.OTHER_UNSPACED
    var index = 0
    while (index < text.length) {
        val codePoint = text.codePointAt(index)
        if (scriptOf(codePoint) != script) {
            index = index + Character.charCount(codePoint)
            continue
        }
        // A run starts here: take letters of the script, accents that join them, and (in a spaced script) one joining
        // character between two words.
        val start = index
        var end = index
        var cursor = index
        while (cursor < text.length) {
            val next = text.codePointAt(cursor)
            val nextScript = scriptOf(next)
            val joiningAccent = nextScript == null && Character.getType(next) == Character.NON_SPACING_MARK.toInt()
            if (nextScript == script || joiningAccent) {
                cursor = cursor + Character.charCount(next)
                end = cursor
                continue
            }
            val joins = next == ' '.code || next == '\''.code || next == 0x2019 || next == '-'.code
            if (spaced && joins && cursor + 1 < text.length && scriptOf(text.codePointAt(cursor + 1)) == script) {
                cursor = cursor + 1
                continue
            }
            break
        }
        // A run next to a digit is a code or a level ("B1", "A2"), not a word.
        val digitBefore = start > 0 && Character.isDigit(text[start - 1])
        val digitAfter = end < text.length && Character.isDigit(text[end])
        if (!digitBefore && !digitAfter) {
            marks.add(TextMark(start, end, MarkRole.LANGUAGE_WORD))
        }
        index = end
    }
    return marks
}

// The marks of rule 2: runs of two or more whole words of [text], the longest first, whose comparable form appears as
// whole words in one of [learnedTexts]. Words joined only by spaces make a run.
private fun wordsFoundIn(text: String, learnedTexts: List<String>): List<TextMark> {
    // 1. The learned texts in comparable form, with a space at each end so whole words can be looked for.
    val sources = ArrayList<String>()
    for (learned in learnedTexts) {
        sources.add(" " + comparableForm(learned) + " ")
    }
    // 2. The words of the text: runs of letters, accents and inner apostrophes.
    val starts = ArrayList<Int>()
    val ends = ArrayList<Int>()
    var index = 0
    while (index < text.length) {
        if (!isWordPart(text[index])) {
            index = index + 1
            continue
        }
        val start = index
        while (index < text.length && isWordPart(text[index])) {
            index = index + 1
        }
        starts.add(start)
        ends.add(index)
    }
    // 3. From each word, the longest run of words found in a source (one word alone only with four letters or more);
    // the next search starts after it.
    val marks = ArrayList<TextMark>()
    var first = 0
    while (first < starts.size) {
        var next = first + 1
        var last = starts.size - 1
        while (last >= first) {
            val start = starts[first]
            val end = ends[last]
            val longEnough = last > first || comparableForm(text.substring(start, end)).length >= 4
            if (longEnough && onlySpacesBetweenWords(text, starts, ends, first, last)) {
                val wanted = " " + comparableForm(text.substring(start, end)) + " "
                var found = false
                for (source in sources) {
                    if (source.contains(wanted)) {
                        found = true
                    }
                }
                if (found) {
                    marks.add(TextMark(start, end, MarkRole.LANGUAGE_WORD))
                    next = last + 1
                    break
                }
            }
            last = last - 1
        }
        first = next
    }
    return marks
}

// True for a letter, an accent that joins a letter, or an apostrophe inside a word ("what's").
private fun isWordPart(letter: Char): Boolean {
    if (Character.isLetter(letter)) {
        return true
    }
    if (Character.getType(letter) == Character.NON_SPACING_MARK.toInt()) {
        return true
    }
    return letter == '\'' || letter == '\u2019'
}

// True when the words number [first] to [last] of [text] are separated only by spaces.
private fun onlySpacesBetweenWords(text: String, starts: List<Int>, ends: List<Int>, first: Int, last: Int): Boolean {
    var word = first
    while (word < last) {
        val between = text.substring(ends[word], starts[word + 1])
        if (between.isBlank() == false || between.isEmpty()) {
            return false
        }
        word = word + 1
    }
    return true
}

// ---------------------------------------------------------------------------------------------------------------
// Keywords of the learned language.

// The small keyword lists, by the start of a language key: question words, the ways to say "you" (formal and
// informal), and "not". Bundled text, not a model; a word of a language with no list is never a keyword. Chinese and
// Japanese words match anywhere (no spaces); the others match whole words, in lower case.
private val KEYWORDS: Map<String, List<String>> = mapOf(
    // que, quien, quienes, cual, cuales, cuando, cuanto(s), cuanta(s), donde, adonde, como, por que (with accents);
    // tu, usted, ustedes, vosotros, vosotras, te, ti, contigo, os; no, nunca, nada, nadie, ningun(o, a), ni, tampoco
    "spanish" to listOf(
        "qu\u00e9", "qui\u00e9n", "qui\u00e9nes", "cu\u00e1l", "cu\u00e1les", "cu\u00e1ndo", "cu\u00e1nto",
        "cu\u00e1nta", "cu\u00e1ntos", "cu\u00e1ntas", "d\u00f3nde", "ad\u00f3nde", "c\u00f3mo", "por qu\u00e9",
        "t\u00fa", "usted", "ustedes", "vosotros", "vosotras", "te", "ti", "contigo", "os", "no", "nunca", "nada",
        "nadie", "ning\u00fan", "ninguno", "ninguna", "ni", "tampoco",
    ),
    "english" to listOf(
        "what", "where", "when", "who", "whom", "whose", "why", "how", "which", "you", "your", "yours", "not", "no",
        "never", "nothing", "nobody", "none", "don't", "doesn't", "didn't", "can't", "won't", "isn't", "aren't",
        "wasn't", "weren't",
    ),
    // nani (in kanji and kana), nan, doko, dochira, dore, dono, itsu, dare (kanji and kana), dou, doushite, naze,
    // ikura; anata, desu, masu, kudasai; nai, masen
    "japanese" to listOf(
        "\u4f55", "\u306a\u306b", "\u306a\u3093", "\u3069\u3053", "\u3069\u3061\u3089", "\u3069\u308c",
        "\u3069\u306e", "\u3044\u3064", "\u8ab0", "\u3060\u308c", "\u3069\u3046", "\u3069\u3046\u3057\u3066",
        "\u306a\u305c", "\u3044\u304f\u3089", "\u3042\u306a\u305f", "\u3067\u3059", "\u307e\u3059",
        "\u304f\u3060\u3055\u3044", "\u306a\u3044", "\u307e\u305b\u3093",
    ),
    // shenme, shei, nali, nar, na, weishenme, zenme, ji, duoshao, ma; ni, nin, nimen; bu, meiyou, mei, bie
    "chinese" to listOf(
        "\u4ec0\u4e48", "\u8c01", "\u54ea\u91cc", "\u54ea\u513f", "\u54ea", "\u4e3a\u4ec0\u4e48", "\u600e\u4e48",
        "\u51e0", "\u591a\u5c11", "\u5417", "\u4f60", "\u60a8", "\u4f60\u4eec", "\u4e0d", "\u6ca1\u6709", "\u6ca1",
        "\u522b",
    ),
)

// The keyword list of the language with the key [language], or an empty one. A key is made from the name the learner
// saved, so one language has several keys ("chinese__mandarin_", "mandarin_chinese", "mandarin_chinese__simplified_"):
// the list is found by a name inside the key ("mandarin" is Chinese too).
private fun keywordsOf(language: String): List<String> {
    val key = language.lowercase()
    if (key.contains("spanish")) {
        return keywordList("spanish")
    }
    if (key.contains("english")) {
        return keywordList("english")
    }
    if (key.contains("chinese") || key.contains("mandarin")) {
        return keywordList("chinese")
    }
    if (key.contains("japanese")) {
        return keywordList("japanese")
    }
    return emptyList()
}

// The list of KEYWORDS named [name], or an empty one.
private fun keywordList(name: String): List<String> {
    val list = KEYWORDS[name]
    if (list == null) {
        return emptyList()
    }
    return list
}

// The keywords of the language [language] in [text]: at each place the longest keyword that starts there; a keyword
// of a spaced script must be a whole word. Letters are compared in lower case, one by one, so places stay the same.
private fun keywordMarks(text: String, language: String): List<TextMark> {
    val words = ArrayList<String>(keywordsOf(language))
    if (words.isEmpty()) {
        return emptyList()
    }
    // The longest first, so "por que" (with its accent) wins over "que", and Chinese "mei you" over "mei".
    words.sortWith({ first, second -> second.length - first.length })
    val lowerCase = StringBuilder()
    for (letter in text) {
        lowerCase.append(Character.toLowerCase(letter))
    }
    val lowered = lowerCase.toString()
    val marks = ArrayList<TextMark>()
    var index = 0
    while (index < lowered.length) {
        var matched: String? = null
        for (word in words) {
            if (!lowered.startsWith(word, index)) {
                continue
            }
            val end = index + word.length
            val cutBefore = index > 0 && isSpacedWordLetter(word[0]) && isSpacedWordLetter(lowered[index - 1])
            val cutAfter = end < lowered.length && isSpacedWordLetter(word[word.length - 1]) &&
                isSpacedWordLetter(lowered[end])
            if (!cutBefore && !cutAfter) {
                matched = word
                break
            }
        }
        if (matched == null) {
            index = index + 1
        } else {
            marks.add(TextMark(index, index + matched.length, MarkRole.KEYWORD))
            index = index + matched.length
        }
    }
    return marks
}

package com.localingo.model.app

// KnownLanguages.kt
//
// What this file does: it holds the table of the languages the app knows and the small functions around a language
// name: its short code for a chip ("ES"), its key in the saved data ("spanish"), and the region of the one standard the
// phone's voices use for it. This version has no dialects: the learner never chooses a variety, and each language has one fixed standard.
// A variety saved before this version stays in the data and is not read. A language the learner typed before this
// version that is not in the table still works: it is free text for the model, and it has no voice tag unless the phone
// knows the language by its English name.
//
// How it fits: the store names its language files with languageKey; the presenters and the view use the table for the
// language chips and the voices (LanguageTags.kt).

/**
 * A language the app knows. [name] is the name the app uses ("Spanish"), [code] the short code of the chip ("ES"),
 * [tag] the language code of the phone's voices ("es"), [region] the country code of its one standard ("MX", "CN"),
 * [followsPhoneCountry] whether the phone's own country takes its place when the phone speaks the language (English
 * and Spanish: yes; Chinese: no, it stays Mandarin in Simplified characters), and [aliases] other names of the same
 * language, in lower case ("mandarin" for Chinese).
 */
data class KnownLanguage(
    val name: String,
    val code: String,
    val tag: String,
    val region: String,
    val followsPhoneCountry: Boolean,
    val aliases: List<String> = emptyList(),
)

/**
 * The languages the app knows and offers: English, Spanish and Chinese, the only languages of this version. The chips of the first launch and of Settings offer exactly these. A language saved
 * before this version that is not here still works as free text (see above). English and Spanish keep the phone's own
 * country when the phone speaks them, else "en-US" and "es-MX" (the defaults of the voices before this version); Chinese
 * is fixed to Mandarin in Simplified characters ("zh-CN").
 */
val KNOWN_LANGUAGES: List<KnownLanguage> = listOf(
    KnownLanguage("English", "EN", "en", "US", followsPhoneCountry = true),
    KnownLanguage("Spanish", "ES", "es", "MX", followsPhoneCountry = true),
    KnownLanguage(
        "Chinese (Mandarin)", "ZH", "zh", "CN", followsPhoneCountry = false,
        aliases = listOf("chinese", "mandarin", "mandarin chinese"),
    ),
)

// What a name is compared as: the note in brackets after it is dropped ("Mandarin Chinese (Simplified)" is
// "mandarin chinese"), and case and the spaces at the ends do not matter.
private fun comparable(name: String): String {
    return name.substringBefore('(').trim().lowercase()
}

/**
 * The known language that [name] stands for, or null when the table does not have it. The name is compared ignoring
 * case, the spaces at its ends and a note in brackets after it, and the aliases count ("Mandarin" is Chinese
 * (Mandarin)).
 */
fun knownLanguage(name: String): KnownLanguage? {
    val wanted = comparable(name)
    if (wanted.isEmpty()) {
        return null
    }
    for (language in KNOWN_LANGUAGES) {
        if (comparable(language.name) == wanted || wanted in language.aliases) {
            return language
        }
    }
    return null
}

/**
 * The short code of a language for a chip: "ES" for Spanish. A language the table does not have gets the first two
 * letters of its name in capitals ("Elvish" is "EL"), and a name with fewer letters gets what it has.
 */
fun languageCode(name: String): String {
    val known = knownLanguage(name)
    if (known != null) {
        return known.code
    }
    val letters = StringBuilder()
    for (character in name) {
        if (character.isLetter()) {
            letters.append(character)
        }
    }
    return letters.toString().take(2).uppercase()
}

/**
 * The key of a language in the saved data (the name of its file): the name in lower case, with every character that is
 * not a letter or a digit replaced by an underscore ("Chinese (Mandarin)" is "chinese__mandarin_"). "Spanish",
 * "spanish" and " SPANISH " have the same key.
 */
fun languageKey(name: String): String {
    val key = StringBuilder()
    for (character in name.trim().lowercase()) {
        if (character.isLetterOrDigit()) {
            key.append(character)
        } else {
            key.append('_')
        }
    }
    return key.toString()
}

package com.localingo.controller.core

// LanguageTags.kt
//
// What this file does: it finds the language tag that the phone's text-to-speech and speech recognizer use for a
// language the learner learns and for the learner's own language: one standard per language, never a dialect: English and Spanish in the phone's own country when the phone speaks them, else "en-US" and "es-MX"; Chinese
// always "zh-CN" (Mandarin, Simplified). A language the phone does not know gives null, and then the screens hide "Hear it"
// and the mic instead of guessing.
//
// How it fits: the codes and regions come from the table of languages (model/app/KnownLanguages.kt). The voice offers
// (VoiceOffers.kt) and the presenters that read a phrase aloud or listen call these functions.

import com.localingo.ai.framework.Profile
import com.localingo.ai.framework.valueAtPath
import com.localingo.model.app.AppStore
import com.localingo.model.app.KnownLanguage
import com.localingo.model.app.knownLanguage
import java.util.Locale

/**
 * The language tag for [language] (for example "Spanish"), or null when it is not a language the phone knows. For a
 * language of the table (KnownLanguages.kt) the tag always has a region the phone has, because the phone's on-device
 * speech recognizer takes only full tags ("zh-CN", not "zh"; seen on the emulator): the phone's own
 * country, when [phoneLocale] is in the same language and the language follows the phone (English and Spanish), else
 * the language's one standard region ("en-US", "es-MX", and always "zh-CN" for Chinese: Mandarin in Simplified
 * characters). There are no dialects. A language the table does not know is found by its
 * English name in the phone's list of locales and keeps its bare code. [locales] is the list of locales to look in; the
 * phone's own list is the default.
 */
fun languageTagFor(
    language: String,
    locales: Array<Locale> = Locale.getAvailableLocales(),
    phoneLocale: Locale = Locale.getDefault(),
): String? {
    // A note in brackets after the name ("Mandarin Chinese (Simplified)") is not part of the language's name.
    val name = language.substringBefore('(').trim().lowercase()
    if (name.isEmpty()) {
        return null
    }
    val known: KnownLanguage? = knownLanguage(language)

    // The language code. A language of the table gives its own tag, when the phone has the language; any other is the
    // first locale whose English language name is [name] (every locale of one language has the same code).
    var code: String? = null
    if (known != null && phoneHasLanguage(locales, known.tag)) {
        code = known.tag
    }
    if (code == null) {
        for (locale in locales) {
            if (locale.language.isNotEmpty() && locale.getDisplayLanguage(Locale.ENGLISH).lowercase() == name) {
                code = locale.language
                break
            }
        }
    }
    if (code == null) {
        return null
    }

    // A language of the table gets a region the phone has (see above), the first of its candidates that fits.
    if (known != null) {
        for (candidate in usualRegions(known, phoneLocale)) {
            if (phoneHasRegion(locales, code, candidate)) {
                return code + "-" + candidate
            }
        }
    }
    return code
}

// The regions to try, in order, for [known]: the country of [phoneLocale] when it is in the same language and the
// language follows the phone (English and Spanish), then the language's one standard region.
private fun usualRegions(known: KnownLanguage, phoneLocale: Locale): List<String> {
    val regions = ArrayList<String>()
    if (known.followsPhoneCountry && phoneLocale.language == known.tag && phoneLocale.country.isNotEmpty()) {
        regions.add(phoneLocale.country)
    }
    regions.add(known.region)
    return regions
}

// True when one of [locales] is in the language [code].
private fun phoneHasLanguage(locales: Array<Locale>, code: String): Boolean {
    for (locale in locales) {
        if (locale.language == code) {
            return true
        }
    }
    return false
}

// True when one of [locales] is in the language [code] and the country [region].
private fun phoneHasRegion(locales: Array<Locale>, code: String, region: String): Boolean {
    for (locale in locales) {
        if (locale.language == code && locale.country == region) {
            return true
        }
    }
    return false
}

/**
 * The name of the learner's own language as the profile writes it ("English" when it is missing or blank), for "Get
 * the speech pack for English".
 */
fun ownLanguageName(profile: Profile): String {
    val own = profile.json.valueAtPath("languages.preferred_language")
    if (own is String && own.isNotBlank()) {
        return own
    }
    return "English"
}

/** The name of the language being learned ("Spanish"), or "" when the profile has none. */
fun targetLanguageName(profile: Profile): String {
    val language = profile.json.valueAtPath("target_language.language")
    if (language is String) {
        return language
    }
    return ""
}

/**
 * The language tag of the learner's own language ("English" gives "en"), or null when the phone does not know it. A
 * missing or blank language means English.
 */
fun ownLanguageTag(profile: Profile): String? {
    return languageTagFor(ownLanguageName(profile))
}

/**
 * The language tag of the language being learned ("Spanish" gives "es"), or null when the profile has none or the phone
 * does not know it.
 */
fun targetLanguageTag(profile: Profile): String? {
    val language = profile.json.valueAtPath("target_language.language")
    if (language !is String) {
        return null
    }
    return languageTagFor(language)
}

/**
 * The language tag of what a record or a phrase was made in: the name of its language [language] (its key in the
 * store), so a phrase of another language than the active one is read in its own. Null when the learner does not learn
 * the language or the phone does not know it. An empty [language] (a record no store has seen) means the active
 * language.
 */
fun voiceTagOf(store: AppStore, language: String): String? {
    if (language.isEmpty()) {
        val profile = store.profile
        if (profile == null) {
            return null
        }
        return targetLanguageTag(profile)
    }
    for (learned in store.learnedLanguages) {
        if (learned.key == language) {
            return languageTagFor(learned.name)
        }
    }
    return null
}

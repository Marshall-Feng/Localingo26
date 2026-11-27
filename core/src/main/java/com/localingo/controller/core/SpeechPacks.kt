package com.localingo.controller.core

// SpeechPacks.kt
//
// What this file does: it reads what the phone says about the languages of its on-device speech recognizer (Android 13
// and later list the languages whose speech pack is installed, being fetched, or can be fetched) and turns it into the
// answer the app needs for one language: is the pack there, can it be had, is it on its way.
//
// How it fits: the view's speech recognizer (view/platform) passes the phone's three lists to matchSpeechPack. It is
// plain Kotlin so the matching rules do not depend on a phone.

/**
 * The answer for one language: its [availability], and [packTag], the language tag the phone lists for it (what to ask
 * the phone to fetch; null when the phone lists none). The tag the phone lists may be more exact than the app's: the
 * app asks for "en" and the phone lists "en-US".
 */
data class PackMatch(val availability: SpeechAvailability, val packTag: String?)

/**
 * What the phone has for the language [tag], from the three lists it gave: the languages [installed] on the phone,
 * those [pending] (being fetched now) and those [supported] (that the phone can have). The first list that serves the
 * language decides: installed gives AVAILABLE, pending gives GETTING_PACK, supported gives CAN_GET_PACK, and none gives
 * UNAVAILABLE. A list serves a language when it has the same tag or, failing that, a tag of the same language (a pack
 * for "es-ES" serves "es-MX"; the phone's recognizer reads it). Tags are compared without their script part, and the
 * Mandarin code "cmn" is the same language as "zh" (Google's on-device recognizer lists "cmn-Hans-CN" where the app says
 * "zh-CN").
 */
fun matchSpeechPack(
    tag: String,
    installed: Collection<String>,
    pending: Collection<String>,
    supported: Collection<String>,
): PackMatch {
    val fromInstalled = tagServing(tag, installed)
    if (fromInstalled != null) {
        return PackMatch(SpeechAvailability.AVAILABLE, fromInstalled)
    }
    val fromPending = tagServing(tag, pending)
    if (fromPending != null) {
        return PackMatch(SpeechAvailability.GETTING_PACK, fromPending)
    }
    val fromSupported = tagServing(tag, supported)
    if (fromSupported != null) {
        return PackMatch(SpeechAvailability.CAN_GET_PACK, fromSupported)
    }
    return PackMatch(SpeechAvailability.UNAVAILABLE, null)
}

// The tag of [listed] that serves [tag]: the same tag first, else the first one in the same language. Null when none
// does.
private fun tagServing(tag: String, listed: Collection<String>): String? {
    for (candidate in listed) {
        if (sameForm(candidate) == sameForm(tag)) {
            return candidate
        }
    }
    // The same language and region once the script part is left out and "cmn" is read as "zh".
    for (candidate in listed) {
        if (languageAndRegion(candidate) == languageAndRegion(tag)) {
            return candidate
        }
    }
    for (candidate in listed) {
        if (languagePart(candidate) == languagePart(tag)) {
            return candidate
        }
    }
    return null
}

// The language part of a tag, in lower case: "es-MX" and "es_MX" both give "es"; the Mandarin code "cmn" gives "zh".
private fun languagePart(tag: String): String {
    val language = tag.trim().lowercase().substringBefore('-').substringBefore('_')
    if (language == "cmn") {
        return "zh"
    }
    return language
}

// The language part and the region of a tag, without a script part: "cmn-Hans-CN" and "zh-CN" both give "zh-cn",
// "en_US" gives "en-us", and "es" gives "es". The region is the first later part of two letters or three digits.
private fun languageAndRegion(tag: String): String {
    val parts = sameForm(tag).split('-')
    var region = ""
    var index = 1
    while (index < parts.size) {
        val part = parts[index]
        val twoLetters = part.length == 2 && part[0].isLetter() && part[1].isLetter()
        val threeDigits = part.length == 3 && part[0].isDigit() && part[1].isDigit() && part[2].isDigit()
        if (twoLetters || threeDigits) {
            region = part
            break
        }
        index = index + 1
    }
    if (region.isEmpty()) {
        return languagePart(tag)
    }
    return languagePart(tag) + "-" + region
}

// A tag in lower case with "-" between its parts, so that "es_MX" and "es-mx" compare as the same.
private fun sameForm(tag: String): String {
    return tag.trim().lowercase().replace('_', '-')
}

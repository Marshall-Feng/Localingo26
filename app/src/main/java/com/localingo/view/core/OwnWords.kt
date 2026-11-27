package com.localingo.view.core

// OwnWords.kt
//
// What this file does: it gives the words of a list of choices (the chips of "Add a place", of the roles, of the
// goals) in the learner's own language: the language their profile is written in (its "Write in"), usually but not
// always the app's language. A tapped chip saves its word as shown, so the profile keeps the learner's own words. It
// also leaves out the choices the learner already has, whatever language they were saved in: the same choice has the
// same place in the list in every language, and an older profile holds English words. The app has these words in
// English, Spanish and Chinese (UI_LANGUAGES); for an own language the app has no words in, they are English.
//
// How it fits: the place dialogs (PlaceProfileScreen), the role chips of Settings (ProfileLists) and the
// first launch's goals page (GoalsPage) call it with the own language their state gives; it reads the app's word lists
// (strings_place.xml, strings_settings.xml, strings_onboarding.xml) in that language. The question page of a check-in
// (AskPage) reads its sentence starters through ownLanguageContext, since they become the learner's words too.

import android.content.Context
import android.content.res.Configuration
import com.localingo.controller.core.languageTagFor
import com.localingo.controller.settings.UI_LANGUAGES
import java.util.Locale

/**
 * A context of [context] whose words are in the language named [ownLanguage] (its English name, "Spanish"), to read
 * the app's words in the learner's own language; [context] itself when [ownLanguage] is blank or the phone does not
 * know it (the app's language).
 */
fun ownLanguageContext(context: Context, ownLanguage: String): Context {
    if (ownLanguage.isBlank()) {
        return context
    }
    val tag = languageTagFor(ownLanguage)
    if (tag == null) {
        return context
    }
    return contextIn(context, tag)
}

/**
 * The words of the list [arrayId] in the language named [ownLanguage] (its English name, "Spanish"), with the app's
 * words of [context]. In the app's language when [ownLanguage] is blank or the phone does not know it.
 */
fun ownWords(context: Context, arrayId: Int, ownLanguage: String): List<String> {
    val inLanguage = ownLanguageContext(context, ownLanguage)
    return inLanguage.resources.getStringArray(arrayId).toList()
}

/**
 * The words of the list [arrayId] in the language named [ownLanguage] (as ownWords gives them), without the choices
 * the learner already has in [saved]: a choice counts as saved when its word in any of the app's languages, or in the
 * own language, is in [saved] (without case and spaces at the ends; "Gym" finds "gym", and "gimnasio" finds "gym" too).
 */
fun unsavedOwnWords(context: Context, arrayId: Int, ownLanguage: String, saved: List<String>): List<String> {
    val own = ownWords(context, arrayId, ownLanguage)
    // The same list in every language the app has words in: the choice at one place in each list is the same choice.
    val everyLanguage = ArrayList<List<String>>()
    for (tag in UI_LANGUAGES) {
        everyLanguage.add(wordsIn(context, arrayId, tag))
    }
    val left = ArrayList<String>()
    for (index in own.indices) {
        var have = isSaved(own[index], saved)
        for (words in everyLanguage) {
            if (index < words.size && isSaved(words[index], saved)) {
                have = true
            }
        }
        if (!have) {
            left.add(own[index])
        }
    }
    return left
}

// True when [word] is one of [saved], without case and spaces at the ends.
private fun isSaved(word: String, saved: List<String>): Boolean {
    for (entry in saved) {
        if (entry.trim().equals(word.trim(), ignoreCase = true)) {
            return true
        }
    }
    return false
}

// The words of the list [arrayId] in the language of [tag] ("es-MX"): the app's words in that language, or its
// English words when it has none in it.
private fun wordsIn(context: Context, arrayId: Int, tag: String): List<String> {
    val inLanguage = contextIn(context, tag)
    return inLanguage.resources.getStringArray(arrayId).toList()
}

// A context of [context] whose words are in the language of [tag].
private fun contextIn(context: Context, tag: String): Context {
    val configuration = Configuration(context.resources.configuration)
    configuration.setLocale(Locale.forLanguageTag(tag))
    return context.createConfigurationContext(configuration)
}

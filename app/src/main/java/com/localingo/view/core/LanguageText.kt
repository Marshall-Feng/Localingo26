package com.localingo.view.core

// LanguageText.kt
//
// What this file does: it gives the words about a language that more than one screen says: the question before a
// language is removed, with its counts ("12 phrases, 5 check-ins and 3 real uses"). The controller gives the data; the
// words are here.
//
// How it fits: the language chip, Settings and My data call these functions.

import android.content.Context
import com.localingo.R
import com.localingo.controller.languages.LanguageCounts
import com.localingo.view.ui.languageDisplayName

/** "12 phrases, 5 check-ins and 3 real uses": what a language holds ([counts]), in the words of [context]. */
fun languageCountsText(context: Context, counts: LanguageCounts): String {
    // Each count in the right plural form ("1 phrase", "2 phrases"); the number is given twice: once to choose the
    // form, once to be written.
    val resources = context.resources
    return context.getString(
        R.string.language_counts_list,
        resources.getQuantityString(R.plurals.language_counts_phrases, counts.phrases, counts.phrases),
        resources.getQuantityString(R.plurals.language_counts_checkins, counts.checkIns, counts.checkIns),
        resources.getQuantityString(R.plurals.language_counts_uses, counts.uses, counts.uses),
    )
}

/** The question before the language [name] is removed, with what goes in [counts], in the words of [context]. */
fun removeLanguageQuestion(context: Context, name: String, counts: LanguageCounts): String {
    return context.getString(
        R.string.language_ask_remove,
        languageDisplayName(context, name, inSentence = true),
        languageCountsText(context, counts),
    )
}

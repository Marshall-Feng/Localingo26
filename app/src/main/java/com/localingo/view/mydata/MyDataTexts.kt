package com.localingo.view.mydata

// MyDataTexts.kt
//
// What this file does: it gives the words of the list in My data: the line of an item ("Place: gym - 4 a week", "Note:
// ..."), the line under it that says what it was used for, and a file size. They are functions of the item's facts,
// kept apart from the list so that MyDataList stays short.
//
// How it fits: MyDataList calls itemText and usedForText for every item it draws. The words are in
// strings_mydata.xml; a language's counts are worded by the app shell (languageCountsText).

import android.content.Context
import com.localingo.R
import com.localingo.controller.mydata.DataItem
import com.localingo.controller.mydata.DataKind
import com.localingo.controller.mydata.UsedFor
import com.localingo.model.app.RATING_MAX
import com.localingo.model.app.RatingKind
import com.localingo.view.core.languageCountsText
import com.localingo.view.ui.languageDisplayName
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

// A size from this many megabytes up is said in gigabytes.
private const val MEGABYTES_IN_A_GIGABYTE: Int = 1024

/**
 * The line of [item] in the window [context]: "Place: gym - 4 a week", "Note: ...", "Check-in: ...", "Phrase: ...",
 * "Real use: <phrase>, <date>", and so on.
 */
internal fun itemText(context: Context, item: DataItem): String {
    return when (item.kind) {
        DataKind.PLACE -> placeText(context, item)
        DataKind.NOTE -> context.getString(R.string.mydata_item_note, item.text)
        DataKind.CHECK_IN -> context.getString(R.string.mydata_item_checkin, item.text)
        DataKind.PHRASE -> context.getString(R.string.mydata_item_phrase, item.text)
        DataKind.REPORTED_PHRASE -> reportedText(context, item)
        DataKind.REAL_USE -> realUseText(context, item)
        DataKind.MODEL_FILE -> {
            // A model file of unknown size counts as 0 megabytes.
            var megabytes = 0
            val number = item.number
            if (number != null) {
                megabytes = number
            }
            context.getString(R.string.mydata_item_model, sizeText(context, megabytes))
        }
        DataKind.LANGUAGE -> {
            val name = languageDisplayName(context, item.text, true)
            context.getString(R.string.mydata_item_language, name)
        }
        DataKind.RATING -> {
            // A rating without a number counts as 0.
            var rating = 0
            val number = item.number
            if (number != null) {
                rating = number
            }
            context.getString(R.string.mydata_item_rating, rating, RATING_MAX, item.text)
        }
    }
}

// A place: "Place: gym - 4 a week", or "Place: gym" when the visits a week are not known.
private fun placeText(context: Context, item: DataItem): String {
    val visits = item.number
    if (visits != null) {
        return context.getString(R.string.mydata_item_place_visits, item.text, visits)
    }
    return context.getString(R.string.mydata_item_place, item.text)
}

// A reported phrase, with the learner's reason when they gave one.
private fun reportedText(context: Context, item: DataItem): String {
    if (item.detail.isEmpty()) {
        return context.getString(R.string.mydata_item_reported, item.text)
    }
    return context.getString(R.string.mydata_item_reported_reason, item.text, item.detail)
}

// A real use, with its date as the phone's language writes it, of medium length ("Nov 19, 2026"); empty when it has
// none.
private fun realUseText(context: Context, item: DataItem): String {
    var date = ""
    val day = item.date
    if (day != null) {
        date = day.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))
    }
    return context.getString(R.string.mydata_item_use, item.text, date)
}

/** The line under an item in the window [context]: what it was used for ([usedFor]), or null when there is none. */
internal fun usedForText(context: Context, usedFor: UsedFor?): String? {
    if (usedFor == null) {
        return null
    }
    return when (usedFor) {
        is UsedFor.MadePhrases -> {
            // "Made 2 phrases" is a plural, so it reads right for any count in every language.
            val made = context.resources.getQuantityString(R.plurals.mydata_used_made, usedFor.count, usedFor.count)
            if (usedFor.title.isEmpty()) {
                made
            } else {
                context.getString(R.string.mydata_used_title, made, usedFor.title)
            }
        }
        is UsedFor.FromCheckIn -> context.getString(R.string.mydata_used_from_checkin, usedFor.title)
        is UsedFor.FromPlace -> context.getString(R.string.mydata_used_from_place, usedFor.type)
        is UsedFor.KeptForPlace -> context.resources.getQuantityString(R.plurals.mydata_used_kept_for_place,
            usedFor.count, usedFor.count)
        is UsedFor.Context -> context.getString(R.string.mydata_used_context, usedFor.text)
        is UsedFor.Holds -> languageCountsText(context, usedFor.counts)
        UsedFor.OnThisPhone -> context.getString(R.string.mydata_used_model)
        is UsedFor.Rated -> {
            if (usedFor.kind == RatingKind.CONVERSATION) {
                context.getString(R.string.mydata_used_rating_conversation)
            } else {
                context.getString(R.string.mydata_used_rating_set)
            }
        }
    }
}

// A size of [megabytes] as the learner reads it: "2.6 GB" from 1 GB up, else "700 MB". The decimal sign follows the
// phone's language.
private fun sizeText(context: Context, megabytes: Int): String {
    if (megabytes >= MEGABYTES_IN_A_GIGABYTE) {
        val gigabytes = megabytes.toDouble() / MEGABYTES_IN_A_GIGABYTE
        return context.getString(R.string.mydata_size_gb, gigabytes)
    }
    return context.getString(R.string.mydata_size_mb, megabytes)
}

package com.localingo.model.app

// Export.kt
//
// What this file does: it makes the content of "Export my data": everything the app holds about the learner, as one
// JSON object, from the saved data. The sections, in order:
//   header       the format and its version, the app's version, when it was made;
//   summary      a short summary for the one-week study: for each week the days with a check-in, the days of "Nothing
//                today", the real uses and the ratings; the totals, with the reviewed phrases and the five review
//                boxes; one line for each language;
//   profile      the shared part of the profile, and the file of each language (its target language, its sessions and
//                real uses);
//   check_ins, phrases, ratings, nothing_days, settings: every record the app holds;
//   model_files  the model files on the phone, each named with its size (the files are not copied: they are not the
//                learner's data).
// Never in it: a model's attempts (memory only, debug builds), an API key (the keys are in their own encrypted file and
// never in the app's data) and any address the app downloads from.
//
// How it fits: My data calls exportOf and gives the object to the phone, which saves it where the learner chooses (the
// DocumentSaver port of the controller). It is a pure function of the store: it reads the store through its read-only
// accessors, changes nothing, and touches no file and no network.

import com.localingo.ai.framework.JsonObject
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeParseException
import java.time.temporal.ChronoUnit
import java.util.TreeSet

/**
 * The number of the file's format. It changes when a section is renamed or changes meaning; adding a section or a key
 * does not change it (the review mark of each phrase and the summary's "phrases_reviewed" and "review_boxes" were added
 * with the spaced review, and the number stayed 1).
 */
const val EXPORT_FORMAT_VERSION: Int = 1

/** A model file kept on the phone, as the export names it: its [name] and its size in [megabytes]. */
data class ExportModelFile(val name: String, val megabytes: Int)

/** The name the learner is offered for the file: "localingo-export-<yyyy-MM-dd>.json". */
fun exportFileName(day: LocalDate): String {
    return "localingo-export-$day.json"
}

/**
 * Everything the app holds, as the object that is saved. [appVersion] is the app's version name, [now] the time of the
 * export and [modelFiles] the model files on the phone (empty when there are none). [store] is not changed.
 */
fun exportOf(store: AppStore, appVersion: String, now: LocalDateTime, modelFiles: List<ExportModelFile>): JsonObject {
    val languages = store.learnedLanguages
    val files = LinkedHashMap<String, JsonObject>()
    for (language in languages) {
        files[language.key] = store.languageFileCopy(language.key) as JsonObject
    }

    val export: JsonObject = LinkedHashMap()
    val header: JsonObject = LinkedHashMap()
    header["format"] = "localingo-export"
    // A Long, the type the JSON reader gives a whole number, so the object reads back equal.
    header["format_version"] = EXPORT_FORMAT_VERSION.toLong()
    header["app_version"] = appVersion
    // To the second: the fraction of a second says nothing to a reader.
    header["exported_at"] = isoText(now.truncatedTo(ChronoUnit.SECONDS))
    export["header"] = header
    export["summary"] = summaryOf(store, languages, files)

    val profile: JsonObject = LinkedHashMap()
    profile["shared"] = store.sharedPartCopy()
    val languageFiles: JsonObject = LinkedHashMap()
    for (language in languages) {
        languageFiles[language.key] = files.getValue(language.key)
    }
    profile["languages"] = languageFiles
    export["profile"] = profile

    val checkIns = ArrayList<Any?>()
    for (record in store.checkIns) {
        checkIns.add(record.toJson())
    }
    export["check_ins"] = checkIns
    val phrases = ArrayList<Any?>()
    for (phrase in store.phrases) {
        phrases.add(phrase.toJson())
    }
    export["phrases"] = phrases
    val ratings = ArrayList<Any?>()
    for (rating in store.ratings) {
        ratings.add(rating.toJson())
    }
    export["ratings"] = ratings
    val nothingDays = ArrayList<Any?>()
    for (day in TreeSet(store.nothingDays)) {
        nothingDays.add(day.toString())
    }
    export["nothing_days"] = nothingDays
    export["settings"] = settingsOf(store.settings)
    val models = ArrayList<Any?>()
    for (modelFile in modelFiles) {
        val entry: JsonObject = LinkedHashMap()
        entry["name"] = modelFile.name
        entry["megabytes"] = modelFile.megabytes.toLong()
        models.add(entry)
    }
    export["model_files"] = models
    return export
}

// The settings as the learner chose them. The models are named as the settings keep them (for example
// "online:groq:openai/gpt-oss-120b"); a key is never part of the settings.
private fun settingsOf(settings: AppSettings): JsonObject {
    val json = settings.toJson()
    // The app language is always named (empty: the phone's language), so the file says which words the learner saw.
    json["ui_language"] = settings.uiLanguage
    return json
}

// The dates of the real uses (history.real_world_wins) in the file of one language. An entry that is not an object with
// a date is skipped. A day used twice is listed twice.
private fun realUseDays(file: JsonObject): List<LocalDate> {
    val days = ArrayList<LocalDate>()
    val history = file["history"]
    if (history !is Map<*, *>) {
        return days
    }
    val wins = history["real_world_wins"]
    if (wins !is List<*>) {
        return days
    }
    for (win in wins) {
        if (win !is Map<*, *>) {
            continue
        }
        val date = win["date"]
        if (date is String) {
            try {
                days.add(LocalDate.parse(date))
            } catch (problem: DateTimeParseException) {
                // Not a date: skipped.
            }
        }
    }
    return days
}

// The number of ratings and their average, for conversations and for phrase sets, each on its own.
private fun ratingSummary(ratings: List<RatingRecord>): JsonObject {
    val summary: JsonObject = LinkedHashMap()
    summary["conversation"] = ratingSummaryOf(ratings, RatingKind.CONVERSATION)
    summary["phrase_set"] = ratingSummaryOf(ratings, RatingKind.PHRASE_SET)
    return summary
}

// The count of the ratings of [kind] and their average with two decimals. The average is null when there is no rating:
// an empty week has a count of zero and no average, never a zero that looks like an answer.
private fun ratingSummaryOf(ratings: List<RatingRecord>, kind: RatingKind): JsonObject {
    var count = 0
    var sum = 0
    for (rating in ratings) {
        if (rating.kind == kind) {
            count = count + 1
            sum = sum + rating.rating
        }
    }
    val summary: JsonObject = LinkedHashMap()
    summary["count"] = count.toLong()
    if (count == 0) {
        summary["average"] = null
    } else {
        val average = sum.toDouble() / count
        // Rounded to hundredths: Math.round gives a Long, and divided by 100.0 it is a Double again.
        summary["average"] = Math.round(average * 100) / 100.0
    }
    return summary
}

// The summary for the study. A "check-in day" is a day with a check-in record of any kind (typed, from a suggestion or
// spoken), counted over every language.
private fun summaryOf(store: AppStore, languages: List<LearnedLanguage>, files: Map<String, JsonObject>): JsonObject {
    val checkIns = store.checkIns
    val checkInDays = TreeSet<LocalDate>()
    for (record in checkIns) {
        checkInDays.add(record.createdAt.toLocalDate())
    }
    val uses = ArrayList<LocalDate>()
    for (language in languages) {
        uses.addAll(realUseDays(files.getValue(language.key)))
    }
    val nothing = TreeSet(store.nothingDays)
    val ratings = store.ratings

    // Every day with something, once each, in order. A rating is dated the day it was given, which can be a day after
    // its check-in: it counts for the first and last day and for its week too.
    val allDays = TreeSet<LocalDate>()
    allDays.addAll(checkInDays)
    allDays.addAll(uses)
    allDays.addAll(nothing)
    for (rating in ratings) {
        allDays.add(rating.date)
    }

    // The weeks from the first day with something to the last, every week in between too (a week with nothing is a
    // row of zeros).
    val weeks = ArrayList<Any?>()
    if (allDays.isNotEmpty()) {
        var monday = mondayOf(allDays.first())
        val lastMonday = mondayOf(allDays.last())
        while (!monday.isAfter(lastMonday)) {
            val sunday = monday.plusDays(6)
            val weekRatings = ArrayList<RatingRecord>()
            for (rating in ratings) {
                if (isInWeek(rating.date, monday, sunday)) {
                    weekRatings.add(rating)
                }
            }
            val week: JsonObject = LinkedHashMap()
            week["week_of"] = monday.toString()
            week["check_in_days"] = countInWeek(checkInDays, monday, sunday).toLong()
            week["nothing_days"] = countInWeek(nothing, monday, sunday).toLong()
            week["real_uses"] = countInWeek(uses, monday, sunday).toLong()
            week["ratings"] = ratingSummary(weekRatings)
            weeks.add(week)
            monday = monday.plusWeeks(1)
        }
    }

    // The phrases: kept, reported, reviewed at least once (they have a mark), and how many kept phrases are in each of
    // the boxes 1 to 5 (a phrase with no mark is in box 1).
    val phrases = store.phrases
    var kept = 0
    var reported = 0
    var reviewed = 0
    val boxCounts = LongArray(REVIEW_BOXES)
    for (phrase in phrases) {
        if (phrase.status == PhraseStatus.KEPT) {
            kept = kept + 1
            if (phrase.review != null) {
                reviewed = reviewed + 1
            }
            val box = reviewBoxOf(phrase)
            boxCounts[box - 1] = boxCounts[box - 1] + 1
        }
        if (phrase.status == PhraseStatus.REPORTED) {
            reported = reported + 1
        }
    }
    val boxes = ArrayList<Any?>()
    for (count in boxCounts) {
        boxes.add(count)
    }

    // One line for each language.
    val languageLines = ArrayList<Any?>()
    for (language in languages) {
        var languageCheckIns = 0
        for (record in checkIns) {
            if (record.language == language.key) {
                languageCheckIns = languageCheckIns + 1
            }
        }
        var languageKept = 0
        for (phrase in phrases) {
            if (phrase.language == language.key && phrase.status == PhraseStatus.KEPT) {
                languageKept = languageKept + 1
            }
        }
        val line: JsonObject = LinkedHashMap()
        line["key"] = language.key
        line["name"] = language.name
        line["variety"] = language.variety
        line["check_ins"] = languageCheckIns.toLong()
        line["phrases_kept"] = languageKept.toLong()
        line["real_uses"] = realUseDays(files.getValue(language.key)).size.toLong()
        languageLines.add(line)
    }

    val summary: JsonObject = LinkedHashMap()
    var firstDay: String? = null
    var lastDay: String? = null
    if (allDays.isNotEmpty()) {
        firstDay = allDays.first().toString()
        lastDay = allDays.last().toString()
    }
    summary["first_day"] = firstDay
    summary["last_day"] = lastDay
    summary["weeks"] = weeks
    summary["check_ins"] = checkIns.size.toLong()
    summary["check_in_days"] = checkInDays.size.toLong()
    summary["real_uses"] = uses.size.toLong()
    summary["phrases_kept"] = kept.toLong()
    summary["phrases_reported"] = reported.toLong()
    summary["phrases_reviewed"] = reviewed.toLong()
    summary["review_boxes"] = boxes
    summary["ratings"] = ratingSummary(ratings)
    summary["languages"] = languageLines
    return summary
}

// True when [day] is from [monday] to [sunday], both included.
private fun isInWeek(day: LocalDate, monday: LocalDate, sunday: LocalDate): Boolean {
    return !day.isBefore(monday) && !day.isAfter(sunday)
}

// How many of [days] are from [monday] to [sunday] (a day listed twice counts twice).
private fun countInWeek(days: Collection<LocalDate>, monday: LocalDate, sunday: LocalDate): Int {
    var count = 0
    for (day in days) {
        if (isInWeek(day, monday, sunday)) {
            count = count + 1
        }
    }
    return count
}

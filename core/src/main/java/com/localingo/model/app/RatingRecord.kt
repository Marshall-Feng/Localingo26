package com.localingo.model.app

// RatingRecord.kt
//
// What this file does: it describes one optional rating, the learner's answer to "How well does this fit your life?",
// as the app saves it in data/ratings.json.
//
// How it fits: the rating card of a conversation or a phrase set makes one; the store (AppStore.kt) keeps at most one
// rating for each thing; My data lists them, and the export counts them.

import com.localingo.ai.framework.JsonObject
import com.localingo.ai.framework.getString
import com.localingo.ai.framework.getStringOrNull
import java.time.LocalDate

/** What can be rated: a CONVERSATION (the practice conversation of a check-in) or a PHRASE_SET (a place's phrases). */
enum class RatingKind { CONVERSATION, PHRASE_SET }

/** The lowest rating: 1, "Not at all". */
const val RATING_MIN: Int = 1

/** The highest rating: 4, "Very well". */
const val RATING_MAX: Int = 4

/**
 * One rating:
 * - [kind] and [sourceId] say what was rated: the id of a check-in for a CONVERSATION, the id of the set (the phrase ids
 *   without their number) for a PHRASE_SET. A thing has at most one rating: a new answer replaces the old one;
 * - [label]: the conversation's title or the kind of place, for My data;
 * - [language]: the key of its language (empty only for a record no store has seen yet);
 * - [date]: the day of the answer; [rating]: from RATING_MIN to RATING_MAX.
 * Making one throws IllegalArgumentException for an empty source id or a rating outside 1 to 4.
 */
data class RatingRecord(
    val kind: RatingKind,
    val sourceId: String,
    val label: String,
    val language: String,
    val date: LocalDate,
    val rating: Int,
) {
    init {
        if (sourceId.isBlank()) {
            throw IllegalArgumentException("a rating has no source id")
        }
        if (rating < RATING_MIN || rating > RATING_MAX) {
            throw IllegalArgumentException("a rating is from $RATING_MIN to $RATING_MAX, found $rating")
        }
    }

    /** This rating as JSON. The rating is a Long, the type the JSON reader gives a whole number. */
    fun toJson(): JsonObject {
        val json: JsonObject = LinkedHashMap()
        json["kind"] = writtenName(kind)
        json["source_id"] = sourceId
        json["label"] = label
        json["language"] = language
        json["date"] = date.toString()
        json["rating"] = rating.toLong()
        return json
    }

    companion object {
        /** Reads a rating from [json]. Throws JsonException, naming the field, for a field that is missing or wrong. */
        fun fromJson(json: JsonObject): RatingRecord {
            try {
                val kind = readEnum(json, "kind", RatingKind.entries)
                val sourceId = json.getString("source_id")
                val label = textOrEmpty(json.getStringOrNull("label"))
                val language = textOrEmpty(json.getStringOrNull("language"))
                val date = parseDate("date", json.getString("date"))
                val rating = readWholeNumber(json, "rating")
                return RatingRecord(kind, sourceId, label, language, date, rating)
            } catch (problem: IllegalArgumentException) {
                throw readingProblem(problem)
            }
        }
    }
}

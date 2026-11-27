package com.localingo.model.app

// CheckInRecord.kt
//
// What this file does: it describes one check-in as the app saves it, in data/checkins/<id>.json: the check-in itself
// (the saved run of the AI module) with when it was started, how the words came, its language and its dialect.
//
// How it fits: the store (AppStore.kt) reads and writes these records; the check-in presenter makes them. The saved run
// inside is what the AI module's Run.toJson wrote, so a check-in can be resumed or shown (SavedRun).

import com.localingo.ai.framework.JsonObject
import com.localingo.ai.framework.getObject
import com.localingo.ai.framework.getString
import com.localingo.ai.framework.getStringOrNull
import java.time.LocalDateTime

/** How the learner gave the words of a check-in: typed, picked from a suggestion, or spoken (speech to text; no audio kept). */
enum class Given { TYPED, SUGGESTION, VOICE }

// A check-in id is also a file name (data/checkins/<id>.json), so it has only letters, digits, "-" and "_": it can never
// name a folder or point outside the store.
private val CHECK_IN_ID: Regex = Regex("[A-Za-z0-9_-]+")

/**
 * One check-in as the app saves it:
 * - [id]: the check-in's id (also its file name, and the id of its session in the profile);
 * - [createdAt]: when the learner started it; [given]: how the words came;
 * - [checkIn]: the check-in itself as the AI module writes it (Run.toJson, a SavedRun). The JSON object belongs to the
 * record: do not change it;
 * - [phrasesMade]: whether the phrases of its translation were made (so they are made once);
 * - [language]: the key of the language it was made in (see languageKey; empty only for a record no store has seen yet,
 * which the store gives the active language) and [variety] the dialect text of that language at the time;
 * - [fromDiary]: true when it was started from the Diary (a spoken or typed note), which the app no longer has: an old record is read and written back as it was, and nothing shows it. It is written only
 * when true.
 * Making one throws IllegalArgumentException for an id with other characters, or a check-in that names another id.
 */
data class CheckInRecord(
    val id: String,
    val createdAt: LocalDateTime,
    val given: Given,
    val checkIn: JsonObject,
    val phrasesMade: Boolean = false,
    val language: String = "",
    val variety: String = "",
    val fromDiary: Boolean = false,
) {
    init {
        if (!CHECK_IN_ID.matches(id)) {
            throw IllegalArgumentException("a check-in id has only letters, digits, - and _ (found \"$id\")")
        }
        if (checkIn["id"] != id) {
            throw IllegalArgumentException("the check-in of record \"$id\" says its id is \"${checkIn["id"]}\"")
        }
    }

    /** This record as the JSON object of its file. */
    fun toJson(): JsonObject {
        val json: JsonObject = LinkedHashMap()
        json["id"] = id
        json["created_at"] = isoText(createdAt)
        json["given"] = writtenName(given)
        json["phrases_made"] = phrasesMade
        json["language"] = language
        json["variety"] = variety
        json["check_in"] = checkIn
        // Written only when true, so the file of a check-in started elsewhere stays as it was.
        if (fromDiary) {
            json["from_diary"] = true
        }
        return json
    }

    companion object {
        /** Reads a record from [json]. Throws JsonException, naming the field, for a field that is missing or wrong. */
        fun fromJson(json: JsonObject): CheckInRecord {
            try {
                return CheckInRecord(
                    id = json.getString("id"),
                    createdAt = readDateTime(json, "created_at"),
                    given = readEnum(json, "given", Given.entries),
                    checkIn = json.getObject("check_in"),
                    phrasesMade = readBooleanOr(json, "phrases_made", false),
                    // A record written before languages existed has neither field; the store gives it a language.
                    language = textOrEmpty(json.getStringOrNull("language")),
                    variety = textOrEmpty(json.getStringOrNull("variety")),
                    fromDiary = readBooleanOr(json, "from_diary", false),
                )
            } catch (problem: IllegalArgumentException) {
                throw readingProblem(problem)
            }
        }
    }
}

/** [text], or "" when it is null. */
internal fun textOrEmpty(text: String?): String {
    if (text == null) {
        return ""
    }
    return text
}

package com.localingo.model.app

// StoredJson.kt
//
// What this file does: it holds the small helpers that read and write the parts of a saved record: dates and times as
// ISO text, true or false, whole numbers, and the value of an enum written in lower
// case. Each reader throws a JsonException that names the field when the field is missing or wrong.
//
// How it fits: the records of the saved data (CheckInRecord.kt, PhraseItem.kt, AppSettings.kt, RatingRecord.kt) use
// them in their toJson and fromJson. The general JSON helpers are in the AI module (JsonFields.kt).

import com.localingo.ai.framework.JsonException
import com.localingo.ai.framework.JsonObject
import com.localingo.ai.framework.getString
import com.localingo.ai.framework.typeName
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException

/** [dateTime] as ISO text, with the seconds (20:30 is written 20:30:00) and a fraction of a second only when it has one. */
internal fun isoText(dateTime: LocalDateTime): String {
    return DateTimeFormatter.ISO_LOCAL_DATE_TIME.format(dateTime)
}

/** The date written as [text]. Throws JsonException naming [key] (the field it was found in) when it is not a date. */
internal fun parseDate(key: String, text: String): LocalDate {
    try {
        return LocalDate.parse(text)
    } catch (problem: DateTimeParseException) {
        throw JsonException("\"$key\" must be a date like 2026-10-14, found \"$text\"")
    }
}

/** The field [key] of [json] as a date and time like 2026-10-14T20:30:00. Throws JsonException naming the field. */
internal fun readDateTime(json: JsonObject, key: String): LocalDateTime {
    try {
        return LocalDateTime.parse(json.getString(key))
    } catch (problem: DateTimeParseException) {
        throw JsonException("\"$key\" must be a date and time like 2026-10-14T20:30:00, found \"${json[key]}\"")
    }
}

/** The field [key] of [json] as true or false. A missing field or any other kind of value is an error. */
internal fun readBoolean(json: JsonObject, key: String): Boolean {
    val value = json[key]
    if (value !is Boolean) {
        throw JsonException("\"$key\" must be true or false, found ${typeName(value)}")
    }
    return value
}

/** The field [key] of [json] as true or false, or [default] when it is missing or null. Any other kind is an error. */
internal fun readBooleanOr(json: JsonObject, key: String, default: Boolean): Boolean {
    if (json[key] == null) {
        return default
    }
    return readBoolean(json, key)
}

/**
 * The field [key] of [json] as a whole number. The JSON reader reads whole numbers as Long, so that is what is accepted.
 * Throws JsonException naming the field for anything else, and ArithmeticException for a number too big for an Int
 * (which no valid file has).
 */
internal fun readWholeNumber(json: JsonObject, key: String): Int {
    val value = json[key]
    if (value !is Long) {
        throw JsonException("\"$key\" must be a whole number, found ${typeName(value)}")
    }
    return Math.toIntExact(value)
}

/** The name an enum value has in a file: its name in lower case (CHECK_IN is written check_in). */
internal fun writtenName(value: Enum<*>): String {
    return value.name.lowercase()
}

/**
 * The field [key] of [json] as one of the enum [values], found by its lower-case name. Throws JsonException that lists
 * the allowed names when it is none of them.
 */
internal fun <E : Enum<E>> readEnum(json: JsonObject, key: String, values: List<E>): E {
    val text = json.getString(key)
    for (value in values) {
        if (writtenName(value) == text) {
            return value
        }
    }
    val allowed = ArrayList<String>()
    for (value in values) {
        allowed.add(writtenName(value))
    }
    throw JsonException("\"$key\" must be one of ${allowed.joinToString(", ")}, found \"$text\"")
}

/**
 * [message] of an IllegalArgumentException that a record threw while it was read, as the text of the JsonException
 * that fromJson promises (so one kind of exception tells a caller that a file is wrong).
 */
internal fun readingProblem(problem: IllegalArgumentException): JsonException {
    var message = problem.message
    if (message == null) {
        message = "invalid value"
    }
    return JsonException(message)
}

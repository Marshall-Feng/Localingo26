package com.localingo.model.app

// PhraseItem.kt
//
// What this file does: it describes one phrase of the learner as the app saves it in data/phrases.json, with its parts:
// where it came from (PhraseSource), its ways of saying it (PhraseVersion), and its place in the spaced review
// (ReviewMark).
//
// How it fits: Drafts.kt makes new phrases from what a model wrote; the store (AppStore.kt) keeps them; the review rules
// (Review.kt) read and change their review marks; the presenters show them.

import com.localingo.ai.framework.JsonObject
import com.localingo.ai.framework.getObject
import com.localingo.ai.framework.getObjectList
import com.localingo.ai.framework.getString
import com.localingo.ai.framework.getStringOrNull
import java.time.LocalDate
import java.time.LocalDateTime

/** Where the learner stands with a phrase: just drafted, kept, skipped, or reported as wrong (never shown again). */
enum class PhraseStatus { NEW, KEPT, SKIPPED, REPORTED }

/** What a phrase came from: the translation of a check-in, or a phrase set for a place. */
enum class SourceKind { CHECK_IN, PLACE }

/**
 * The source of a phrase: its [kind], its [id] (the check-in id or the place type), and the [label] a screen shows after
 * "From" (the conversation's title for a check-in, the place type for a place).
 */
data class PhraseSource(val kind: SourceKind, val id: String, val label: String) {
    /** This source as JSON. */
    fun toJson(): JsonObject {
        val json: JsonObject = LinkedHashMap()
        json["kind"] = writtenName(kind)
        json["id"] = id
        json["label"] = label
        return json
    }

    companion object {
        /** Reads a source from [json]. Throws JsonException, naming the field, for a field that is missing or wrong. */
        fun fromJson(json: JsonObject): PhraseSource {
            val kind = readEnum(json, "kind", SourceKind.entries)
            val id = json.getString("id")
            val label = json.getString("label")
            return PhraseSource(kind, id, label)
        }
    }
}

/**
 * One way of saying a phrase. [level] is "simple" or "fuller" for the learner's main message (the two versions the
 * translation gives), and "" for a phrase with only one way. [text] is in the target language; [pronunciation], [tone]
 * (casual, neutral, polite or formal) and [region] ("general" or the region it belongs to) may be empty. Making one with
 * no text throws IllegalArgumentException.
 */
data class PhraseVersion(
    val level: String,
    val text: String,
    val pronunciation: String = "",
    val tone: String = "",
    val region: String = "",
) {
    init {
        if (text.isBlank()) {
            throw IllegalArgumentException("a phrase version has no text")
        }
    }

    /** This version as JSON. */
    fun toJson(): JsonObject {
        val json: JsonObject = LinkedHashMap()
        json["level"] = level
        json["text"] = text
        json["pronunciation"] = pronunciation
        json["tone"] = tone
        json["region"] = region
        return json
    }

    companion object {
        /** Reads a version from [json]. Throws JsonException, naming the field, for a field that is missing or wrong. */
        fun fromJson(json: JsonObject): PhraseVersion {
            try {
                return PhraseVersion(
                    level = json.getString("level"),
                    text = json.getString("text"),
                    pronunciation = textOrEmpty(json.getStringOrNull("pronunciation")),
                    tone = textOrEmpty(json.getStringOrNull("tone")),
                    region = textOrEmpty(json.getStringOrNull("region")),
                )
            } catch (problem: IllegalArgumentException) {
                throw readingProblem(problem)
            }
        }
    }
}

/** The boxes of the spaced review: a card is in box 1 to REVIEW_BOXES. The rules that use them are in Review.kt. */
const val REVIEW_BOXES: Int = 5

/**
 * Where a kept phrase is in the spaced review: its Leitner [box], from 1 to REVIEW_BOXES, and the day it is [due] for
 * review again. Making one with a box outside that range throws IllegalArgumentException, so no file and no caller can
 * hold one.
 */
data class ReviewMark(val box: Int, val due: LocalDate) {
    init {
        if (box < 1 || box > REVIEW_BOXES) {
            throw IllegalArgumentException("a review box is from 1 to $REVIEW_BOXES, found $box")
        }
    }

    /** This mark as JSON. The box is a Long, the type the JSON reader gives a whole number, so it reads back equal. */
    fun toJson(): JsonObject {
        val json: JsonObject = LinkedHashMap()
        json["box"] = box.toLong()
        json["due"] = due.toString()
        return json
    }

    companion object {
        /** Reads a mark from [json]. Throws JsonException, naming the field, for a field that is missing or wrong. */
        fun fromJson(json: JsonObject): ReviewMark {
            try {
                val box = readWholeNumber(json, "box")
                val due = parseDate("due", json.getString("due"))
                return ReviewMark(box, due)
            } catch (problem: IllegalArgumentException) {
                throw readingProblem(problem)
            }
        }
    }
}

/**
 * One phrase of the learner:
 * - [id]: unique among all phrases;
 * - [versions]: the ways of saying it, and [chosen] the index of the one the learner picked (0 for a phrase with one way,
 * and the simple version of a main message until they choose);
 * - [meaning] and [function]: in the learner's own language; [likelyReply]: what the other person most likely says next,
 * in the target language (empty when not known);
 * - [source]: where it came from; [status]: where the learner stands with it; [edited]: the learner changed its text;
 * - [addedAt]: when it was drafted;
 * - [reportReason]: what the learner said was wrong with a reported phrase (empty when they gave none, and for every
 * other phrase);
 * - [language]: the key of its language (empty only for a phrase no store has seen yet) and [variety] the dialect
 * text it was made in before this version, kept as data; it is empty for new phrases and nothing reads it (no
 * dialects; "Hear it" reads every phrase in its language's one standard);
 * - [cultureTip]: a short note on etiquette for the learner's main message (empty when there is none);
 * - [keptAt]: when the learner kept it (null when never kept, and for a phrase kept before this was saved: the screens
 * then count it from [addedAt]);
 * - [review]: where it is in the spaced review, null until its first review (it is then in box 1 and due on the day it
 * was kept).
 * Making one throws IllegalArgumentException for an empty id, no version, or a chosen index that is not a version.
 */
data class PhraseItem(
    val id: String,
    val versions: List<PhraseVersion>,
    val chosen: Int,
    val meaning: String,
    val function: String,
    val likelyReply: String,
    val source: PhraseSource,
    val status: PhraseStatus,
    val edited: Boolean,
    val addedAt: LocalDateTime,
    val reportReason: String = "",
    val language: String = "",
    val variety: String = "",
    val cultureTip: String = "",
    val keptAt: LocalDateTime? = null,
    val review: ReviewMark? = null,
) {
    init {
        if (id.isBlank()) {
            throw IllegalArgumentException("a phrase id is empty")
        }
        if (versions.isEmpty()) {
            throw IllegalArgumentException("phrase \"$id\" has no version")
        }
        if (chosen !in versions.indices) {
            throw IllegalArgumentException(
                "phrase \"$id\": the chosen version $chosen is not one of its ${versions.size}")
        }
    }

    /** The version the learner chose. */
    val current: PhraseVersion
        get() {
            return versions[chosen]
        }

    /** The text of the chosen version. */
    val text: String
        get() {
            return current.text
        }

    /**
     * The phrase with its status changed to [newStatus] at [now]. A phrase that becomes kept records [keptAt]; one that
     * is kept already keeps the moment it was first kept.
     */
    fun withStatus(newStatus: PhraseStatus, now: LocalDateTime): PhraseItem {
        var newKeptAt = keptAt
        if (newStatus == PhraseStatus.KEPT && status != PhraseStatus.KEPT) {
            newKeptAt = now
        }
        // "copy" makes a new PhraseItem with the same fields, except the ones named.
        return copy(status = newStatus, keptAt = newKeptAt)
    }

    /**
     * The moment the phrase counts from on the screens that place it in time (the week's day panel, Today's phrases of
     * the week, the date in My data): when it was kept, or, for a phrase that waits and for one kept before this was
     * saved, when it was drafted.
     */
    val keptOrAddedAt: LocalDateTime
        get() {
            val kept = keptAt
            if (kept != null) {
                return kept
            }
            return addedAt
        }

    /** This phrase as the JSON object of phrases.json. */
    fun toJson(): JsonObject {
        val versionsJson = ArrayList<Any?>()
        for (version in versions) {
            versionsJson.add(version.toJson())
        }
        val json: JsonObject = LinkedHashMap()
        json["id"] = id
        json["versions"] = versionsJson
        json["chosen"] = chosen
        json["meaning"] = meaning
        json["function"] = function
        json["likely_reply"] = likelyReply
        json["source"] = source.toJson()
        json["status"] = writtenName(status)
        json["edited"] = edited
        json["added_at"] = isoText(addedAt)
        json["language"] = language
        json["variety"] = variety
        // These are written only when there is one, so the file of a phrase without them stays as it was.
        if (reportReason.isNotEmpty()) {
            json["report_reason"] = reportReason
        }
        if (cultureTip.isNotEmpty()) {
            json["culture_tip"] = cultureTip
        }
        val kept = keptAt
        if (kept != null) {
            json["kept_at"] = isoText(kept)
        }
        val mark = review
        if (mark != null) {
            json["review"] = mark.toJson()
        }
        return json
    }

    companion object {
        /** Reads a phrase from [json]. Throws JsonException, naming the field, for a field that is missing or wrong. */
        fun fromJson(json: JsonObject): PhraseItem {
            try {
                // The fields are read in this order, so the first wrong one is the one named.
                val id = json.getString("id")
                val versions = json.getObjectList("versions", { item -> PhraseVersion.fromJson(item) })
                val chosen = readWholeNumber(json, "chosen")
                val meaning = json.getString("meaning")
                val function = textOrEmpty(json.getStringOrNull("function"))
                val likelyReply = textOrEmpty(json.getStringOrNull("likely_reply"))
                val source = PhraseSource.fromJson(json.getObject("source"))
                val status = readEnum(json, "status", PhraseStatus.entries)
                val edited = readBooleanOr(json, "edited", false)
                val addedAt = readDateTime(json, "added_at")
                val reportReason = textOrEmpty(json.getStringOrNull("report_reason"))
                val language = textOrEmpty(json.getStringOrNull("language"))
                val variety = textOrEmpty(json.getStringOrNull("variety"))
                val cultureTip = textOrEmpty(json.getStringOrNull("culture_tip"))
                var keptAt: LocalDateTime? = null
                if (json["kept_at"] != null) {
                    keptAt = readDateTime(json, "kept_at")
                }
                var review: ReviewMark? = null
                if (json["review"] != null) {
                    review = ReviewMark.fromJson(json.getObject("review"))
                }
                return PhraseItem(id, versions, chosen, meaning, function, likelyReply, source, status, edited, addedAt,
                    reportReason, language, variety, cultureTip, keptAt, review)
            } catch (problem: IllegalArgumentException) {
                throw readingProblem(problem)
            }
        }
    }
}

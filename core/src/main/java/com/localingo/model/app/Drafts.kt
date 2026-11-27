package com.localingo.model.app

// Drafts.kt
//
// What this file does: it turns what a model wrote into the phrases the learner is asked to keep: from the translation
// of a check-in (the learner's main message in a simple and a fuller version, then the key phrases), and from a phrase
// set for a place. A draft is a PhraseItem with the status NEW; nothing is added to the learner's phrases until they say
// so.
//
// How it fits: the check-in and place presenters call draftsFrom and draftsFromSet and save what comes back
// (store.putPhrases). These are pure functions: the caller passes the phrases that already exist and the time.

import com.localingo.ai.framework.ContextIssue
import com.localingo.ai.framework.Conversation
import com.localingo.ai.framework.PhraseSet
import com.localingo.ai.framework.Translation
import com.localingo.ai.framework.normalizeText
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

// The level of the version that is chosen until the learner picks one.
private const val DEFAULT_LEVEL: String = "simple"

// The id of a draft before withIds gives it its own (a PhraseItem must have one).
private const val PENDING_ID: String = "pending"

// The time as it goes into the id of a place's phrase: 20261014_203000.
private val ID_TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss", Locale.ROOT)

// Every run of characters other than lower-case letters and digits, for making a place type safe for an id.
private val NOT_ID_CHARACTERS: Regex = Regex("[^a-z0-9]+")

// One draft before it becomes a PhraseItem: its versions, which one is chosen, and its meaning and function.
private class Draft(val versions: List<PhraseVersion>, val chosen: Int, val meaning: String, val function: String)

/**
 * The drafts of one check-in, in the order the learner sees them:
 * - first the learner's main message, with its simple and fuller versions in one item (the simple one is chosen); its
 *   meaning is what the learner wanted to say, from the approved [situation]. A translation with no versions (an older
 *   one) has no such item;
 * - then one item for each key phrase, with the phrase's own meaning, function, tone and region.
 * The source of every item is the check-in [checkInId], labeled with the conversation's title. A version or a key
 * phrase with no text is skipped.
 *
 * The likely reply of an item is what the other person most likely says next: the target text of the first partner line
 * after the first learner line that contains the item's text (compared with normalizeText); empty when no learner line
 * does. [existing] are the phrases the learner already has: a draft with the same text as a kept one is left out ("a
 * phrase already kept is not drafted again"), and so is a second draft with the same text as an earlier one. The ids are
 * "<checkInId>-1", "<checkInId>-2", ... and never one that [existing] already uses. Every item has the [language] key
 * and the [variety] (dialect text) it was made in; when [language] is given, only the phrases of [existing] of that
 * language count as kept. [count] says how many drafts are offered: the first one, two, or all of them (a draft left out
 * because the learner kept it already does not count). The first draft (the main message) carries the first culture
 * note of the translation as its tip, when there is one.
 */
fun draftsFrom(
    checkInId: String,
    situation: ContextIssue,
    conversation: Conversation,
    translation: Translation,
    now: LocalDateTime,
    existing: List<PhraseItem> = emptyList(),
    language: String = "",
    variety: String = "",
    count: PhrasesPerCheckIn = PhrasesPerCheckIn.ALL,
): List<PhraseItem> {
    val source = PhraseSource(SourceKind.CHECK_IN, checkInId, conversation.title)
    val drafts = ArrayList<Draft>()

    // The learner's main message: its versions that have a text, the simple one chosen (the first when none is simple).
    val versions = ArrayList<PhraseVersion>()
    for (version in translation.versions) {
        if (version.target.isNotBlank()) {
            versions.add(PhraseVersion(version.level, version.target, version.pronunciation, version.tone, version.region))
        }
    }
    if (versions.isNotEmpty()) {
        var chosen = 0
        for (index in versions.indices) {
            if (versions[index].level == DEFAULT_LEVEL) {
                chosen = index
                break
            }
        }
        drafts.add(Draft(versions, chosen, situation.intendedMessage, ""))
    }

    // Each key phrase that has a text.
    for (phrase in translation.keyPhrases) {
        if (phrase.target.isNotBlank()) {
            val version = PhraseVersion("", phrase.target, "", phrase.tone, phrase.region)
            drafts.add(Draft(listOf(version), 0, phrase.meaning, phrase.function))
        }
    }

    // The first culture note that has a text is the tip of the main message.
    var tip = ""
    for (note in translation.cultureNotes) {
        if (note.isNotBlank()) {
            tip = note
            break
        }
    }

    val items = ArrayList<PhraseItem>()
    for (position in drafts.indices) {
        val draft = drafts[position]
        // The first of the item's versions that a learner line contains decides the reply.
        var reply = ""
        for (version in draft.versions) {
            val found = likelyReply(version.text, translation)
            if (found != null) {
                reply = found
                break
            }
        }
        var cultureTip = ""
        if (position == 0) {
            cultureTip = tip
        }
        items.add(PhraseItem(PENDING_ID, draft.versions, draft.chosen, draft.meaning, draft.function, reply, source,
            PhraseStatus.NEW, false, now, language = language, variety = variety, cultureTip = cultureTip))
    }

    val offered = withIds(items, existing, checkInId, language)
    var limit = offered.size
    if (count == PhrasesPerCheckIn.ONE) {
        limit = 1
    } else if (count == PhrasesPerCheckIn.TWO) {
        limit = 2
    }
    return offered.take(limit)
}

/**
 * The drafts of a phrase set for a kind of place ([type], for example "gym"), in the set's order. The source is the
 * place, labeled with the type. A phrase set knows no likely reply, so it is empty. [existing] and the ids work as in
 * draftsFrom, with ids that start with the place type and the time ("place_gym_20261014_203000-1"). [language] and
 * [variety] are put on every item, as in draftsFrom.
 */
fun draftsFromSet(
    type: String,
    phraseSet: PhraseSet,
    now: LocalDateTime,
    existing: List<PhraseItem> = emptyList(),
    language: String = "",
    variety: String = "",
): List<PhraseItem> {
    val source = PhraseSource(SourceKind.PLACE, type, type)
    val items = ArrayList<PhraseItem>()
    for (phrase in phraseSet.phrases) {
        if (phrase.target.isNotBlank()) {
            val version = PhraseVersion("", phrase.target, phrase.pronunciation, phrase.tone, "")
            items.add(PhraseItem(PENDING_ID, listOf(version), 0, phrase.meaning, phrase.function, "", source,
                PhraseStatus.NEW, false, now, language = language, variety = variety))
        }
    }
    // The type made safe for an id: every run of other characters than letters and digits becomes one "_", and there
    // is no "_" at either end ("place" when nothing is left).
    var safeType = type.lowercase().replace(NOT_ID_CHARACTERS, "_").trim('_')
    if (safeType.isEmpty()) {
        safeType = "place"
    }
    return withIds(items, existing, "place_${safeType}_${ID_TIME.format(now)}", language)
}

/**
 * The id of the phrase set a phrase of a place practice belongs to: its id without the number at the end
 * ("place_gym_20261014_203000-2" is of the set "place_gym_20261014_203000"). The phrases of one set share it; a rating
 * of the set is kept under it.
 */
fun phraseSetIdOf(phraseId: String): String {
    return phraseId.substringBeforeLast('-')
}

// The target text of the first partner line after the first learner line that contains [text], or null when no learner
// line does or no partner line follows it.
private fun likelyReply(text: String, translation: Translation): String? {
    val wanted = normalizeText(text)
    if (wanted.isEmpty()) {
        return null
    }
    val lines = translation.lines
    var learnerLine = -1
    for (index in lines.indices) {
        if (lines[index].speaker == "user" && normalizeText(lines[index].target).contains(wanted)) {
            learnerLine = index
            break
        }
    }
    if (learnerLine < 0) {
        return null
    }
    for (index in learnerLine + 1 until lines.size) {
        if (lines[index].speaker == "partner") {
            return lines[index].target
        }
    }
    return null
}

// Gives each of [items] its id, and leaves out the ones that cannot be drafted: a phrase the learner kept already, and a
// repeat of an earlier draft of the same call. An id is [idPrefix], "-" and the smallest counter that no phrase in
// [existing] and no earlier draft uses.
private fun withIds(
    items: List<PhraseItem>,
    existing: List<PhraseItem>,
    idPrefix: String,
    language: String,
): List<PhraseItem> {
    // Every text the learner has kept in this language (every language when none is given), in comparable form.
    val kept = HashSet<String>()
    for (phrase in existing) {
        if (phrase.status == PhraseStatus.KEPT && (language.isEmpty() || phrase.language == language)) {
            for (version in phrase.versions) {
                kept.add(normalizeText(version.text))
            }
        }
    }
    val taken = HashSet<String>()
    for (phrase in existing) {
        taken.add(phrase.id)
    }
    val seen = HashSet<String>()
    val result = ArrayList<PhraseItem>()
    var counter = 0
    for (item in items) {
        val texts = ArrayList<String>()
        for (version in item.versions) {
            texts.add(normalizeText(version.text))
        }
        // Left out: it has a text the learner kept, or a text an earlier draft of this call had.
        var leftOut = false
        for (text in texts) {
            if (text in kept || text in seen) {
                leftOut = true
            }
        }
        if (leftOut) {
            continue
        }
        seen.addAll(texts)
        // The next counter that no phrase uses yet.
        counter = counter + 1
        while ("$idPrefix-$counter" in taken) {
            counter = counter + 1
        }
        taken.add("$idPrefix-$counter")
        result.add(item.copy(id = "$idPrefix-$counter"))
    }
    return result
}

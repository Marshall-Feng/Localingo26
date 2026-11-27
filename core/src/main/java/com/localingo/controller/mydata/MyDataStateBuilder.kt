package com.localingo.controller.mydata

// MyDataStateBuilder.kt
//
// What this file does: it builds the state of My data (everything the app saved on this phone, the newest first) from
// the store, finds what a session added to the profile, and lists the model files on the phone. These functions only
// read; they change nothing.
//
// How it fits: MyDataPresenter calls myDataStateOf after every change, with what only the presenter knows (the open
// "See why", the question, the message after a delete, the export). It reads the check-ins, phrases, real uses,
// places, ratings and languages from the store (AppStore), the places through the Places feature (placeEntries) and
// the counts of a language through the Languages feature (languageCounts).

import com.localingo.ai.framework.CatalogEntry
import com.localingo.ai.framework.Profile
import com.localingo.ai.framework.SavedRun
import com.localingo.ai.framework.valueAtPath
import com.localingo.controller.core.AppServices
import com.localingo.controller.languages.languageCounts
import com.localingo.controller.place.placeEntries
import com.localingo.model.app.AppStore
import com.localingo.model.app.Given
import com.localingo.model.app.PhraseStatus
import com.localingo.model.app.SourceKind
import com.localingo.model.app.dataSourceOn
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeParseException

// The keys of an object in a session's background changes that hold its text: a place's type, a mistake, a person's
// role. The first one found names the item.
private val NAMING_KEYS: List<String> = listOf("type", "mistake", "role")

/** One saved thing with the moment it sorts by (null: it has no date, and comes after every dated one). */
private class DatedItem(val time: LocalDateTime?, val item: DataItem)

/**
 * What the session [id] added to [profile] (null: nothing): for each of its `background_changes`, the list it went
 * into and its text. A change without a path or without a text is skipped.
 */
internal fun additionsOf(profile: Profile?, id: String): List<ProfileAddition> {
    val additions = ArrayList<ProfileAddition>()
    if (profile == null) {
        return additions
    }
    val sessions = profile.json.valueAtPath("history.sessions")
    if (sessions !is List<*>) {
        return additions
    }
    // The first session with this id.
    var session: Map<*, *>? = null
    for (candidate in sessions) {
        if (candidate is Map<*, *> && candidate["id"] == id) {
            session = candidate
            break
        }
    }
    if (session == null) {
        return additions
    }
    val changes = session["background_changes"]
    if (changes !is List<*>) {
        return additions
    }
    for (change in changes) {
        if (change !is Map<*, *>) {
            continue
        }
        val path = change["path"]
        if (path !is String) {
            continue
        }
        val text = textOfValue(change["value"])
        if (text != null) {
            additions.add(ProfileAddition(path, text))
        }
    }
    return additions
}

// The text of a value that a session added: a text itself, or an object with one text field that names it (see
// NAMING_KEYS). Null when there is none.
private fun textOfValue(value: Any?): String? {
    if (value is String) {
        return value
    }
    if (value is Map<*, *>) {
        for (key in NAMING_KEYS) {
            val text = value[key]
            if (text is String) {
                return text
            }
        }
    }
    return null
}

// The day written in [value] (""), or null when it is not a text or not a day.
private fun dayOrNull(value: Any?): LocalDate? {
    if (value !is String) {
        return null
    }
    try {
        return LocalDate.parse(value)
    } catch (error: DateTimeParseException) {
        return null
    }
}

// The short code of the language [key] ("ES") when the learner learns more than one ([several]), else "".
private fun codeOf(store: AppStore, key: String, several: Boolean): String {
    if (several) {
        return store.codeOf(key)
    }
    return ""
}

/**
 * The state of My data, built from the store of [services] and what the presenter keeps ([why], [ask], [removed],
 * [export]). Every language is listed, each item labeled with its language's code once the learner learns more than
 * one (a language owns its check-ins, phrases, real uses and ratings; places and the model files belong to none).
 */
internal fun myDataStateOf(
    services: AppServices,
    why: WhyOpen?,
    ask: Ask?,
    removed: Removed?,
    export: ExportState,
): MyDataState {
    val store = services.store
    val profile = store.profile
    val several = store.learnedLanguages.size > 1
    val dated = ArrayList<DatedItem>()

    addCheckIns(store, several, dated)
    addPhrases(store, several, dated)
    if (profile != null) {
        addRealUses(store, several, dated)
        addPlaces(store, profile, dated)
    }

    // Every rating the learner gave, in every language, dated by its day like a real use.
    for (rating in store.ratings) {
        val key = "rating:" + rating.kind.name + ":" + rating.sourceId
        val item = DataItem(key, DataKind.RATING, rating.label, rating.rating, rating.date, "",
            codeOf(store, rating.language, several), UsedFor.Rated(rating.kind))
        dated.add(DatedItem(rating.date.atStartOfDay(), item))
    }

    // One item for each language, when the learner learns more than one (the only language cannot be removed). They
    // have no date, so they come last, like the other undated ones.
    if (several) {
        for (language in store.learnedLanguages) {
            val item = DataItem("language:" + language.key, DataKind.LANGUAGE, language.name, null, null, "",
                store.codeOf(language.key), UsedFor.Holds(languageCounts(store, language.key)))
            dated.add(DatedItem(null, item))
        }
    }

    // The model files on the phone (the small model and the language models), last: they have no date.
    for (file in installedModels(services)) {
        val item = DataItem("model:file:" + file.fileName, DataKind.MODEL_FILE, file.fileName, file.megabytes, null,
            "", "", UsedFor.OnThisPhone)
        dated.add(DatedItem(null, item))
    }

    // The dated items first, the newest first; then the undated ones. The sort keeps the order of items that compare
    // equal (it is stable), so the undated ones stay in the order they were added above.
    dated.sortWith(Comparator { first, second ->
        val firstTime = first.time
        val secondTime = second.time
        if (firstTime != null && secondTime != null) {
            secondTime.compareTo(firstTime)
        } else if (firstTime != null) {
            -1
        } else if (secondTime != null) {
            1
        } else {
            0
        }
    })
    val items = ArrayList<DataItem>()
    for (entry in dated) {
        items.add(entry.item)
    }

    var checkInsOn = false
    var placesOn = false
    var voiceNotesOn = false
    if (profile != null) {
        checkInsOn = dataSourceOn(profile, "check_ins")
        placesOn = dataSourceOn(profile, "location_profile")
        voiceNotesOn = dataSourceOn(profile, "voice_notes")
    }
    return MyDataState(Switches(checkInsOn, placesOn, voiceNotesOn), items, why, ask, removed, export)
}

// Every check-in of every language. One the learner spoke is a note. It says what the learner wanted to say and what
// it was used for: the phrases it made and the title of its conversation.
private fun addCheckIns(store: AppStore, several: Boolean, dated: ArrayList<DatedItem>) {
    for (record in store.checkIns) {
        val checkIn = SavedRun.fromJson(record.checkIn)
        var kind = DataKind.CHECK_IN
        if (record.given == Given.VOICE) {
            kind = DataKind.NOTE
        }
        // What the learner wanted to say: the situation's message once the understanding step found it, else their
        // own words.
        val situation = checkIn.situation
        val text: String
        if (situation != null) {
            text = situation.intendedMessage
        } else {
            text = checkIn.words
        }
        var made = 0
        for (phrase in store.phrases) {
            if (isPhraseOfCheckIn(phrase, record.id)) {
                made = made + 1
            }
        }
        var title = ""
        val conversation = checkIn.conversation
        if (conversation != null) {
            title = conversation.title
        }
        val item = DataItem("checkin:" + record.id, kind, text, null, record.createdAt.toLocalDate(), "",
            codeOf(store, record.language, several), UsedFor.MadePhrases(made, title))
        dated.add(DatedItem(record.createdAt, item))
    }
}

// Every phrase the app keeps: kept and waiting ones, and the ones the learner reported (with their reason). A
// skipped phrase is deleted when its visit ends, so none is left to list.
private fun addPhrases(store: AppStore, several: Boolean, dated: ArrayList<DatedItem>) {
    for (phrase in store.phrases) {
        // What it was used for: the conversation it came from, or the kind of place it is for.
        val usedFor: UsedFor
        if (phrase.source.kind == SourceKind.CHECK_IN) {
            usedFor = UsedFor.FromCheckIn(phrase.source.label)
        } else {
            usedFor = UsedFor.FromPlace(phrase.source.id)
        }
        val key = "phrase:" + phrase.id
        val code = codeOf(store, phrase.language, several)
        if (phrase.status == PhraseStatus.KEPT || phrase.status == PhraseStatus.NEW) {
            // The day of a kept phrase is the day it was kept (for a phrase kept before that was saved, and for a
            // waiting one, the day it was drafted).
            val time = phrase.keptOrAddedAt
            val item = DataItem(key, DataKind.PHRASE, phrase.text, null, time.toLocalDate(), "", code, usedFor)
            dated.add(DatedItem(time, item))
        } else if (phrase.status == PhraseStatus.REPORTED) {
            val time = phrase.addedAt
            val item = DataItem(key, DataKind.REPORTED_PHRASE, phrase.text, null, time.toLocalDate(),
                phrase.reportReason, code, usedFor)
            dated.add(DatedItem(time, item))
        }
        // A SKIPPED phrase is not listed: it is deleted at the end of its visit (the app services sweep any that an
        // older version left).
    }
}

// The real uses of every language, from its profile's history.real_world_wins. An entry without a phrase is skipped;
// one without a usable date has none and comes last.
private fun addRealUses(store: AppStore, several: Boolean, dated: ArrayList<DatedItem>) {
    for (language in store.learnedLanguages) {
        val profile = store.profileFor(language.key)
        if (profile == null) {
            continue
        }
        val wins = profile.json.valueAtPath("history.real_world_wins")
        if (wins !is List<*>) {
            continue
        }
        // The index is the position in the list: the key names the real use by it.
        for (index in wins.indices) {
            val entry = wins[index]
            if (entry !is Map<*, *>) {
                continue
            }
            val phrase = entry["phrase"]
            if (phrase !is String) {
                continue
            }
            val day = dayOrNull(entry["date"])
            // What it was used for: where the phrase came from (the title of its conversation, or what the learner
            // said when they shared it). A blank context says nothing.
            var usedFor: UsedFor? = null
            val context = entry["context"]
            if (context is String && context.isNotBlank()) {
                usedFor = UsedFor.Context(context)
            }
            val item = DataItem("win:" + language.key + ":" + index, DataKind.REAL_USE, phrase, null, day, "",
                codeOf(store, language.key, several), usedFor)
            var time: LocalDateTime? = null
            if (day != null) {
                time = day.atStartOfDay()
            }
            dated.add(DatedItem(time, item))
        }
    }
}

// The learner's places, from [profile] (the active language's view; places are shared by every language). Each says
// how many phrases were kept for it.
private fun addPlaces(store: AppStore, profile: Profile, dated: ArrayList<DatedItem>) {
    for (entry in placeEntries(profile)) {
        // placeEntries gives only entries whose type is a text that is not blank.
        val typeValue = entry["type"]
        if (typeValue !is String) {
            continue
        }
        val type: String = typeValue
        var visits: Int? = null
        val visitsValue = entry["visits_per_week"]
        if (visitsValue is Number) {
            visits = visitsValue.toInt()
        }
        // The day the learner added the place, when the app saved it; a place a profile update added, or an older
        // one, has none and comes last.
        val added = dayOrNull(entry["added_at"])
        var kept = 0
        for (phrase in store.phrases) {
            val isKept = phrase.status == PhraseStatus.KEPT
            val isForPlace = phrase.source.kind == SourceKind.PLACE && phrase.source.id.equals(type, ignoreCase = true)
            if (isKept && isForPlace) {
                kept = kept + 1
            }
        }
        val item = DataItem("place:" + type, DataKind.PLACE, type, visits, added, "", "", UsedFor.KeptForPlace(kept))
        var time: LocalDateTime? = null
        if (added != null) {
            time = added.atStartOfDay()
        }
        dated.add(DatedItem(time, item))
    }
}

/** The model files the AI module reports as installed (the small model and the language models), in catalog order. */
fun installedModels(services: AppServices): List<CatalogEntry> {
    val installed = ArrayList<CatalogEntry>()
    for (entry in services.ai.catalog().entries) {
        if (services.ai.isInstalled(entry)) {
            installed.add(entry)
        }
    }
    return installed
}

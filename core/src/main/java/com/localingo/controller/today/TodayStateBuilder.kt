package com.localingo.controller.today

// TodayStateBuilder.kt
//
// What this file does: it builds the TodayState from what is saved (the profile of every language, the check-ins, the
// phrases, the nothing days) and from which steps run now. It also holds the small lookups the presenter's taps need:
// this week's phrases and the latest check-in with a translation. These are pure functions of the app services; they
// change nothing.
//
// How it fits: TodayPresenter calls todayStateOf every time the store or the running steps change, and when the screen
// attaches (the date may have changed).

import com.localingo.ai.framework.Profile
import com.localingo.ai.framework.RunState
import com.localingo.ai.framework.SavedRun
import com.localingo.ai.framework.valueAtPath
import com.localingo.controller.core.AppServices
import com.localingo.controller.core.OpenRun
import com.localingo.controller.core.RunPlace
import com.localingo.controller.core.openRunOf
import com.localingo.controller.core.ownLanguageName
import com.localingo.controller.core.voiceOffered
import com.localingo.controller.place.placeTypes
import com.localingo.model.app.CheckInRecord
import com.localingo.model.app.PhraseItem
import com.localingo.model.app.PhraseStatus
import com.localingo.model.app.dataSourceOn
import com.localingo.model.app.dueCards
import com.localingo.model.app.mondayOf
import com.localingo.model.app.weekOf
import com.localingo.model.app.winDaysOf
import java.time.LocalDate
import java.time.format.DateTimeParseException

/** One real use of a phrase read from a profile's history.real_world_wins: the [phrase] and the [date] it was used. */
private class RealUse(val date: LocalDate, val phrase: String)

/** A saved check-in ([record]) together with its run, read once ([run]). */
private class ReadCheckIn(val record: CheckInRecord, val run: SavedRun)

/** The state of Today from what the app [services] hold now. */
internal fun todayStateOf(services: AppServices): TodayState {
    val today = services.today()
    val store = services.store
    val profile: Profile? = store.profile
    val monday = mondayOf(today)

    // The week is one learner's, whatever the language: a check-in in any language fills its day, and so does a real
    // use. What Today lists (the phrases, the conversation, the practice) is the active language's.
    val records = store.checkIns
    val phrases = thisWeeksPhrases(services)

    // Each record is read as a run once.
    val checkIns = ArrayList<ReadCheckIn>()
    for (record in records) {
        checkIns.add(ReadCheckIn(record, SavedRun.fromJson(record.checkIn)))
    }

    // The open check-in: the latest one whose run can go on.
    var open: ReadCheckIn? = null
    for (checkIn in checkIns) {
        if (checkIn.run.resumable) {
            open = checkIn
        }
    }

    // Done today: a check-in was started today, or the learner said "Nothing today".
    var doneToday = today in store.nothingDays
    for (record in records) {
        if (record.createdAt.toLocalDate() == today) {
            doneToday = true
        }
    }

    // Where the check-in is. Switched off wins; then an open check-in; then what was done today.
    val status: CheckInStatus
    if (profile != null && !dataSourceOn(profile, "check_ins")) {
        status = CheckInStatus.OFF
    } else if (open != null) {
        if (services.running.isRunning(open.record.id)) {
            status = CheckInStatus.RUNNING
        } else if (open.run.state is RunState.Waiting) {
            status = CheckInStatus.WAITING
        } else {
            status = CheckInStatus.READY
        }
    } else if (doneToday) {
        status = CheckInStatus.DONE_TODAY
    } else {
        status = CheckInStatus.NONE
    }

    // How many of this week's phrases wait to be kept (they may lead the main key).
    var newCount = 0
    for (phrase in phrases) {
        if (phrase.status == PhraseStatus.NEW) {
            newCount = newCount + 1
        }
    }

    // The days of the week: the days of every check-in, the nothing days and the days of a real use in any language.
    val checkInDays = HashSet<LocalDate>()
    for (record in records) {
        checkInDays.add(record.createdAt.toLocalDate())
    }
    val winDays = HashSet<LocalDate>()
    for (language in store.learnedLanguages) {
        val languageProfile = store.profileFor(language.key)
        if (languageProfile != null) {
            winDays.addAll(winDaysOf(languageProfile))
        }
    }

    // The goal is for a week of one learner: the real uses of every language count.
    var weekUses = 0
    val nextMonday = monday.plusDays(7)
    for (language in store.learnedLanguages) {
        for (use in realUsesOf(store.profileFor(language.key))) {
            if (use.date >= monday && use.date < nextMonday) {
                weekUses = weekUses + 1
            }
        }
    }

    var places: List<String> = emptyList()
    var ownLanguage = ""
    if (profile != null) {
        places = placeTypes(profile)
        ownLanguage = ownLanguageName(profile)
    }

    // Gallito's bubble says where the open check-in's run is and quotes what the learner said in it. A model problem
    // is never told on Today (see todayRunOf).
    var openRun: OpenRun? = null
    var openWords: String? = null
    if (open != null) {
        openRun = todayRunOf(openRunOf(open.run, services.running.whereIs(open.record.id)))
        val words = open.run.words
        if (words.isNotBlank()) {
            openWords = words
        }
    }

    return TodayState(
        date = today,
        checkIn = status,
        voiceOffered = voiceOffered(services, profile),
        newCount = newCount,
        week = weekOf(today, checkInDays, store.nothingDays, winDays),
        canPractice = latestWithTranslation(store.activeCheckIns) != null,
        weekUses = weekUses,
        useGoal = store.settings.realUseGoal,
        reviewDue = dueCards(store.activePhrases, today).size,
        places = places,
        needsSetup = !services.models.isReady(),
        open = openRun,
        openWords = openWords,
        // The hint's need: the card asks the question (nothing done or open today) and a check-in could run now.
        needsCheckIn = status == CheckInStatus.NONE && services.models.isReady(),
        ownLanguage = ownLanguage,
    )
}

/**
 * Where the open check-in's run is, as Today tells it: [run] (what openRunOf says) without any model problem. Today is
 * the learner's home, and a busy free model or a step that failed is not news for it. The problem is shown where it matters: on the check-in's
 * own page, when the learner goes on with it. So:
 * - a failed step gives null: the check-in is simply ready to go on (CheckInStatus.READY), with no tag and no
 * problem's words;
 * - a step that waits out a short rate limit is just working: the seconds left are dropped;
 * - anything else is [run] unchanged (null stays null).
 */
internal fun todayRunOf(run: OpenRun?): OpenRun? {
    if (run == null) {
        return null
    }
    if (run.place == RunPlace.NEEDS_RETRY) {
        return null
    }
    if (run.place == RunPlace.WORKING && run.retryIn != null) {
        return OpenRun(RunPlace.WORKING, run.step)
    }
    return run
}

/**
 * This week's new and kept phrases of the active language, the newest first (phrases drafted together stay in their
 * order). A kept phrase counts from the day it was kept, a waiting one (and a phrase kept before that was saved) from
 * the day it was drafted.
 */
internal fun thisWeeksPhrases(services: AppServices): List<PhraseItem> {
    val monday = mondayOf(services.today())
    val phrases = ArrayList<PhraseItem>()
    for (phrase in services.store.activePhrases) {
        val listed = phrase.status == PhraseStatus.NEW || phrase.status == PhraseStatus.KEPT
        if (listed && phrase.keptOrAddedAt.toLocalDate() >= monday) {
            phrases.add(phrase)
        }
    }
    // The newest first. The sort is stable: phrases of the same moment keep their order.
    phrases.sortWith(Comparator { first, second -> second.keptOrAddedAt.compareTo(first.keptOrAddedAt) })
    return phrases
}

/** The latest of [records] whose translation exists (an approved or shown one), or null when none has one. */
internal fun latestWithTranslation(records: List<CheckInRecord>): CheckInRecord? {
    var latest: CheckInRecord? = null
    for (record in records) {
        if (SavedRun.fromJson(record.checkIn).translation != null) {
            latest = record
        }
    }
    return latest
}

// The real uses in the history of [profile] (null: none), in order. An entry that is not an object with a text phrase
// and a text date in the form is skipped.
private fun realUsesOf(profile: Profile?): List<RealUse> {
    val uses = ArrayList<RealUse>()
    if (profile == null) {
        return uses
    }
    val wins = profile.json.valueAtPath("history.real_world_wins")
    if (wins !is List<*>) {
        return uses
    }
    for (win in wins) {
        if (win !is Map<*, *>) {
            continue
        }
        val phrase = win["phrase"]
        val dateText = win["date"]
        if (phrase !is String || dateText !is String) {
            continue
        }
        // A date that cannot be read skips the entry, so a profile edited by hand never stops Today.
        try {
            uses.add(RealUse(LocalDate.parse(dateText), phrase))
        } catch (error: DateTimeParseException) {
            continue
        }
    }
    return uses
}

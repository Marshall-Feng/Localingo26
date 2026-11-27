package com.localingo.controller.mydata

// CheckInRemoval.kt
//
// What this file does: it removes a check-in with what it takes with it: the record, its phrases, what only its
// session added to the profile (the store's removeSession) and, when asked, the real uses of its phrases. It also finds
// those phrases and real uses, so the caller can ask the learner about them first. Nothing is removed here without the
// learner's yes: each caller asks first.
//
// How it fits: My data (MyDataPresenter) calls deleteCheckIn after its question. The check-in's own screen (CheckInPresenter) is told to let the check-in go.

import com.localingo.controller.checkin.CheckInPresenter
import com.localingo.controller.core.AppServices
import com.localingo.controller.core.CheckInMode
import com.localingo.controller.core.Route
import com.localingo.model.app.AppStore
import com.localingo.model.app.PhraseItem
import com.localingo.model.app.SourceKind
import com.localingo.model.app.winIndexesFor
import com.localingo.model.app.withoutWins

/** True when [phrase] was made by the check-in [id]. */
internal fun isPhraseOfCheckIn(phrase: PhraseItem, id: String): Boolean {
    return phrase.source.kind == SourceKind.CHECK_IN && phrase.source.id == id
}

/**
 * Every text of the phrases the check-in [id] made: each way of saying each phrase (its versions), then the phrase as
 * the learner chose it. Phrases are compared with every way of saying them, everywhere in the app.
 */
internal fun phraseTextsOfCheckIn(store: AppStore, id: String): List<String> {
    val texts = ArrayList<String>()
    for (phrase in store.phrases) {
        if (isPhraseOfCheckIn(phrase, id)) {
            for (version in phrase.versions) {
                texts.add(version.text)
            }
            texts.add(phrase.text)
        }
    }
    return texts
}

/**
 * The positions, in the profile's real uses, of the phrases of the check-in [id] that the learner marked on or after
 * the check-in's day (an earlier use of the same words was not about this check-in). Empty when the check-in or its
 * language's profile is not there.
 */
internal fun usesOf(services: AppServices, id: String): List<Int> {
    val store = services.store
    val record = store.checkIn(id)
    if (record == null) {
        return emptyList()
    }
    val profile = store.profileFor(record.language)
    if (profile == null) {
        return emptyList()
    }
    val day = record.createdAt.toLocalDate()
    return winIndexesFor(profile, phraseTextsOfCheckIn(store, id), day)
}

/**
 * Removes the check-in [id]: the record, its phrases, what only its session added to the profile and, when
 * [removeUses] is true, the real uses of its phrases. The check-in screen lets it go if it holds it. Gives back how
 * much went, for Gallito's message.
 */
internal fun deleteCheckIn(services: AppServices, id: String, removeUses: Boolean): Removed {
    val store = services.store
    // The check-in screen lets the check-in go (a step that runs is stopped). The app services keep one presenter for
    // each route; the check-in's is always a CheckInPresenter, so the cast ("as") cannot fail.
    val checkInPresenter = services.presenter(Route.CheckIn(CheckInMode.TYPE)) as CheckInPresenter
    checkInPresenter.forget(id)

    // The real uses are found before anything is removed (finding them needs the phrases and the check-in), and
    // removed first, while their positions are still right.
    var uses: List<Int> = emptyList()
    if (removeUses) {
        uses = usesOf(services, id)
    }

    // The real uses and the session are in the profile of the language the check-in was made in.
    var profileThings = 0
    val record = store.checkIn(id)
    if (record != null) {
        val language = record.language
        if (uses.isNotEmpty()) {
            store.edit(language, withoutWins(uses))
        }
        try {
            profileThings = store.removeSession(language, id).removed.size
        } catch (error: IllegalArgumentException) {
            // A profile with no session of this id (the check-in never reached the profile) is left as it is.
        }
    }

    val phrases = store.removePhrases({ phrase -> isPhraseOfCheckIn(phrase, id) })
    store.removeCheckIn(id)
    return Removed(phrases, profileThings, uses.size)
}

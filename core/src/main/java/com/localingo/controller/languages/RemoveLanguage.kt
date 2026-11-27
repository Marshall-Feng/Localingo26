package com.localingo.controller.languages

// RemoveLanguage.kt
//
// What this file does: it removes a language the learner learns, after the learner said yes to the question. What
// goes: the language's phrases, check-ins, sessions, real uses and its part of the profile, and the shared items (an
// interest, a place, a person) that only its sessions added. A shared item that a session of another language also
// added stays. Before that, it counts what the language holds, so the question can say how much goes.
//
// How it fits: Settings and My data ask the question (with removalQuestion and languageCounts) and call removeLanguage
// on yes. It works on the saved data (AppStore) through the app services (AppServices.replaceData), which stop a step
// that runs and make every screen's presenter again.

import com.localingo.ai.framework.Profile
import com.localingo.ai.framework.asJsonListOrNull
import com.localingo.ai.framework.asJsonObjectOrNull
import com.localingo.ai.framework.valueAtPath
import com.localingo.controller.core.AppServices
import com.localingo.model.app.AppStore
import com.localingo.model.app.LearnedLanguage

/**
 * How much of a language is saved: its [phrases], [checkIns], [uses] (real-world uses) and [sessions] (what its
 * check-ins added to the profile).
 */
data class LanguageCounts(val phrases: Int, val checkIns: Int, val uses: Int, val sessions: Int)

/** The question before a language is removed: which language ([key], [name]) and [counts] of what goes with it. */
data class RemovalQuestion(val key: String, val name: String, val counts: LanguageCounts)

/** The counts of what the language [key] of [store] holds: all zero for a language that is not learned. */
fun languageCounts(store: AppStore, key: String): LanguageCounts {
    var phrases = 0
    for (phrase in store.phrases) {
        if (phrase.language == key) {
            phrases = phrases + 1
        }
    }
    var checkIns = 0
    for (checkIn in store.checkIns) {
        if (checkIn.language == key) {
            checkIns = checkIns + 1
        }
    }
    // The real uses and the sessions are lists in the language's profile; a missing list counts as zero.
    val profile: Profile? = store.profileFor(key)
    val uses = listSizeAt(profile, "history.real_world_wins")
    val sessions = listSizeAt(profile, "history.sessions")
    return LanguageCounts(phrases = phrases, checkIns = checkIns, uses = uses, sessions = sessions)
}

/**
 * The question for removing the language [key] of [store], or null when it cannot be removed: the learner does not
 * learn it, or it is the last one.
 */
fun removalQuestion(store: AppStore, key: String): RemovalQuestion? {
    var language: LearnedLanguage? = null
    for (learned in store.learnedLanguages) {
        if (learned.key == key) {
            language = learned
            break
        }
    }
    if (language == null) {
        return null
    }
    // The last language cannot be removed: the app always has one to follow.
    if (store.learnedLanguages.size < 2) {
        return null
    }
    return RemovalQuestion(key, language.name, languageCounts(store, key))
}

/**
 * Removes the language [key] with its data (see the top of the file), using the app [services]. A step that runs is
 * stopped first and every screen's presenter is made again (AppServices.replaceData), so no screen holds a check-in or
 * a phrase that is gone. When it is the active language, the store makes the first of the others active. Does nothing
 * for a language that is not learned or is the last one.
 */
fun removeLanguage(services: AppServices, key: String) {
    val store = services.store
    if (removalQuestion(store, key) == null) {
        return
    }
    services.replaceData({
        // First the ids of the language's sessions, read before anything changes: each removal below changes the
        // profile, so the list is not read again while the sessions go.
        val sessionIds = ArrayList<String>()
        val profile = store.profileFor(key)
        if (profile != null) {
            val sessions = asJsonListOrNull(profile.json.valueAtPath("history.sessions"))
            if (sessions != null) {
                for (entry in sessions) {
                    val session = asJsonObjectOrNull(entry)
                    if (session != null) {
                        val id = session["id"]
                        if (id is String) {
                            sessionIds.add(id)
                        }
                    }
                }
            }
        }
        // Each session goes with the shared items only it added (a shared item that another language's session also
        // added is handed to that session and stays).
        for (id in sessionIds) {
            try {
                store.removeSession(key, id)
            } catch (error: IllegalArgumentException) {
                // A session that cannot be found again is skipped: the language's file goes anyway.
            }
        }
        // Then the language itself: its file, phrases and check-ins.
        store.removeLanguage(key)
    })
}

// The number of entries in the list at [path] of [profile]; zero when there is no profile or no list there.
private fun listSizeAt(profile: Profile?, path: String): Int {
    if (profile == null) {
        return 0
    }
    val list = asJsonListOrNull(profile.json.valueAtPath(path))
    if (list == null) {
        return 0
    }
    return list.size
}

package com.localingo.controller.review

// ReviewPresenter.kt
//
// What this file does: it decides what a tap on the Review tab does. It lists the kept phrases and takes "I used it"
// with one tap: a win with today's date goes into the profile (history.real_world_wins), so Today's week dot gets its
// star and the phrase's count goes up. No proof is asked: a text message or a try counts. Deleting a phrase (after a
// confirm) removes the phrase only; the learner's history in the profile stays.
//
// How it fits: the app services (AppServices) make one ReviewPresenter for the route Route.Review; the screen
// (view/review/ReviewScreen.kt) draws its ReviewState and calls its ReviewActions. Today calls focus when the learner
// opens a kept phrase there. "Start" opens a round (ReviewRoundPresenter); the rules of the boxes are in
// model/app/Review.kt.

import com.localingo.ai.framework.Profile
import com.localingo.ai.framework.valueAtPath
import com.localingo.controller.core.AppServices
import com.localingo.controller.core.Presenter
import com.localingo.controller.core.goalReachedNow
import com.localingo.controller.core.Route
import com.localingo.controller.core.VoiceStatus
import com.localingo.controller.core.languageTagFor
import com.localingo.controller.core.voiceTagOf
import com.localingo.model.app.PhraseItem
import com.localingo.model.app.PhraseStatus
import com.localingo.model.app.SourceKind
import com.localingo.model.app.dueCards
import com.localingo.model.app.nextReviewDay
import com.localingo.model.app.timesUsed
import com.localingo.model.app.withWin
import java.time.LocalDateTime

/** The presenter of the Review tab, with the app's [services]. */
class ReviewPresenter(private val services: AppServices) :
    Presenter<ReviewState>(reviewStateOf(services, null, null, null, 0)),
    ReviewActions {

    private val store = services.store

    // What only this presenter knows: the phrase to scroll to, the one just used, the one asked about.
    private var focused: String? = null
    private var justUsed: String? = null
    private var confirmDelete: String? = null

    // How many times a real use reached the week's goal (each one is Gallito's confetti toss).
    private var confetti: Int = 0

    // The function given to the store, kept so that dispose can take the same one off again.
    private val refresher: () -> Unit = { refresh() }

    init {
        store.addListener(refresher)
    }

    /** The app dropped this presenter: it stops listening to the store. */
    override fun dispose() {
        store.removeListener(refresher)
    }

    // The phrases may have changed while the tab was away (a new one was added): the list is built again.
    override fun onAttached() {
        refresh()
    }

    // The phone's speech engine became ready: the "Hear it" buttons say so.
    override fun phoneChanged() {
        refresh()
    }

    /** Scrolls the screen to the phrase [id] the next time it is shown (Today opened it). */
    fun focus(id: String) {
        focused = id
        justUsed = null
        refresh()
    }

    // Builds the state again from the store and what this presenter remembers.
    private fun refresh() {
        state = reviewStateOf(services, focused, justUsed, confirmDelete, confetti)
    }

    override fun used(id: String) {
        val phrase = keptPhrase(id)
        if (phrase == null) {
            return
        }
        justUsed = id
        // One tap, one win in the phrase's own language (the active one for a phrase that names none): the phrase as
        // the learner has it, and where it came from.
        var language = phrase.language
        if (language.isEmpty()) {
            val active = store.activeLanguage
            if (active == null) {
                return
            }
            language = active
        }
        store.edit(language, withWin(services.today(), phrase.text, phrase.source.label))
        // The week's goal reached with this use: Gallito throws his confetti (once a week).
        if (goalReachedNow(services)) {
            confetti = confetti + 1
        }
        refresh()
    }

    override fun hear(id: String) {
        val phrase = keptPhrase(id)
        if (phrase == null) {
            return
        }
        // The phrase is read in the language it was made in.
        val tag = voiceTagOf(store, phrase.language)
        if (tag == null) {
            return
        }
        if (services.speaker.available(tag)) {
            services.speaker.speak(phrase.text, tag)
        }
    }

    override fun askDelete(id: String) {
        if (keptPhrase(id) == null) {
            return
        }
        confirmDelete = id
        justUsed = null
        refresh()
    }

    override fun confirm() {
        val id = confirmDelete
        if (id == null) {
            return
        }
        confirmDelete = null
        if (focused == id) {
            focused = null
        }
        // The phrase only: what the profile holds (wins, vocabulary) is the learner's history and stays.
        store.removePhrases({ phrase -> phrase.id == id })
        refresh()
    }

    override fun cancel() {
        confirmDelete = null
        refresh()
    }

    override fun startReview() {
        if (state.dueToday > 0) {
            services.navigator.go(Route.ReviewRound)
        }
    }

    // The kept phrase with the id [id], in any language, or null when there is none.
    private fun keptPhrase(id: String): PhraseItem? {
        for (phrase in store.phrases) {
            if (phrase.id == id && phrase.status == PhraseStatus.KEPT) {
                return phrase
            }
        }
        return null
    }
}

/** The kept phrases that share one source (its kind and its id), in the order they were drafted. */
private class SourceGroup(val kind: SourceKind, val id: String, val phrases: ArrayList<PhraseItem>)

// The language tag of the phrases: from the target language of the active profile, in its one standard (null: no
// profile, or the phone does not know the language).
private fun reviewVoiceTag(services: AppServices): String? {
    val profile = services.store.profile
    if (profile == null) {
        return null
    }
    val language = profile.json.valueAtPath("target_language.language")
    if (language !is String) {
        return null
    }
    return languageTagFor(language)
}

// The state of the Review tab from what is saved, with what the presenter remembers ([focused], [justUsed],
// [confirmDelete], [confetti]). The kept phrases are grouped by where they came from; the group with the phrase kept
// most recently comes first (a phrase counts from the day it was kept, or from the day it was drafted when that was not
// saved: like Today and My data); inside a group the phrases keep the order they were drafted in.
private fun reviewStateOf(
    services: AppServices,
    focused: String?,
    justUsed: String?,
    confirmDelete: String?,
    confetti: Int,
): ReviewState {
    val store = services.store
    val profile = store.profile

    // The groups, in the order their first phrase appears.
    val sourceGroups = ArrayList<SourceGroup>()
    for (phrase in store.activePhrases) {
        if (phrase.status != PhraseStatus.KEPT) {
            continue
        }
        var group: SourceGroup? = null
        for (existing in sourceGroups) {
            if (existing.kind == phrase.source.kind && existing.id == phrase.source.id) {
                group = existing
                break
            }
        }
        if (group == null) {
            group = SourceGroup(phrase.source.kind, phrase.source.id, ArrayList())
            sourceGroups.add(group)
        }
        group.phrases.add(phrase)
    }

    // The group with the latest phrase first. The sort is stable: groups of the same moment keep their order.
    sourceGroups.sortWith(Comparator { first, second -> latestOf(second).compareTo(latestOf(first)) })

    val groups = ArrayList<ReviewGroup>()
    for (group in sourceGroups) {
        val reviewPhrases = ArrayList<ReviewPhrase>()
        for (phrase in group.phrases) {
            reviewPhrases.add(ReviewPhrase(phrase, timesUsedOf(profile, phrase)))
        }
        // The group's label is the source label of its first phrase.
        groups.add(ReviewGroup(group.phrases[0].source.label, reviewPhrases))
    }

    // "Hear it": shown only with a language tag; the phone says whether it can speak it and whether it is starting.
    val tag = reviewVoiceTag(services)
    var voiceAvailable = false
    var voiceStarting = false
    if (tag != null) {
        voiceAvailable = services.speaker.available(tag)
        voiceStarting = services.speaker.status(tag) == VoiceStatus.STARTING
    }

    // The spaced review of the active language's kept phrases: how many are due today, and the next day one is due.
    val today = services.today()
    val due = dueCards(store.activePhrases, today).size
    return ReviewState(
        groups = groups,
        focused = focused,
        justUsed = justUsed,
        confirmDelete = confirmDelete,
        voiceTag = tag,
        voiceAvailable = voiceAvailable,
        voiceStarting = voiceStarting,
        dueToday = due,
        nextReview = nextReviewDay(store.activePhrases, today),
        // The hint's need: phrases are due, and no delete question is open (nothing reacts near a delete).
        needsReview = due > 0 && confirmDelete == null,
        confetti = confetti,
    )
}

// The moment the latest phrase of [group] counts from (when it was kept, or drafted).
private fun latestOf(group: SourceGroup): LocalDateTime {
    var latest = group.phrases[0].keptOrAddedAt
    for (phrase in group.phrases) {
        if (phrase.keptOrAddedAt > latest) {
            latest = phrase.keptOrAddedAt
        }
    }
    return latest
}

// How many times the learner used [phrase] in real life, counting every version of it (0 without a profile).
private fun timesUsedOf(profile: Profile?, phrase: PhraseItem): Int {
    if (profile == null) {
        return 0
    }
    val texts = ArrayList<String>()
    for (version in phrase.versions) {
        texts.add(version.text)
    }
    return timesUsed(profile, texts)
}

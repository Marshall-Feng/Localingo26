package com.localingo.controller.review

// ReviewRoundPresenter.kt
//
// What this file does: it runs a round of the spaced review. It takes the due cards of the active language (at most
// ROUND_SIZE, the oldest due first), asks them one at a time, and saves each first answer at once with the new box and
// due day, so leaving in the middle loses nothing. A card answered "Again" comes back once at the end of the round; its
// second answer is practice only. The learner grades themself: no text is compared. The typed text, the order of the
// round and the position live here and nowhere else. Audio plays only when the learner taps "Hear it" after Show. Each
// answer gets a short vibration (Got it: SUCCESS, Again: ERROR, the answer that ends the round: CELEBRATE), only as the
// answer to the learner's tap.
//
// How it fits: the app services (AppServices) make one ReviewRoundPresenter for the route Route.ReviewRound; the screen
// (view/review/ReviewRoundScreen.kt) draws its ReviewRoundState and calls its ReviewRoundActions. The rules of the
// boxes (which cards are due, what an answer does to a card) are in model/app/Review.kt. A round in the middle is not
// kept when the app is closed; every first
// answer is saved already.

import com.localingo.controller.core.UnsavedProgress
import com.localingo.controller.core.AppServices
import com.localingo.controller.core.Haptic
import com.localingo.controller.core.Presenter
import com.localingo.controller.core.Route
import com.localingo.controller.core.VoiceStatus
import com.localingo.controller.core.voiceTagOf
import com.localingo.model.app.PhraseItem
import com.localingo.model.app.PhraseStatus
import com.localingo.model.app.ROUND_SIZE
import com.localingo.model.app.answeredPhrase
import com.localingo.model.app.dueCards
import java.time.LocalDate
import com.localingo.model.app.highlightsForActiveLanguage

/** One showing of a card: the phrase's [id], and whether it is the [repeat] of a card that was answered "Again". */
private class RoundEntry(val id: String, val repeat: Boolean)

/**
 * The round that is under way. [day] and [language] are what it was started for. [queue] holds the cards in order and
 * grows by the repeats.
 */
private class Round(val day: LocalDate, val language: String, val queue: ArrayList<RoundEntry>) {
    // The position of the card that is asked now.
    var index: Int = 0

    // Show was pressed for that card.
    var turned: Boolean = false

    // What the learner typed before Show (memory only).
    var typed: String = ""

    // How many cards got their first answer, and how many of those were "Got it".
    var answered: Int = 0
    var gotIt: Int = 0

    // How the round ended, once it is over.
    var summary: RoundSummary? = null

    // The answer just given (true: Got it), until the next Show: the state's answer.
    var answer: Boolean? = null
}

/** The state before the first screen: nothing asked, no summary. The first attach starts the round before any draw. */
private val EMPTY_ROUND: ReviewRoundState = ReviewRoundState(
    card = null,
    turned = false,
    typed = "",
    position = 0,
    length = 0,
    repeat = false,
    summary = null,
    voiceTag = null,
    voiceAvailable = false,
    voiceStarting = false,
    answer = null,
)

/** The presenter of a round of the spaced review, with the app's [services]. */
class ReviewRoundPresenter(private val services: AppServices) :
    Presenter<ReviewRoundState>(EMPTY_ROUND),
    ReviewRoundActions,
    UnsavedProgress {

    // A round that has answers and no summary yet would start again; each grade itself is saved with its card.
    override fun hasUnsavedProgress(): Boolean {
        val current = round
        return current != null && current.summary == null && current.answered > 0
    }

    private val store = services.store

    // The round that is under way, or null before the first one (and after a finished one was left).
    private var round: Round? = null

    // True while this presenter saves an answer. The store then tells its listeners, and the round is drawn once,
    // after the whole answer, not in the middle of it.
    private var saving: Boolean = false

    // The phrases changed (one of the round's cards may have been deleted somewhere else): a card that cannot be asked
    // any more is skipped. This function is given to the store and kept so that dispose can take the same one off.
    private val refresher: () -> Unit = { phrasesChanged() }

    init {
        store.addListener(refresher)
    }

    /** The app dropped this presenter: it stops listening to the store. */
    override fun dispose() {
        store.removeListener(refresher)
    }

    // A screen is shown. The round that was left in the middle goes on when it was started today, in the active
    // language; otherwise a new round starts from what is due now.
    override fun onAttached() {
        val current = round
        if (current == null || current.day != services.today() || current.language != activeLanguageKey()) {
            begin()
        } else {
            settle(current)
            refresh()
        }
    }

    // The learner went to another screen on purpose: a round that was over is over for good, so the next visit starts a
    // new one. A round in the middle is kept for the next visit (turning the phone is only a detach and an attach, and
    // never calls this).
    override fun left() {
        val current = round
        if (current != null && current.summary != null) {
            round = null
        }
    }

    // The phone's speech engine became ready: "Hear it" says so.
    override fun phoneChanged() {
        refresh()
    }

    // The store told of a change. While this presenter saves an answer, the answer itself draws the round afterwards.
    private fun phrasesChanged() {
        val current = round
        if (current != null && !saving) {
            settle(current)
            refresh()
        }
    }

    // Starts a round of the cards that are due now: the first ROUND_SIZE, in the order of Review.kt.
    private fun begin() {
        val cards = dueCards(store.activePhrases, services.today())
        val queue = ArrayList<RoundEntry>()
        for (card in cards) {
            if (queue.size == ROUND_SIZE) {
                break
            }
            queue.add(RoundEntry(card.id, false))
        }
        val started = Round(services.today(), activeLanguageKey(), queue)
        round = started
        settle(started)
        refresh()
    }

    // The phrase of [entry] while it is still a kept phrase, or null: a card whose phrase was deleted (or is no longer
    // kept) is skipped.
    private fun cardOf(entry: RoundEntry): PhraseItem? {
        for (phrase in store.phrases) {
            if (phrase.id == entry.id && phrase.status == PhraseStatus.KEPT) {
                return phrase
            }
        }
        return null
    }

    // Moves [current] to the first card that can still be asked, and ends the round when there is none.
    private fun settle(current: Round) {
        while (current.summary == null && current.index < current.queue.size &&
            cardOf(current.queue[current.index]) == null) {
            current.index = current.index + 1
        }
        if (current.summary == null && current.index >= current.queue.size) {
            current.turned = false
            val stillDue = dueCards(store.activePhrases, services.today()).size
            current.summary = RoundSummary(current.answered, current.gotIt, stillDue)
        }
    }

    // The card that is asked now in [current], or null when the round is over.
    private fun cardNow(current: Round): PhraseItem? {
        if (current.summary != null) {
            return null
        }
        if (current.index >= current.queue.size) {
            return null
        }
        return cardOf(current.queue[current.index])
    }

    // ----- The actions -----

    override fun type(text: String) {
        val current = round
        if (current == null) {
            return
        }
        if (cardNow(current) == null || current.turned || current.typed == text) {
            return
        }
        current.typed = text
        refresh()
    }

    override fun show() {
        val current = round
        if (current == null) {
            return
        }
        if (cardNow(current) == null || current.turned) {
            return
        }
        current.turned = true
        current.answer = null
        refresh()
    }

    override fun again() {
        answer(false)
    }

    override fun gotIt() {
        answer(true)
    }

    // A grade ([gotIt] true for "Got it"), only after Show. The first showing of a card saves its new mark at once,
    // and an "Again" card is put at the end once; the repeat changes nothing.
    private fun answer(gotIt: Boolean) {
        val current = round
        if (current == null) {
            return
        }
        val card = cardNow(current)
        if (card == null || !current.turned) {
            return
        }
        val entry = current.queue[current.index]
        if (!entry.repeat) {
            // The save makes the store tell its listeners; "saving" keeps them from drawing half an answer. "finally"
            // turns it off again even when the save throws.
            saving = true
            try {
                store.putPhrases(listOf(answeredPhrase(card, gotIt, services.today())))
            } finally {
                saving = false
            }
            current.answered = current.answered + 1
            if (gotIt) {
                current.gotIt = current.gotIt + 1
            } else {
                current.queue.add(RoundEntry(entry.id, true))
            }
        }
        current.index = current.index + 1
        current.turned = false
        current.typed = ""
        current.answer = gotIt
        settle(current)
        // The feel of the learner's answer, played after settle because only then is it known whether this answer
        // ended the round. One pattern only: a new one would cancel the one before. A round that ends any other way (a
        // card deleted elsewhere) never vibrates: it is not an answer to the learner's tap.
        if (current.summary != null) {
            services.haptics.play(Haptic.CELEBRATE)
        } else if (gotIt) {
            services.haptics.play(Haptic.SUCCESS)
        } else {
            services.haptics.play(Haptic.ERROR)
        }
        refresh()
    }

    override fun hear() {
        val current = round
        if (current == null) {
            return
        }
        val card = cardNow(current)
        if (card == null || !current.turned) {
            return
        }
        // The phrase is read in the language it was made in.
        val tag = voiceTagOf(store, card.language)
        if (tag == null) {
            return
        }
        if (services.speaker.available(tag)) {
            services.speaker.speak(card.text, tag)
        }
    }

    override fun anotherRound() {
        val current = round
        if (current == null) {
            return
        }
        val summary = current.summary
        if (summary == null) {
            return
        }
        if (summary.stillDue > 0) {
            begin()
        }
    }

    override fun close() {
        if (services.navigator.current is Route.ReviewRound) {
            services.navigator.back()
        }
    }

    // ----- The state -----

    // The key of the active language, or "" when the learner has none yet.
    private fun activeLanguageKey(): String {
        val active = store.activeLanguage
        if (active == null) {
            return ""
        }
        return active
    }

    // Builds the state from the round (nothing changes before the first round).
    private fun refresh() {
        val current = round
        if (current == null) {
            return
        }
        val card = cardNow(current)
        var tag: String? = null
        var position = current.queue.size
        var repeat = false
        if (card != null) {
            tag = voiceTagOf(store, card.language)
            position = current.index + 1
            repeat = current.queue[current.index].repeat
        }
        var voiceAvailable = false
        var voiceStarting = false
        if (tag != null) {
            voiceAvailable = services.speaker.available(tag)
            voiceStarting = services.speaker.status(tag) == VoiceStatus.STARTING
        }
        // The text typed and the last answer belong to the card that is asked.
        var typed = ""
        var answer: Boolean? = null
        if (card != null) {
            typed = current.typed
            if (!current.turned) {
                answer = current.answer
            }
        }
        state = ReviewRoundState(
            card = card,
            turned = card != null && current.turned,
            typed = typed,
            position = position,
            length = current.queue.size,
            repeat = repeat,
            summary = current.summary,
            voiceTag = tag,
            voiceAvailable = voiceAvailable,
            voiceStarting = voiceStarting,
            answer = answer,
            highlights = highlightsForActiveLanguage(store),
        )
    }
}

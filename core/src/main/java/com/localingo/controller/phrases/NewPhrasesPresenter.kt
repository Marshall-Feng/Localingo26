package com.localingo.controller.phrases

// NewPhrasesPresenter.kt
//
// What this file does: it is the "New phrases" screen of one check-in: the learner approves the phrases one by one.
// The queue is the phrases that wait (NEW) for the check-in when the screen opens. "Add" keeps one (status KEPT, with
// the version the learner chose), "Skip" leaves it out (SKIPPED), "Report" takes it out for good (REPORTED), and "Edit"
// changes its text. Every decision is saved at once. Some rules:
//  - the presenter listens to the store, so a phrase deleted elsewhere leaves the queue;
//  - a visit that ended with phrases still waiting (a list layout adds only the ticked ones) starts again when the
//    learner has left the screen and opens it again; turning the phone does not end it;
//  - a list layout names the phrase it changes (edit(id, text), choose(id, level)); the one-by-one layout acts on the
//    shown phrase;
//  - when a visit ends, its summary is worked out first and then the skipped phrases are deleted, because nothing needs
//    them any more;
//  - a skipped or reported phrase is also taken out of the profile's practicing list (the profile update put it there
//    before the learner had seen it), unless another kept phrase has the same text;
//  - a reported phrase stays, with its reason, so that My data can show it.
//
// How it fits: the app services make one NewPhrasesPresenter for each check-in id (the route "phrases:<id>"); the
// check-in's done page and Today open it. NewPhrasesScreen calls it through NewPhrasesActions. It reads and
// writes the phrases through the store (AppStore) and opens the practice chat through the navigator. Every decision is
// in the store at once; the ticks of a list layout live only in memory and are not kept when the app is closed.

import com.localingo.controller.core.UnsavedProgress
import com.localingo.model.app.highlightsFor
import com.localingo.model.app.Highlights
import com.localingo.ai.framework.Translation
import com.localingo.ai.framework.SavedRun
import com.localingo.ai.framework.normalizeText
import com.localingo.controller.core.AppServices
import com.localingo.controller.core.Presenter
import com.localingo.controller.core.Route
import com.localingo.controller.core.VoiceStatus
import com.localingo.controller.core.voiceTagOf
import com.localingo.model.app.AppStore
import com.localingo.model.app.PhraseItem
import com.localingo.model.app.PhraseStatus
import com.localingo.model.app.PhraseVersion
import com.localingo.model.app.SourceKind
import com.localingo.model.app.withoutPracticingPhrase

// The longest text a learner can give a phrase by editing it (and the longest reason of a report).
private const val MAX_PHRASE_TEXT: Int = 200

// One run of white space (spaces, tabs, line breaks), which a typed text has as one space.
private val WHITE_SPACE: Regex = Regex("\\s+")

// The state before the queue is built.
private fun emptyState(): NewPhrasesState {
    return NewPhrasesState("", emptyList(), 0, null, null, emptySet(), null, false, false)
}

/** The new phrases of the check-in [checkInId], with the app's [services]. Every function runs on the main thread. */
class NewPhrasesPresenter(private val services: AppServices, private val checkInId: String) :
    Presenter<NewPhrasesState>(emptyState()), NewPhrasesActions, UnsavedProgress {

    private val store = services.store

    // The ids of this visit's queue, in order, and the position in it.
    private var queue: List<String> = emptyList()
    private var index: Int = 0

    // The panels: "Why?" is open, the summary of a visit that ended (null while it goes on), the ids ticked in a list.
    private var whyOpen: Boolean = false
    private var summary: Summary? = null
    private var selected: Set<String> = emptySet()

    // True once the learner decided something in this visit: from then on the queue is not rebuilt.
    private var decided: Boolean = false

    // True once the learner left the screen while a summary was shown: the visit is over for good, and the next attach
    // is a new one.
    private var visitOver: Boolean = false

    // How many skipped phrases of this check-in were deleted at the end of a visit, so a later summary still counts
    // them.
    private var skippedGone: Int = 0

    // Called when the store changes; kept so that dispose can take it off again.
    private val storeListener: () -> Unit = { refresh() }

    init {
        store.addListener(storeListener)
        rebuildQueue()
        refresh()
    }

    override fun dispose() {
        store.removeListener(storeListener)
    }

    // A visit that has decided nothing yet starts again from what waits now (a new translation may have replaced the
    // drafts). A visit that ended with a summary while phrases wait (a list layout adds only the ticked ones, or a new
    // translation made more) is over for good once the learner has left the screen (left), so a screen that opens
    // then is a new visit with those phrases. A summary on a screen that is made again by a rotation or by the switch
    // between light and dark mode stays: nothing was left.
    override fun onAttached() {
        if (summary != null && visitOver && anyNewOfCheckIn()) {
            summary = null
            visitOver = false
            decided = false
            whyOpen = false
            selected = emptySet()
            index = 0
            rebuildQueue()
            refresh()
        } else if (!decided && summary == null) {
            rebuildQueue()
            refresh()
        }
    }

    // The learner went to another screen. A summary that is shown ends the visit for good.
    override fun left() {
        if (summary != null) {
            visitOver = true
        }
    }

    // --- The queue ---------------------------------------------------------------------------------------------------

    // The queue is the NEW phrases of this check-in, in the order they were drafted. The position stays inside it.
    private fun rebuildQueue() {
        val ids = ArrayList<String>()
        for (phrase in phrasesOfCheckIn()) {
            if (phrase.status == PhraseStatus.NEW) {
                ids.add(phrase.id)
            }
        }
        queue = ids
        index = keptInside(index, queue.size)
        if (queue.isEmpty()) {
            endVisit()
        }
    }

    // The visit is over. The summary is worked out first (it counts the skipped phrases), and then the skipped phrases
    // are deleted: nothing needs them after this. The count of the deleted ones is kept for a later summary.
    private fun endVisit() {
        summary = summaryNow()
        val removed = store.removePhrases({ phrase ->
            phrase.source.kind == SourceKind.CHECK_IN && phrase.source.id == checkInId &&
                phrase.status == PhraseStatus.SKIPPED
        })
        skippedGone = skippedGone + removed
    }

    // Every phrase this check-in made, in the store's order.
    private fun phrasesOfCheckIn(): List<PhraseItem> {
        val result = ArrayList<PhraseItem>()
        for (phrase in store.phrases) {
            if (phrase.source.kind == SourceKind.CHECK_IN && phrase.source.id == checkInId) {
                result.add(phrase)
            }
        }
        return result
    }

    // True when a phrase of this check-in still waits (NEW).
    private fun anyNewOfCheckIn(): Boolean {
        for (phrase in phrasesOfCheckIn()) {
            if (phrase.status == PhraseStatus.NEW) {
                return true
            }
        }
        return false
    }

    // The phrases of the queue as they are in the store now, in the queue's order. One that is gone (deleted) or
    // reported is not in the queue.
    private fun items(): List<PhraseItem> {
        val byId = HashMap<String, PhraseItem>()
        for (phrase in store.phrases) {
            byId[phrase.id] = phrase
        }
        val result = ArrayList<PhraseItem>()
        for (id in queue) {
            val phrase = byId[id]
            if (phrase != null && phrase.status != PhraseStatus.REPORTED) {
                result.add(phrase)
            }
        }
        return result
    }

    // True when a phrase of the queue still waits (NEW).
    private fun anyNewInQueue(): Boolean {
        for (phrase in items()) {
            if (phrase.status == PhraseStatus.NEW) {
                return true
            }
        }
        return false
    }

    // The phrases of the queue that still wait (NEW), in order.
    private fun waitingItems(): List<PhraseItem> {
        val result = ArrayList<PhraseItem>()
        for (phrase in items()) {
            if (phrase.status == PhraseStatus.NEW) {
                result.add(phrase)
            }
        }
        return result
    }

    // The summary of the visit: the phrases of the queue (or, once the learner decided something, every phrase of the
    // check-in) that were kept and skipped, with the skipped ones already deleted.
    private fun summaryNow(): Summary {
        var added = 0
        var skipped = skippedGone
        for (phrase in phrasesOfCheckIn()) {
            if (!queue.contains(phrase.id) && !decided) {
                continue
            }
            if (phrase.status == PhraseStatus.KEPT) {
                added = added + 1
            } else if (phrase.status == PhraseStatus.SKIPPED) {
                skipped = skipped + 1
            }
        }
        return Summary(added, skipped)
    }

    // The shown phrase, or null when there is none (an empty queue, or the summary).
    private fun shown(): PhraseItem? {
        if (summary != null) {
            return null
        }
        val items = items()
        if (index < 0 || index >= items.size) {
            return null
        }
        return items[index]
    }

    // The phrase of the queue with this [id] (not reported), or null. Nothing is chosen or edited in the summary.
    private fun queued(id: String): PhraseItem? {
        if (summary != null) {
            return null
        }
        for (phrase in items()) {
            if (phrase.id == id) {
                return phrase
            }
        }
        return null
    }

    // --- What the learner does ---------------------------------------------------------------------------------------

    override fun choose(level: String) {
        val item = shown()
        if (item != null) {
            chooseVersion(item, level)
        }
    }

    override fun choose(id: String, level: String) {
        val item = queued(id)
        if (item != null) {
            chooseVersion(item, level)
        }
    }

    // Makes the first version of [item] with the level [level] the chosen one. A level it does not have, or the version
    // already chosen, changes nothing.
    private fun chooseVersion(item: PhraseItem, level: String) {
        var version = -1
        for (position in item.versions.indices) {
            if (item.versions[position].level == level) {
                version = position
                break
            }
        }
        if (version < 0 || version == item.chosen) {
            return
        }
        store.putPhrases(listOf(item.copy(chosen = version)))
    }

    override fun add() {
        decide(PhraseStatus.KEPT)
    }

    override fun skip() {
        decide(PhraseStatus.SKIPPED)
    }

    override fun skip(id: String) {
        val item = queued(id)
        if (item == null) {
            return
        }
        decided = true
        whyOpen = false
        store.putPhrases(listOf(item.withStatus(PhraseStatus.SKIPPED, services.now())))
        forgetPracticing(store, listOf(item))
        // A list has no position to move on from: the visit ends when no phrase is left waiting.
        if (!anyNewInQueue()) {
            endVisit()
        }
        refresh()
    }

    // Saves the decision [status] for the shown phrase and moves on; after the last one the visit ends with its
    // summary.
    private fun decide(status: PhraseStatus) {
        val item = shown()
        if (item == null) {
            return
        }
        decided = true
        whyOpen = false
        store.putPhrases(listOf(item.withStatus(status, services.now())))
        if (status == PhraseStatus.SKIPPED) {
            forgetPracticing(store, listOf(item))
        }
        moveOn()
    }

    // Shows the next phrase, or ends the visit after the last one.
    private fun moveOn() {
        if (index + 1 < items().size) {
            index = index + 1
        } else {
            endVisit()
        }
        refresh()
    }

    override fun edit(text: String) {
        val item = shown()
        if (item != null) {
            editPhrase(item, text)
        }
    }

    override fun edit(id: String, text: String) {
        val item = queued(id)
        if (item != null) {
            editPhrase(item, text)
        }
    }

    // Saves [item] with the text of its chosen version changed to [text]; a text that is empty after tidying changes
    // nothing.
    private fun editPhrase(item: PhraseItem, text: String) {
        val edited = editedPhrase(item, text)
        if (edited != null) {
            store.putPhrases(listOf(edited))
        }
    }

    override fun report(reason: String?) {
        val item = shown()
        if (item != null) {
            reportPhrase(item, reason, false)
        }
    }

    override fun report(id: String, reason: String?) {
        val item = queued(id)
        if (item != null) {
            reportPhrase(item, reason, true)
        }
    }

    // Reports [item] with [reason] (null: none). For the shown phrase ([fromList] false) the position is kept inside
    // the smaller queue; for a card of a list ([fromList] true) the visit ends when nothing waits.
    private fun reportPhrase(item: PhraseItem, reason: String?, fromList: Boolean) {
        decided = true
        whyOpen = false
        // Read before the write: the store tells the presenter at once, and the position is then kept inside the
        // smaller queue.
        val wasLast = index >= items().size - 1
        // The reason stays on the phone, with the phrase, so My data can show it (tidied and cut like any text the
        // learner types).
        var given = ""
        if (reason != null) {
            given = reason
        }
        val said = tidyPhraseText(given)
        store.putPhrases(listOf(item.copy(status = PhraseStatus.REPORTED, reportReason = said)))
        forgetPracticing(store, listOf(item))
        // The reported phrase left the queue: the same position now holds the next one, or the visit is over.
        val visitEnds: Boolean
        if (fromList) {
            visitEnds = !anyNewInQueue()
        } else {
            visitEnds = wasLast
        }
        if (visitEnds) {
            endVisit()
        }
        refresh()
    }

    override fun why() {
        if (shown() == null) {
            return
        }
        whyOpen = !whyOpen
        refresh()
    }

    override fun hear() {
        val item = shown()
        if (item != null) {
            hearPhrase(item)
        }
    }

    override fun hear(id: String) {
        val item = queued(id)
        if (item != null) {
            hearPhrase(item)
        }
    }

    // Reads the chosen version of [item] aloud, in the language of the check-in, when the phone has a voice
    // for it.
    private fun hearPhrase(item: PhraseItem) {
        val tag = voiceTagOfCheckIn(store, checkInId)
        if (tag == null) {
            return
        }
        if (services.speaker.available(tag)) {
            services.speaker.speak(item.text, tag)
        }
    }

    override fun next() {
        if (summary != null || items().isEmpty()) {
            return
        }
        whyOpen = false
        moveOn()
    }

    override fun previous() {
        whyOpen = false
        val items = items()
        if (summary != null && items.isNotEmpty()) {
            summary = null
            index = items.size - 1
        } else if (index > 0) {
            index = index - 1
        }
        refresh()
    }

    override fun toggleSelected(id: String) {
        if (summary != null || queued(id) == null) {
            return
        }
        // A new set, in the order the ids were ticked: the old one is never changed in place.
        val next = LinkedHashSet(selected)
        if (next.contains(id)) {
            next.remove(id)
        } else {
            next.add(id)
        }
        selected = next
        refresh()
    }

    override fun addSelected() {
        if (summary != null) {
            return
        }
        val chosen = ArrayList<PhraseItem>()
        for (phrase in items()) {
            if (selected.contains(phrase.id) && phrase.status == PhraseStatus.NEW) {
                chosen.add(phrase)
            }
        }
        decided = true
        if (chosen.isNotEmpty()) {
            val kept = ArrayList<PhraseItem>()
            for (phrase in chosen) {
                kept.add(phrase.withStatus(PhraseStatus.KEPT, services.now()))
            }
            store.putPhrases(kept)
        }
        selected = emptySet()
        endVisit()
        refresh()
    }

    override fun skipRest() {
        if (summary != null) {
            return
        }
        val rest = waitingItems()
        decided = true
        if (rest.isNotEmpty()) {
            val skipped = ArrayList<PhraseItem>()
            for (phrase in rest) {
                skipped.add(phrase.copy(status = PhraseStatus.SKIPPED))
            }
            store.putPhrases(skipped)
            forgetPracticing(store, rest)
        }
        selected = emptySet()
        endVisit()
        refresh()
    }

    override fun practiceNow() {
        if (summary == null) {
            // A phrase is shown: it is added and the practice opens on top of this screen, which goes on when the
            // learner comes back.
            if (shown() == null) {
                return
            }
            decide(PhraseStatus.KEPT)
            services.navigator.go(Route.Practice(checkInId))
            return
        }
        // After the summary the practice opens over this screen, so the back key returns to the summary.
        services.navigator.go(Route.Practice(checkInId))
    }

    override fun keepAllAndPractice() {
        if (summary == null) {
            val waiting = waitingItems()
            decided = true
            whyOpen = false
            selected = emptySet()
            if (waiting.isNotEmpty()) {
                val kept = ArrayList<PhraseItem>()
                for (phrase in waiting) {
                    kept.add(phrase.withStatus(PhraseStatus.KEPT, services.now()))
                }
                store.putPhrases(kept)
            }
            endVisit()
            refresh()
        }
        // The practice opens over this screen, so the back key returns here.
        services.navigator.go(Route.Practice(checkInId))
    }

    // Each phrase kept or skipped is saved at once; only the ticks of the list, not yet applied, live here.
    override fun hasUnsavedProgress(): Boolean {
        return summary == null && selected.isNotEmpty()
    }

    // "Back to Today" on the summary: the task is over, and its tab is shown (TerminatePresenter.finishTask).
    override fun leave() {
        if (services.navigator.current is Route.NewPhrases) {
            services.terminate.finishTask()
        }
    }

    // --- The state ---------------------------------------------------------------------------------------------------

    // The phone's speech engine became ready: the "Hear it" button says so.
    override fun phoneChanged() {
        refresh()
    }

    // Builds the state again: the phrases of the queue, where the learner is, the open panels and what "Hear it" can do
    // for the check-in's language.
    private fun refresh() {
        val items = items()
        index = keptInside(index, items.size)

        val tag = voiceTagOfCheckIn(store, checkInId)
        // The label of the check-in's phrases (the conversation's title), from the first of them.
        var sourceLabel = ""
        for (phrase in store.phrases) {
            if (phrase.source.kind == SourceKind.CHECK_IN && phrase.source.id == checkInId) {
                sourceLabel = phrase.source.label
                break
            }
        }
        var why: Why? = null
        if (whyOpen) {
            why = whyOf(store, checkInId)
        }
        // Only the ticked ids that are still in the queue, in the order they were ticked.
        val ticked = LinkedHashSet<String>()
        for (id in selected) {
            for (phrase in items) {
                if (phrase.id == id) {
                    ticked.add(id)
                    break
                }
            }
        }
        var voiceAvailable = false
        var voiceStarting = false
        if (tag != null) {
            voiceAvailable = services.speaker.available(tag)
            voiceStarting = services.speaker.status(tag) == VoiceStatus.STARTING
        }
        state = NewPhrasesState(sourceLabel, items, index, why, summary, ticked, tag, voiceAvailable, voiceStarting,
            highlights())
    }

    // The check-in's translation, read once from the saved check-in (null: none, or not read yet).
    private var translation: Translation? = null
    private var translationRead: Boolean = false

    // What the keyword colors are found from: this check-in's phrases and the learner's other kept ones; null when
    // "Highlight key words" is off.
    private fun highlights(): Highlights? {
        val record = store.checkIn(checkInId)
        if (record == null) {
            return null
        }
        if (!translationRead) {
            translationRead = true
            translation = SavedRun.fromJson(record.checkIn).translation
        }
        return highlightsFor(store, record.language, translation, checkInId)
    }
}

// [position] kept between 0 and the last of [count] places (0 when there are none).
private fun keptInside(position: Int, count: Int): Int {
    var last = count - 1
    if (last < 0) {
        last = 0
    }
    if (position < 0) {
        return 0
    }
    if (position > last) {
        return last
    }
    return position
}

/** A text the learner typed, tidied: spaces trimmed and collapsed, cut to the longest text a phrase may have. */
internal fun tidyPhraseText(text: String): String {
    return text.trim().replace(WHITE_SPACE, " ").take(MAX_PHRASE_TEXT)
}

/**
 * [item] with the shown way of saying it (the chosen version) changed to [text]; its pronunciation guide is dropped
 * rather than left wrong. Null when the text is empty after tidying.
 */
internal fun editedPhrase(item: PhraseItem, text: String): PhraseItem? {
    val edited = tidyPhraseText(text)
    if (edited.isEmpty()) {
        return null
    }
    val versions = ArrayList<PhraseVersion>()
    for (position in item.versions.indices) {
        val version = item.versions[position]
        if (position == item.chosen) {
            versions.add(version.copy(text = edited, pronunciation = ""))
        } else {
            versions.add(version)
        }
    }
    return item.copy(versions = versions, edited = true)
}

// The learner skipped or reported [phrases], so they no longer practice them: the profile update of the check-in put
// their texts in the profile's practicing list before the learner saw them. A text that another kept phrase has stays
// (compared with normalizeText, as the tips are: case and punctuation do not matter). Needs a profile; does nothing
// without one.
internal fun forgetPracticing(store: AppStore, phrases: List<PhraseItem>) {
    if (phrases.isEmpty()) {
        return
    }
    // The texts are in the profile of the language the phrases were made in, which may not be the active one. A phrase
    // with no language (an older one) belongs to the active language.
    var language = phrases[0].language
    if (language.isEmpty()) {
        val active = store.activeLanguage
        if (active == null) {
            return
        }
        language = active
    }
    if (store.profileFor(language) == null) {
        return
    }
    // The texts of the kept phrases of that language, compared in their normal form.
    val kept = HashSet<String>()
    for (phrase in store.phrases) {
        if (phrase.status == PhraseStatus.KEPT && phrase.language == language) {
            for (version in phrase.versions) {
                kept.add(normalizeText(version.text))
            }
        }
    }
    // Every version's text of the phrases, except the ones a kept phrase has too.
    val texts = ArrayList<String>()
    for (phrase in phrases) {
        for (version in phrase.versions) {
            if (!kept.contains(normalizeText(version.text))) {
                texts.add(version.text)
            }
        }
    }
    if (texts.isNotEmpty()) {
        store.edit(language, withoutPracticingPhrase(texts))
    }
}

// The language tag of the check-in [checkInId]'s phrases: its language (null: no such check-in, or the
// phone does not know the language).
private fun voiceTagOfCheckIn(store: AppStore, checkInId: String): String? {
    val record = store.checkIn(checkInId)
    if (record == null) {
        return null
    }
    return voiceTagOf(store, record.language)
}

// What the learner wrote and what they wanted to say, from the saved check-in [checkInId]; null when it is gone.
private fun whyOf(store: AppStore, checkInId: String): Why? {
    val record = store.checkIn(checkInId)
    if (record == null) {
        return null
    }
    val checkIn = SavedRun.fromJson(record.checkIn)
    var intended = ""
    val situation = checkIn.situation
    if (situation != null) {
        intended = situation.intendedMessage
    }
    return Why(checkIn.words, intended)
}

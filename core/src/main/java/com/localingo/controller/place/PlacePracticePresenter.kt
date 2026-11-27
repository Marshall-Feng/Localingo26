package com.localingo.controller.place

// PlacePracticePresenter.kt
//
// What this file does: it decides what a tap does in the phrases for a place. The learner says what fits today
// ("checking in at the front desk"), and one run of the AI module's PHRASE_SET workflow writes three phrases for it.
// The new set waits on an overview for the learner's yes ("Practice these" or "Different ones"); then each phrase is
// kept or skipped, and kept phrases are saved with the place as their source and show up in Review. The model is asked
// only after the learner chose, and only the chosen thing is sent as what they do there. "New set" and "Different
// ones" reject the set, so the run writes another one that differs from it. The step runs like the check-in's: a busy
// line, Stop, and the problems in plain words.
//
// How it fits: the app services (AppServices) make one PlacePracticePresenter for each kind of place
// (Route.PlacePractice); the screen (view/place/PlacePracticeScreen.kt) draws its PlacePracticeState and calls its
// PlacePracticeActions. The run lives in PlacePracticeRun; the state is built in PlacePracticeStateBuilder.kt; the
// drafts are made by draftsFromSet (model/app/Drafts.kt); the optional rating goes through Ratings.kt.

import com.localingo.controller.core.UnsavedProgress
import com.localingo.ai.framework.Focus
import com.localingo.ai.framework.PhraseSet
import com.localingo.ai.framework.deepCopyObject
import com.localingo.controller.core.AppServices
import com.localingo.controller.core.Presenter
import com.localingo.controller.core.RatingPrompt
import com.localingo.controller.core.Route
import com.localingo.controller.core.ScreenProblemKind
import com.localingo.controller.core.ratingPromptFor
import com.localingo.controller.core.saveRating
import com.localingo.controller.core.takeBackRating
import com.localingo.controller.core.targetLanguageTag
import com.localingo.controller.core.voiceTagOf
import com.localingo.model.app.PhraseItem
import com.localingo.model.app.PhraseStatus
import com.localingo.model.app.RatingKind
import com.localingo.model.app.SourceKind
import com.localingo.model.app.draftsFromSet
import com.localingo.model.app.phraseSetIdOf
import com.localingo.model.app.tipFor

/** The presenter of the phrases for the kind of place [type] ("gym"), with the app's [services]. */
class PlacePracticePresenter(private val services: AppServices, private val type: String) :
    Presenter<PlacePracticeState>(emptyPlacePracticeState(type)),
    PlacePracticeActions, UnsavedProgress {

    private val store = services.store

    // Where the visit is: the page, the position of the shown phrase, whether its pronunciation and meaning are open,
    // the last quiet rehearsal and, on the last page, what was kept.
    private var page: PlacePage = PlacePage.CHOOSE
    private var index: Int = 0
    private var open: Boolean = false
    private var rehearsal: Rehearsal? = null
    private var summary: PlaceSummary? = null

    // The set that is shown (for its safety note) and the choice it was asked for (for "New set" and "Try again").
    private var shownSet: PhraseSet? = null
    private var lastChoice: PlaceChoice? = null

    // The ids of the phrases of this visit's set, in order.
    private var queue: List<String> = emptyList()

    // The set that ended this visit, for the optional rating: its id and its language, and whether the question was
    // skipped (an answer keeps it shown, with the answer chosen).
    private var ratedSetId: String? = null
    private var ratedSetLanguage: String = ""
    private var ratingClosed: Boolean = false

    // The language the set that is being asked for is made in: that of the profile the model reads, whatever language
    // is active when the answer comes.
    private var askedLanguage: String = ""

    // The run that writes the sets of this visit (a "New set" is a rejection of the run). It tells this presenter of
    // each new state (draw again) and of each set that waits for the learner (save it and show it).
    private val setRun: PlacePracticeRun =
        PlacePracticeRun(services, "place:" + type, { refresh() }, { set -> show(set) })

    // The function given to the store, kept so that dispose can take the same one off again.
    private val refresher: () -> Unit = { refresh() }

    init {
        store.addListener(refresher)
        resume()
        refresh()
    }

    /** The app dropped this presenter: it stops listening to the store, and a step that runs is stopped. */
    override fun dispose() {
        store.removeListener(refresher)
        setRun.drop()
    }

    // A visit that ended starts again from the question; one left in the middle of the phrases goes on from them.
    override fun onAttached() {
        if (!setRun.running() && page == PlacePage.END) {
            reset()
            resume()
            refresh()
        }
    }

    // The phone's speech engine became ready: the "Hear it" button says so.
    override fun phoneChanged() {
        refresh()
    }

    // ----- Starting and ending a visit -----

    // The phrases of this place in the active language (a place is shared by every language, its phrases are not).
    private fun placeItems(): List<PhraseItem> {
        val items = ArrayList<PhraseItem>()
        for (phrase in store.activePhrases) {
            if (phrase.source.kind == SourceKind.PLACE && phrase.source.id == type) {
                items.add(phrase)
            }
        }
        return items
    }

    // Phrases of this place that wait from an earlier visit are shown first (the set was made, the learner left).
    private fun resume() {
        val waiting = ArrayList<String>()
        for (phrase in placeItems()) {
            if (phrase.status == PhraseStatus.NEW) {
                waiting.add(phrase.id)
            }
        }
        if (waiting.isNotEmpty()) {
            queue = waiting
            page = PlacePage.PHRASES
            index = 0
        }
    }

    // Forgets everything about the visit and lets its run go: the next visit starts from the question.
    private fun reset() {
        page = PlacePage.CHOOSE
        index = 0
        open = false
        rehearsal = null
        summary = null
        shownSet = null
        lastChoice = null
        setRun.drop()
        queue = emptyList()
        ratedSetId = null
        ratingClosed = false
    }

    override fun choose(choice: PlaceChoice) {
        if (setRun.running() || page != PlacePage.CHOOSE) {
            return
        }
        lastChoice = choice
        ask(choice)
    }

    override fun notToday() {
        if (setRun.running()) {
            return
        }
        closeScreen()
    }

    override fun done() {
        if (setRun.running()) {
            return
        }
        closeScreen()
    }

    // Goes back from the place practice, when it is the screen on top.
    private fun closeScreen() {
        if (services.navigator.current is Route.PlacePractice) {
            services.navigator.back()
        }
    }

    // Asks the model for a set for the place, with only [choice] as what the learner does there. Nothing happens
    // without a profile or when the place is not in it.
    private fun ask(choice: PlaceChoice) {
        val profile = store.profile
        if (profile == null) {
            return
        }
        val entry = placeEntry(profile, type)
        if (entry == null) {
            return
        }
        askedLanguage = activeLanguageKey()
        // A copy of the place entry, so the profile itself is not changed. For a chosen interaction, the copy lists
        // only that one as what the learner does there.
        val shown = deepCopyObject(entry)
        if (choice is PlaceChoice.Interaction) {
            val chosen = ArrayList<Any?>()
            chosen.add(choice.text)
            shown["typical_interactions"] = chosen
        }
        setRun.start(Focus("place", shown), profile)
        refresh()
    }

    // A new set came: it is saved as new phrases of the place, and waits on the overview for the learner's yes.
    private fun show(set: PhraseSet) {
        // The phrases carry no variety: this version has no dialects.
        val drafts = draftsFromSet(type, set, services.now(), store.phrases, askedLanguage, "")
        if (drafts.isNotEmpty()) {
            store.putPhrases(drafts)
        }
        shownSet = set
        val ids = ArrayList<String>()
        for (draft in drafts) {
            ids.add(draft.id)
        }
        queue = ids
        index = 0
        open = false
        rehearsal = null
        // A set with no phrase that could be used ends the visit at once.
        if (queue.isEmpty()) {
            endVisit()
        } else {
            page = PlacePage.OVERVIEW
        }
    }

    override fun practiceThese() {
        if (page != PlacePage.OVERVIEW) {
            return
        }
        page = PlacePage.PHRASES
        index = 0
        refresh()
    }

    override fun differentOnes(reason: String?) {
        if (page != PlacePage.OVERVIEW || setRun.running()) {
            return
        }
        val choice = lastChoice
        if (choice == null) {
            return
        }
        // The drafts nobody kept are deleted, and another set is asked for.
        val shownIds = queue
        store.removePhrases({ phrase -> phrase.id in shownIds && phrase.status == PhraseStatus.NEW })
        queue = emptyList()
        shownSet = null
        // A reason with only spaces counts as none.
        var givenReason: String? = null
        if (reason != null && reason.trim().isNotEmpty()) {
            givenReason = reason.trim()
        }
        askAnother(choice, givenReason)
    }

    override fun newSet() {
        if (setRun.running() || page != PlacePage.END) {
            return
        }
        val choice = lastChoice
        if (choice == null) {
            return
        }
        askAnother(choice, null)
    }

    // Another set for [choice] after the shown one was turned down (with [reason], or null for none). When the
    // language changed meanwhile, a new run starts (a run keeps the profile it started with); otherwise the run
    // rejects the shown set, so the next one differs from it.
    private fun askAnother(choice: PlaceChoice, reason: String?) {
        page = PlacePage.CHOOSE
        summary = null
        ratedSetId = null
        if (setRun.hasRun() && activeLanguageKey() == askedLanguage) {
            setRun.reject(reason)
            refresh()
        } else {
            ask(choice)
        }
    }

    // The visit is over. The summary is worked out first (it counts the skipped phrases), and then the skipped phrases
    // are deleted: nothing needs them after this, and My data would not list them.
    private fun endVisit() {
        val all = items()
        // The set to rate: its id is the phrases' ids without their number. A visit with no phrase has no set.
        ratedSetId = null
        if (queue.isNotEmpty()) {
            ratedSetId = phraseSetIdOf(queue[0])
        }
        ratedSetLanguage = ""
        if (all.isNotEmpty()) {
            ratedSetLanguage = all[0].language
        }
        ratingClosed = false
        var kept = 0
        var skipped = 0
        for (phrase in all) {
            if (phrase.status == PhraseStatus.KEPT) {
                kept = kept + 1
            }
            if (phrase.status == PhraseStatus.SKIPPED) {
                skipped = skipped + 1
            }
        }
        summary = PlaceSummary(kept, skipped)
        page = PlacePage.END
        val visitIds = queue
        store.removePhrases({ phrase -> phrase.id in visitIds && phrase.status == PhraseStatus.SKIPPED })
    }

    // ----- The step and its problems -----

    // A visit that is on its overview or its phrases lives only here (the choice of what fits today is not).
    override fun hasUnsavedProgress(): Boolean {
        return page == PlacePage.OVERVIEW || page == PlacePage.PHRASES
    }

    override fun openSetup() {
        // A refused key opens the setup on its key page.
        val problem = setRun.problem
        var keyPage = false
        if (problem != null && problem.kind == ScreenProblemKind.KEY_REJECTED) {
            keyPage = true
        }
        services.openSetup(keyPage)
    }

    override fun openSettings() {
        services.navigator.go(Route.Settings)
    }

    override fun openPlaceProfile() {
        services.navigator.go(Route.PlaceProfile)
    }

    override fun stop() {
        setRun.stop()
        refresh()
    }

    override fun tryAgain() {
        if (setRun.running() || setRun.problem == null) {
            return
        }
        if (setRun.hasRun()) {
            setRun.again()
            refresh()
            return
        }
        // No run to ask again (it was let go): the same choice is asked anew.
        val choice = lastChoice
        if (choice == null) {
            return
        }
        ask(choice)
    }

    // ----- The phrases, one at a time -----

    // The phrases of this visit's set, in order, as the store has them now (a phrase deleted meanwhile is left out).
    private fun items(): List<PhraseItem> {
        val byId = HashMap<String, PhraseItem>()
        for (phrase in store.phrases) {
            byId[phrase.id] = phrase
        }
        val items = ArrayList<PhraseItem>()
        for (id in queue) {
            val phrase = byId[id]
            if (phrase != null) {
                items.add(phrase)
            }
        }
        return items
    }

    // The phrase shown on the PHRASES page, or null on any other page (or when the position is past the end).
    private fun shown(): PhraseItem? {
        if (page != PlacePage.PHRASES) {
            return null
        }
        val items = items()
        if (index < 0 || index >= items.size) {
            return null
        }
        return items[index]
    }

    override fun toggleOpen() {
        if (shown() == null) {
            return
        }
        open = !open
        refresh()
    }

    override fun hear() {
        val phrase = shown()
        if (phrase == null) {
            return
        }
        val tag = voiceTag()
        if (tag == null) {
            return
        }
        if (services.speaker.available(tag)) {
            services.speaker.speak(phrase.text, tag)
        }
    }

    override fun rehearse(text: String) {
        val phrase = shown()
        if (phrase == null) {
            return
        }
        if (text.isBlank()) {
            return
        }
        rehearsal = Rehearsal(text.trim(), tipFor(text, phrase.text), phrase.text)
        refresh()
    }

    override fun keep() {
        decide(PhraseStatus.KEPT)
    }

    override fun skip() {
        decide(PhraseStatus.SKIPPED)
    }

    // Saves the shown phrase with [status] and shows the next one; after the last one the visit ends.
    private fun decide(status: PhraseStatus) {
        val phrase = shown()
        if (phrase == null) {
            return
        }
        store.putPhrases(listOf(phrase.withStatus(status, services.now())))
        open = false
        rehearsal = null
        if (index + 1 < items().size) {
            index = index + 1
        } else {
            endVisit()
        }
        refresh()
    }

    // The language tag "Hear it" reads in: the shown phrase's language (the one it was made in), else the
    // active language's target language. Null when neither is known to the phone.
    private fun voiceTag(): String? {
        val phrase = shown()
        if (phrase != null) {
            val tag = voiceTagOf(store, phrase.language)
            if (tag != null) {
                return tag
            }
        }
        val profile = store.profile
        if (profile == null) {
            return null
        }
        return targetLanguageTag(profile)
    }

    // ----- The optional rating of the set -----

    // The question "How well does this fit your life?" about the set: once, on the last page, and none for a visit
    // without a phrase.
    private fun ratingPrompt(): RatingPrompt? {
        val id = ratedSetId
        if (id == null || page != PlacePage.END || ratingClosed) {
            return null
        }
        return ratingPromptFor(store, RatingKind.PHRASE_SET, id, type)
    }

    override fun rate(rating: Int) {
        val prompt = ratingPrompt()
        if (prompt == null) {
            return
        }
        // A second tap on the answer already chosen takes the rating back; the question stays.
        if (takeBackRating(services, prompt, rating)) {
            refresh()
            return
        }
        // The rating is saved in the set's own language (the active one when the set had none).
        var language = ratedSetLanguage
        if (language.isEmpty()) {
            language = activeLanguageKey()
        }
        // A number outside 1 to 4 is refused, and the question stays.
        if (!saveRating(services, prompt, language, rating)) {
            return
        }
        // The question stays, with this answer chosen, until the learner leaves the page: another answer changes the
        // rating and a second tap on this one takes it back (review).
        refresh()
    }

    override fun skipRating() {
        if (ratingPrompt() == null) {
            return
        }
        ratingClosed = true
        refresh()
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

    // Builds the state again from the store, the run and what this presenter keeps.
    private fun refresh() {
        val items = items()
        // The position is kept inside the set (0 for an empty set).
        var shownIndex = index
        if (shownIndex > items.size - 1) {
            shownIndex = items.size - 1
        }
        if (shownIndex < 0) {
            shownIndex = 0
        }
        var note = ""
        val set = shownSet
        if (set != null) {
            note = set.safetyNote
        }
        val facts = VisitFacts(
            type = type,
            page = page,
            busy = setRun.busy,
            problem = setRun.problem,
            phrases = items,
            index = shownIndex,
            open = open,
            note = note,
            rehearsal = rehearsal,
            summary = summary,
            voiceTag = voiceTag(),
            rating = ratingPrompt(),
        )
        state = placePracticeStateOf(services, facts)
    }
}

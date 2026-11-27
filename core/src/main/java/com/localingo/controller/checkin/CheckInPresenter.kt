package com.localingo.controller.checkin

// CheckInPresenter.kt
//
// What this file does: it is the check-in. It drives one run of the AI module (the CHECK_IN workflow): it starts the
// run, passes the learner's decisions to it as events (confirm, reject, again, back, stop, answer, skip), and builds
// the state the screen draws. After every state of the run it saves the record (the run as JSON), makes the phrases
// when a translation arrives, and saves the profile when the run is done (the learner's first check-in, or a week of
// check-ins kept, is then a big moment Gallito celebrates, BigMoments.kt). The learner always confirms the situation
// and the conversation (the workflow guarantees it); the translation and the profile update go on by themselves unless
// there is a safety note or the learner stepped in. Before a run exists, it also handles "Nothing today" and
// "Something that worked". There is no question about a dialect: this version has none.
//
// How it fits: the app services make one CheckInPresenter, shared by the three ways into the check-in (typing,
// speaking, suggestions). CheckInScreen calls it through CheckInActions; My data calls forget after it deleted a
// check-in. A check-in that is open is resumed when
// the presenter is made again in the same run of the app (after the terminate key), and its step runs again; one that
// was not finished when the app ended is deleted at the next start (UnfinishedCheckIns.kt), so it never comes back.
// The words typed in the box and in a "Not quite" sheet live only in memory: they come back when the screen is shown
// again in the same run of the app (after Settings), and nothing of them is kept when the app is closed. The file is in four parts: starting, the learner decides, running a step, and the state.

import com.localingo.controller.core.UnsavedProgress
import com.localingo.ai.framework.CHECK_IN
import com.localingo.ai.framework.Json
import com.localingo.ai.framework.Profile
import com.localingo.ai.framework.Run
import com.localingo.ai.framework.RunOutputs
import com.localingo.ai.framework.RunState
import com.localingo.ai.framework.RunView
import com.localingo.ai.framework.SavedRun
import com.localingo.ai.framework.StepId
import com.localingo.ai.framework.StepResult
import com.localingo.ai.framework.Translation
import com.localingo.ai.framework.UserInput
import com.localingo.ai.framework.asJsonListOrNull
import com.localingo.ai.framework.asJsonObjectOrNull
import com.localingo.ai.framework.valueAtPath
import com.localingo.controller.core.AppServices
import com.localingo.controller.core.BigMoment
import com.localingo.controller.core.DEMO_SAMPLE_INPUT
import com.localingo.controller.core.PackOffer
import com.localingo.controller.core.Presenter
import com.localingo.controller.core.RatingPrompt
import com.localingo.controller.core.Route
import com.localingo.controller.core.ScreenProblem
import com.localingo.controller.core.ScreenProblemKind
import com.localingo.controller.core.Voice
import com.localingo.controller.core.VoiceCapture
import com.localingo.controller.core.celebrate
import com.localingo.controller.core.keptAWeek
import com.localingo.controller.core.getSpeechPack
import com.localingo.controller.core.ownLanguageName
import com.localingo.controller.core.ownLanguageTag
import com.localingo.controller.core.ratingPromptFor
import com.localingo.controller.core.saveRating
import com.localingo.controller.core.takeBackRating
import com.localingo.controller.core.screenProblemOf
import com.localingo.controller.core.voiceOffered
import com.localingo.controller.core.voicePackOffer
import com.localingo.controller.place.placeTypes
import com.localingo.model.app.CheckInRecord
import com.localingo.model.app.Given
import com.localingo.model.app.PhraseItem
import com.localingo.model.app.PhraseStatus
import com.localingo.model.app.RatingKind
import com.localingo.model.app.SourceKind
import com.localingo.model.app.draftsFrom
import com.localingo.model.app.withWin
import java.time.Instant
import kotlin.random.Random
import java.time.LocalDateTime
import com.localingo.model.app.highlightsFor
import com.localingo.model.app.highlightsForActiveLanguage
import com.localingo.model.app.Highlights

// The context that goes into the profile with a win the learner shares in a check-in.
private const val WIN_CONTEXT: String = "shared in a check-in"

// The first state: Gallito's question, nothing to do yet. A check-in that is open is restored right after (see init).
private fun firstState(): CheckInState {
    return CheckInState(
        chat = chatOf(null, emptyList(), null),
        bar = InputBar.None,
        busy = null,
        draft = Draft("", 0),
        voiceOffered = false,
        canStartOver = false,
        startOverAsked = false,
        voice = Voice.Idle,
        pack = PackOffer.NONE,
        packLanguage = "",
        rating = null,
        needsSetup = false,
    )
}

/** The check-in, with the app's [services]. Every function runs on the main thread. */
class CheckInPresenter(private val services: AppServices) :
    Presenter<CheckInState>(firstState()),
    CheckInActions,
    UnsavedProgress {

    private val store = services.store

    // Which example the question shows while this check-in is open: the missed moment's (true) or the coming talk's,
    // chosen at random each time the check-in opens.
    private val missedExample: Boolean = Random.nextBoolean()

    // --- What the presenter remembers --------------------------------------------------------------------------------

    // The run of the check-in that is open (or just finished), or null.
    private var run: Run? = null

    // The facts of the run's record that the run itself does not hold. [language] is the key of the language it is
    // made in: the active one when it starts, and it stays that language after a switch (its steps read that
    // language's profile and its profile update goes to that language's file).
    private var language: String = ""
    private var createdAt: LocalDateTime = services.now()
    private var given: Given = Given.TYPED
    private var phrasesMade: Boolean = false

    // Which run the module's states belong to. Every run the presenter starts or resumes gets the next number
    // ([startedRuns] counts them); [currentRun] is the number of the run it holds, 0 while it holds none. A state that
    // arrives for an older run (start over, change what I said) carries another number and is dropped.
    private var startedRuns: Int = 0
    private var currentRun: Int = 0

    // The number AppStore.beginMerge gave when the run began: the profile update is saved on top of what the learner
    // changed since (a win tapped meanwhile is kept). [profileSaved] is true once the run's profile was saved.
    private var mergeBase: Int = 0
    private var profileSaved: Boolean = false

    // The big moment Gallito celebrates on this check-in's done page (the first check-in, a week kept), or null.
    private var bigMoment: BigMoment? = null

    // The translation the phrases were made from (a new translation makes them again).
    private var phrasesMadeFrom: Translation? = null

    // The step the learner answered "Not quite" for, while they are asked what is different; else null.
    private var reasonAskedFor: StepId? = null

    // The words in the "Not quite" sheet's box, as the screen last said (keepReasonTyped), and the draft that puts them
    // back in the box when the screen is shown again (a new serial each time).
    private var reasonTyped: String = ""
    private var reasonDraft: Draft = Draft("", 0)

    // The moment the step that works now was first seen working (by the app's clock), and the Working state it was
    // seen for.
    private var busySince: Instant = services.clock.instant()
    private var busySeenFor: RunState.Working? = null

    // The moment this presenter first saw the failed step that asks for a pause (a busy free model), and the Failed
    // state it was seen for; null while none is. The presenter outlives its page, so the countdown goes on from that
    // moment when the page is opened again, instead of starting over.
    private var pauseSince: Instant = services.clock.instant()
    private var pauseSeenFor: RunState.Failed? = null

    // True from the learner's "Try again" until a step succeeds: a problem that comes now is a second failure (the bar
    // says so, and Gallito cries).
    private var afterTryAgain: Boolean = false

    // Before a check-in exists: the chat items after Gallito's question (what the learner chose instead of typing),
    // whether the box asks what worked, and whether "Nothing today" or a win was saved.
    private var itemsBeforeRun: List<ChatItem> = emptyList()
    private var winMode: Boolean = false
    private var finishedWithoutRun: Boolean = false
    private var startOverAsked: Boolean = false

    // True once the learner skipped the optional rating question in this visit: it is not asked again. An answer
    // keeps the question shown, with the answer chosen.
    private var ratingClosed: Boolean = false

    // The text put in the box, and the suggestion it came from (so that sending it records "suggestion").
    private var draft: Draft = Draft("", 0)
    private var suggestionInBox: String? = null

    // The words in the box now, as the screen last said (keepTyped). Kept for the question asked before the task is
    // ended (hasUnsavedProgress), and to put the words back in the box of a new screen (onAttached).
    private var typed: String = ""

    // The mic: the text it hears goes into the box and, if sent, the check-in is recorded as given by voice.
    private val voiceCapture: VoiceCapture = VoiceCapture(services, { refresh() })
    private var fromVoice: Boolean = false

    // The state also follows the store (a data source the learner switched, a profile that changed), so the mic and
    // the suggestions are right without waiting for the next action. Kept so that dispose can take it off again.
    private val storeListener: () -> Unit = { refresh() }

    init {
        store.addListener(storeListener)
        restore()
    }

    // The open check-in, if any, becomes this one: its run is resumed (a step that was working runs again). Only a
    // check-in of this run of the app can be open: the unfinished ones of an earlier run were deleted at the start
    // (UnfinishedCheckIns.kt). A check-in saved by the first version of the app is never open (it is shown as
    // finished). Nothing is open: the state is Gallito's question.
    private fun restore() {
        // The newest saved check-in that can be resumed: the records are oldest first, so the search goes from the last
        // one back and stops at the first that can be resumed (older records are not read).
        val records = store.checkIns
        var open: CheckInRecord? = null
        for (index in records.size - 1 downTo 0) {
            if (SavedRun.fromJson(records[index].checkIn).resumable) {
                open = records[index]
                break
            }
        }
        var profile: Profile? = null
        if (open != null) {
            profile = store.profileFor(open.language)
        }
        if (open != null && profile != null) {
            language = open.language
            createdAt = open.createdAt
            given = open.given
            phrasesMade = open.phrasesMade
            profileSaved = false
            bigMoment = null
            mergeBase = store.beginMerge(language)
            startedRuns = startedRuns + 1
            val number = startedRuns
            currentRun = number
            // The module calls the listener with each new state; the presenter reads the state from the run itself.
            val resumed = services.ai.resume(Json.stringify(open.checkIn), profile, { onRunState(number) })
            run = resumed
            // The phrases of a translation that is already there were made before the app closed.
            if (open.phrasesMade) {
                phrasesMadeFrom = resumed.translation
            } else {
                phrasesMadeFrom = null
            }
            services.track(resumed)
            sync()
        }
        refresh()
    }

    // The app dropped this presenter (everything the learner saved was deleted or replaced): the step that runs is
    // stopped and let go, so its answer, when it arrives, is written nowhere.
    override fun dispose() {
        store.removeListener(storeListener)
        voiceCapture.cancel()
        currentRun = 0
        val current = run
        if (current != null) {
            current.stop()
            services.running.finish(current.id)
        }
        run = null
    }

    override fun keepTyped(text: String) {
        typed = text
    }

    // A new visit of the check-in screen starts again with the question, or picks up a check-in that is open. The
    // screen is new (after Settings or a new window), so the words the learner typed go back into its boxes: the
    // question's box before the first send, and a "Not quite" sheet that is still open.
    override fun onAttached() {
        letFinishedGo()
        var changed = false
        // The question's box: its words come back as a new draft, and a draft with words opens the box (AskPage). A
        // visit that ended (letFinishedGo) left no words, so its box is empty.
        if (run == null && draft.text != typed) {
            draft = Draft(typed, draft.serial + 1)
            changed = true
        }
        if (reasonAskedFor != null && reasonTyped.isNotBlank()) {
            reasonDraft = Draft(reasonTyped, reasonDraft.serial + 1)
            changed = true
        }
        if (changed) {
            refresh()
        }
    }

    // A check-in that is done, or "Nothing today" or a win that was saved, belongs to the visit that ended: it is let
    // go, and a check-in that is still open in the saved records is picked up in its place (or none, and the question
    // shows). Called when the screen is shown again.
    private fun letFinishedGo() {
        val current = run
        if (finishedWithoutRun || (current != null && current.state is RunState.Done)) {
            resetFresh()
            restore()
        }
    }

    /**
     * The check-in [id] was deleted somewhere else (My data): if this screen holds it, it lets it go without deleting
     * anything again (the step that runs is stopped and its answer is dropped) and shows the question.
     */
    fun forget(id: String) {
        val current = run
        if (current == null || current.id != id) {
            return
        }
        resetFresh()
        refresh()
    }

    // --- Starting ----------------------------------------------------------------------------------------------------

    override fun send(text: String) {
        if (run != null || text.isBlank()) {
            return
        }
        // A check-in is made in the language the screens show; without a profile there is none.
        val active = store.activeLanguage
        if (active == null) {
            return
        }
        language = active
        // How the words came: said into the mic, the suggestion that was put in the box, or typed.
        val how: Given
        val suggestion = suggestionInBox
        if (fromVoice) {
            how = Given.VOICE
        } else if (suggestion != null && suggestion.trim() == text.trim()) {
            how = Given.SUGGESTION
        } else {
            how = Given.TYPED
        }
        suggestionInBox = null
        fromVoice = false
        // The words are sent: the box is emptied.
        draft = Draft("", draft.serial + 1)
        typed = ""
        begin(text.trim(), how)
    }

    override fun holdStart() {
        val profile = store.profile
        if (profile == null) {
            return
        }
        val tag = ownLanguageTag(profile)
        if (tag == null) {
            return
        }
        if (run != null || !voiceOffered(services, profile)) {
            return
        }
        voiceCapture.hold(tag, { text ->
            // The heard text goes into the box for the learner to read and send; it is never sent by itself.
            fromVoice = true
            suggestionInBox = null
            draft = Draft(text, draft.serial + 1)
        })
    }

    override fun holdEnd() {
        voiceCapture.release()
    }

    override fun getSpeechPack() {
        var tag: String? = null
        val profile = store.profile
        if (profile != null) {
            tag = ownLanguageTag(profile)
        }
        getSpeechPack(services, tag)
        refresh()
    }

    override fun useSuggestion(text: String) {
        if (run != null) {
            return
        }
        suggestionInBox = text
        fromVoice = false
        draft = Draft(text, draft.serial + 1)
        refresh()
    }

    override fun nothingToday() {
        if (run != null || finishedWithoutRun) {
            return
        }
        store.markNothingDay(services.today())
        itemsBeforeRun = listOf(
            ChatItem.Chose(LearnerChoice.NOTHING_TODAY),
            ChatItem.Gallito(GallitoLine.NOTHING_TODAY_OK),
        )
        finishedWithoutRun = true
        refresh()
    }

    override fun somethingWorked() {
        if (run != null || finishedWithoutRun) {
            return
        }
        winMode = true
        itemsBeforeRun = listOf(ChatItem.Chose(LearnerChoice.SOMETHING_WORKED), ChatItem.Gallito(GallitoLine.WIN_ASK))
        refresh()
    }

    override fun sendWin(text: String) {
        if (!winMode || text.isBlank()) {
            return
        }
        store.edit(withWin(services.today(), text, WIN_CONTEXT))
        val items = ArrayList(itemsBeforeRun)
        items.add(ChatItem.Learner(text.trim()))
        items.add(ChatItem.Gallito(GallitoLine.WIN_THANKS))
        itemsBeforeRun = items
        winMode = false
        finishedWithoutRun = true
        refresh()
    }

    // Makes the check-in of [text] (given as [how]) in the language [language]: saves it and starts its run.
    private fun begin(text: String, how: Given) {
        val id = store.newCheckInId(services.now())
        startRun(id, text, how)
        refresh()
    }

    // --- The learner decides -----------------------------------------------------------------------------------------

    override fun approve() {
        val current = run
        val waiting = waitingState()
        if (current == null || waiting == null) {
            return
        }
        // The profile update is confirmed by the presenter, and a follow-up question is answered or skipped, never
        // approved.
        if (waiting.step == StepId.PROFILE_UPDATE || waiting.result is StepResult.Question) {
            return
        }
        reasonAskedFor = null
        current.confirm()
        changed()
    }

    // The learner answers the follow-up question that waits (a blank text does nothing): the understanding step runs
    // again with it.
    override fun answerFollowUp(text: String) {
        val current = run
        if (current == null || text.isBlank() || !questionWaits()) {
            return
        }
        current.answer(text)
        changed()
    }

    // The learner skips the follow-up question that waits: its draft is the situation, which waits at once (no model
    // call).
    override fun skipFollowUp() {
        val current = run
        if (current == null || !questionWaits()) {
            return
        }
        current.skip()
        changed()
    }

    override fun notQuite() {
        val waiting = waitingState()
        if (waiting == null || !waiting.canReject) {
            return
        }
        reasonAskedFor = waiting.step
        // A sheet that opens starts with an empty box.
        reasonTyped = ""
        refresh()
    }

    override fun keepReasonTyped(text: String) {
        reasonTyped = text
    }

    override fun sendReason(text: String) {
        reject(text)
    }

    override fun justTryAgain() {
        reject(null)
    }

    override fun cancelReason() {
        reasonAskedFor = null
        refresh()
    }

    // Turns down the result the learner said "Not quite" for, with [reason] (null: none), and asks its step again.
    private fun reject(reason: String?) {
        val current = run
        val step = reasonAskedFor
        if (current == null || step == null) {
            return
        }
        if (waitingStep() != step) {
            return
        }
        reasonAskedFor = null
        afterTryAgain = false
        current.reject(reason)
        changed()
    }

    override fun back() {
        val current = run
        if (current == null) {
            return
        }
        // The run's back() throws when no earlier step has a result. It is allowed while the conversation waits (the
        // situation is the earlier result), and after a problem or a stop at a step that has an earlier result (the
        // problem page offers "Back to your focus" or "Back to your talk").
        val state = current.state
        val failedOrStopped = (state is RunState.Failed || state is RunState.Stopped) &&
            canGoBackFrom(current, stepNow())
        if (waitingStep() != StepId.CONVERSATION && !failedOrStopped) {
            return
        }
        current.back()
        reasonAskedFor = null
        afterTryAgain = false
        changed()
    }

    override fun makeAnotherTranslation() {
        val current = run
        if (current == null || waitingStep() != StepId.TRANSLATE) {
            return
        }
        current.again()
        changed()
    }

    override fun tryAgain() {
        val current = run
        if (current == null) {
            return
        }
        if (current.state !is RunState.Failed && current.state !is RunState.Stopped) {
            return
        }
        afterTryAgain = true
        current.again()
        changed()
    }

    override fun usePhoneModel() {
        val phoneModel = services.models.writerOnPhone()
        if (phoneModel == null) {
            return
        }
        // The model on the phone writes from the next step on (the module reads a step's model when the step starts),
        // so the step that is due runs again with it.
        services.models.setWriter(phoneModel)
        tryAgain()
    }

    override fun changeWhatISaid() {
        val current = run
        if (current == null) {
            return
        }
        if (stepNow() != StepId.UNDERSTAND || current.state is RunState.Working) {
            return
        }
        val text = current.words
        discard()
        draft = Draft(text, draft.serial + 1)
        refresh()
    }

    override fun stop() {
        val current = run
        if (current != null) {
            current.stop()
        }
        changed()
    }

    override fun askStartOver() {
        val current = run
        if (current == null || current.state is RunState.Done) {
            return
        }
        startOverAsked = true
        refresh()
    }

    override fun cancelStartOver() {
        startOverAsked = false
        refresh()
    }

    override fun startOver() {
        val current = run
        if (current == null || current.state is RunState.Done) {
            return
        }
        discard()
        refresh()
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
        // A number outside 1 to 4 is refused and the question stays.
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

    override fun seeNewPhrases() {
        val current = runThatMayLeave()
        if (current != null) {
            leaveTo(Route.NewPhrases(current.id))
        }
    }

    override fun openSetup() {
        // A refused key opens the setup on its key page.
        val problem = problemNow()
        val keyPage = problem != null && problem.kind == ScreenProblemKind.KEY_REJECTED
        services.openSetup(keyPage)
    }

    override fun openSettings() {
        services.navigator.go(Route.Settings)
    }

    // A step that works now would be stopped by ending the task, and words typed before the first send live only here;
    // the rest of a check-in is in its saved run.
    override fun hasUnsavedProgress(): Boolean {
        val current = run
        if (current == null) {
            return typed.isNotBlank()
        }
        // The words in an open "Not quite" sheet live only here.
        if (reasonAskedFor != null && reasonTyped.isNotBlank()) {
            return true
        }
        return current.state is RunState.Working
    }

    // "Back to Today" on the finished page: the check-in is over, and its tab is shown (TerminatePresenter.finishTask).
    override fun leave() {
        if (services.navigator.current is Route.CheckIn) {
            services.terminate.finishTask()
        }
    }

    // Deletes the open check-in with its new phrases (kept ones stay) and starts again with the question. The step
    // that runs is stopped; its result, when it arrives, carries an old number and is dropped.
    private fun discard() {
        val current = run
        if (current == null) {
            return
        }
        store.removePhrases({ phrase -> isNewPhraseOf(phrase, current.id) })
        store.removeCheckIn(current.id)
        resetFresh()
    }

    // Lets the run go (a step that runs is stopped) and goes back to the question.
    private fun resetFresh() {
        currentRun = 0
        val current = run
        if (current != null) {
            current.stop()
            services.running.finish(current.id)
        }
        run = null
        reasonAskedFor = null
        itemsBeforeRun = emptyList()
        winMode = false
        finishedWithoutRun = false
        startOverAsked = false
        ratingClosed = false
        phrasesMade = false
        profileSaved = false
        bigMoment = null
        phrasesMadeFrom = null
        afterTryAgain = false
        suggestionInBox = null
        fromVoice = false
        typed = ""
    }

    // The run, when the learner may leave the check-in for another screen of it; else null. Only a finished check-in
    // leaves this way, or one whose profile update failed or was stopped while its phrases exist (the learner may
    // practice them and try saving again later).
    private fun runThatMayLeave(): Run? {
        val current = run
        if (current == null) {
            return null
        }
        val state = current.state
        val phrasesKept = (state is RunState.Failed || state is RunState.Stopped) &&
            stepNow() == StepId.PROFILE_UPDATE && current.translation != null
        if (state !is RunState.Done && !phrasesKept) {
            return null
        }
        return current
    }

    // Opens [route] for the check-in over this screen, so that the back key leads to this finished page, one stage back
    //; the terminate
    // key ends the whole task.
    private fun leaveTo(route: Route) {
        services.navigator.go(route)
    }

    // True when [phrase] is a NEW phrase (not kept yet) made by the check-in [checkInId].
    private fun isNewPhraseOf(phrase: PhraseItem, checkInId: String): Boolean {
        return phrase.source.kind == SourceKind.CHECK_IN && phrase.source.id == checkInId &&
            phrase.status == PhraseStatus.NEW
    }

    // --- Running a step ----------------------------------------------------------------------------------------------
    //
    // The module runs the steps and tells the app each new state (on the main thread). The presenter reacts in one
    // place, sync, which reads the run's state as it is now, and so does the same whether a state arrives late, twice
    // or at once.

    // Starts the run of [text] (given as [how]) with the id [id], in the language [language], with the profile of that
    // language as it is now. The module may deliver the first state before start returns; the presenter holds the run
    // only after that, so onRunState finds no run then, and sync is called here instead.
    private fun startRun(id: String, text: String, how: Given) {
        val profile = store.profileFor(language)
        if (profile == null) {
            return
        }
        createdAt = services.now()
        given = how
        phrasesMade = false
        profileSaved = false
        bigMoment = null
        phrasesMadeFrom = null
        // The profile update is merged on top of what the learner changes while the check-in runs.
        mergeBase = store.beginMerge(language)
        startedRuns = startedRuns + 1
        val number = startedRuns
        currentRun = number
        // The module calls the listener with each new state; the presenter reads the state from the run itself.
        val started = services.ai.start(CHECK_IN, UserInput.Words(text), profile, id, { onRunState(number) })
        run = started
        services.track(started)
        sync()
    }

    // A new state of the run with the number [number] reached the app (main thread). A state of a run that was let go
    // is dropped.
    private fun onRunState(number: Int) {
        if (number != currentRun) {
            return
        }
        sync()
        refresh()
    }

    // After an event of the learner (the run's new state is already set; its delivery to the app may come later): does
    // what the new state asks for at once, so the record on disk is always the learner's latest decision, and draws it.
    private fun changed() {
        sync()
        refresh()
    }

    // Does what the run's state now asks for, once each. Safe to call again at any time: it works from the state as it
    // is.
    private fun sync() {
        val current = run
        if (current == null) {
            return
        }
        // Developer options redraw the model attempts, and other screens learn whether a step runs.
        services.attemptsChanged()
        val state = current.state
        if (state is RunState.Working) {
            services.running.start(current.id, state.step, state.retryInSeconds)
        } else {
            services.running.finish(current.id)
        }
        // A translation that is new (the first one, or another one the learner asked for) makes the phrases again.
        // "!==" compares objects, not their contents: a new translation is a new object.
        val translation = current.translation
        if (translation != null && translation !== phrasesMadeFrom) {
            phrasesMadeFrom = translation
            makePhrases(current)
        }
        // A profile update that waits (the learner stepped in) has nothing for the learner to decide: it is confirmed
        // here. The run then delivers its next state, and sync runs again.
        if (state is RunState.Waiting && state.step == StepId.PROFILE_UPDATE) {
            afterTryAgain = false
            current.confirm()
            return
        }
        if (state is RunState.Waiting || state is RunState.Done) {
            afterTryAgain = false
        }
        if (state is RunState.Done && !profileSaved) {
            saveProfile(state)
        }
        save()
    }

    // Saves the profile after the session ([done]), on top of what the learner changed meanwhile. A run that has no
    // profile update changes nothing. The profile of a session with a safety note holds only its date and marker (the
    // module does that). A profile that was replaced meanwhile (everything was deleted, the language was removed)
    // drops the result.
    private fun saveProfile(done: RunState.Done) {
        profileSaved = true
        val profile = done.outputs.profile
        if (profile == null) {
            return
        }
        try {
            store.saveMerged(language, mergeBase, profile)
        } catch (gone: IllegalStateException) {
            // The profile is gone: its result is for nothing. The check-in stays as it is.
            return
        }
        // A big moment, unless the check-in had a safety note (then Gallito stays calm): the learner's first check-in,
        // or a week of check-ins kept.
        if (hadSafetyNote(done.outputs)) {
            return
        }
        val sessions = allSessions()
        if (sessions.size == 1) {
            if (celebrate(services, BigMoment.FIRST_CHECK_IN)) {
                bigMoment = BigMoment.FIRST_CHECK_IN
            }
        } else if (keptAWeek(daysOf(sessions), services.today())) {
            if (celebrate(services, BigMoment.WEEK_OF_CHECK_INS)) {
                bigMoment = BigMoment.WEEK_OF_CHECK_INS
            }
        }
    }

    // The sessions the profiles of all the learner's languages hold (a check-in that finished is one).
    private fun allSessions(): List<Any?> {
        val all = ArrayList<Any?>()
        for (learned in store.learnedLanguages) {
            val profile = store.profileFor(learned.key)
            if (profile != null) {
                val sessions = asJsonListOrNull(profile.json.valueAtPath("history.sessions"))
                if (sessions != null) {
                    all.addAll(sessions)
                }
            }
        }
        return all
    }

    // The days of [sessions], as the profile writes them (""); a session without a date is left out.
    private fun daysOf(sessions: List<Any?>): Set<String> {
        val days = HashSet<String>()
        for (session in sessions) {
            val entry = asJsonObjectOrNull(session)
            if (entry != null) {
                val date = entry["date"]
                if (date is String) {
                    days.add(date)
                }
            }
        }
        return days
    }

    // True when a result of the run that made [outputs] had a safety note.
    private fun hadSafetyNote(outputs: RunOutputs): Boolean {
        val situation = outputs.situation
        if (situation != null && situation.safetyNote.isNotBlank()) {
            return true
        }
        val conversation = outputs.conversation
        if (conversation != null && conversation.safetyNote.isNotBlank()) {
            return true
        }
        val translation = outputs.translation
        if (translation != null && translation.safetyNote.isNotBlank()) {
            return true
        }
        return false
    }

    // The drafts of the translation of [current] become NEW phrases; a new translation replaces the NEW drafts of this
    // check-in (kept ones stay).
    private fun makePhrases(current: Run) {
        val situation = current.situation
        val conversation = current.conversation
        val translation = current.translation
        if (situation == null || conversation == null || translation == null) {
            return
        }
        store.removePhrases({ phrase -> isNewPhraseOf(phrase, current.id) })
        // The phrases the learner has now (after the removal), so a phrase already kept is not drafted again. They
        // carry no variety: this version has no dialects.
        val drafts = draftsFrom(current.id, situation, conversation, translation, services.now(), store.phrases,
            language, "", store.settings.phrasesPerCheckIn)
        store.putPhrases(drafts)
        phrasesMade = true
    }

    // Saves the record of the check-in as it is now: the run as JSON.
    private fun save() {
        val current = run
        if (current == null) {
            return
        }
        // The record carries no variety: this version has no dialects.
        val record = CheckInRecord(current.id, createdAt, given, Json.parseObject(current.toJson()), phrasesMade,
            language, "")
        store.putCheckIn(record)
    }

    // --- The state ---------------------------------------------------------------------------------------------------

    // The phone's speech recognizer changed (the engine became ready, a "say this" sentence was set): the mic appears
    // or goes.
    override fun phoneChanged() {
        refresh()
    }

    // Builds the state again from what the presenter holds; the screen draws it.
    private fun refresh() {
        state = stateNow()
    }

    // The result that waits for the learner now, or null (a step runs, failed or was stopped, or the run is done).
    private fun waitingState(): RunState.Waiting? {
        val current = run
        if (current == null) {
            return null
        }
        val state = current.state
        if (state is RunState.Waiting) {
            return state
        }
        return null
    }

    // The step whose result waits for the learner now, or null.
    private fun waitingStep(): StepId? {
        val waiting = waitingState()
        if (waiting == null) {
            return null
        }
        return waiting.step
    }

    // True when what waits for the learner is a follow-up question.
    private fun questionWaits(): Boolean {
        val waiting = waitingState()
        return waiting != null && waiting.result is StepResult.Question
    }

    // The step the run is at now (the one that runs, waits, failed or was stopped), or null when it is done or there is
    // no run.
    private fun stepNow(): StepId? {
        val current = run
        if (current == null) {
            return null
        }
        val state = current.state
        if (state is RunState.Working) {
            return state.step
        }
        if (state is RunState.Waiting) {
            return state.step
        }
        if (state is RunState.Failed) {
            return state.step
        }
        if (state is RunState.Stopped) {
            return state.step
        }
        return null
    }

    // The problem of the step that is due: a step that failed, or one the learner stopped. Null when nothing is wrong.
    private fun problemNow(): ScreenProblem? {
        val current = run
        if (current == null) {
            return null
        }
        val state = current.state
        if (state is RunState.Failed) {
            // The ready phrases and joke the run offers while no model can write go to the screen with the problem.
            val problem = screenProblemOf(state.problem)
            return ScreenProblem(problem.kind, problem.retryAfterSeconds, problem.detail, state.ready)
        }
        if (state is RunState.Stopped) {
            return ScreenProblem(ScreenProblemKind.STOPPED)
        }
        return null
    }

    // The question "How well does this fit your life?" about the conversation, when the check-in is done and its
    // phrases are ready, with the rating given so far chosen: it stays after an answer, so the learner can change it
    // or take it back (review). Nothing to ask for a check-in with no conversation ("Nothing
    // today", a win), or after a skip in this visit. The label My data shows is the conversation's title, or what the
    // learner wanted to say when the title is blank.
    private fun ratingPrompt(): RatingPrompt? {
        val current = run
        if (current == null || current.state !is RunState.Done || ratingClosed) {
            return null
        }
        val conversation = current.conversation
        if (conversation == null) {
            return null
        }
        var label = conversation.title
        if (label.isBlank()) {
            label = ""
            val situation = current.situation
            if (situation != null) {
                label = situation.intendedMessage
            }
        }
        return ratingPromptFor(store, RatingKind.CONVERSATION, current.id, label)
    }

    // The state as it is now. It only reads what the presenter holds, except that it notes when a step was first seen
    // working (busyStart).
    private fun stateNow(): CheckInState {
        val current = run
        val bar = barNow()
        val problem = problemNow()
        val chat = chatOf(current, itemsBeforeRun, problem)

        // The step that runs, with the moment it was first seen and the seconds left of a rate-limit wait.
        var busy: Busy? = null
        var runState: RunState? = null
        if (current != null) {
            runState = current.state
        }
        if (runState is RunState.Working) {
            busy = Busy(runState.step, busyStart(runState), runState.retryInSeconds)
        }

        // The mic, the speech pack of the learner's own language and its name.
        val profile = store.profile
        val micOffered = voiceOffered(services, profile)
        val packOffer = voicePackOffer(services, profile)
        var packLanguage = ""
        if (profile != null) {
            packLanguage = ownLanguageName(profile)
        }

        // "Start over" is possible while a check-in is open and not done.
        val open = current != null && runState !is RunState.Done
        val rating = ratingPrompt()
        // No model can run the first step: the question page offers the setup before the learner speaks.
        val needsSetup = current == null && !services.models.isReady()

        return CheckInState(
            chat = chat,
            bar = bar,
            busy = busy,
            draft = draft,
            voiceOffered = micOffered,
            canStartOver = open,
            startOverAsked = startOverAsked && open,
            voice = voiceCapture.voice,
            pack = packOffer,
            packLanguage = packLanguage,
            rating = rating,
            needsSetup = needsSetup,
            highlights = highlightsNow(),
            reasonDraft = reasonDraft,
        )
    }

    // What the keyword colors are found from: the run's own phrases once it has a translation (for the done page and
    // the translation page), and the learner's kept phrases (for what Gallito understood); null when they are off.
    private fun highlightsNow(): Highlights? {
        val current = run
        if (current == null) {
            return highlightsForActiveLanguage(store)
        }
        var language = store.activeLanguage
        if (language == null) {
            language = ""
        }
        return highlightsFor(store, language, current.translation, current.id)
    }

    // What the learner can do now: the input bar. The checks are in order: the first that fits wins.
    private fun barNow(): InputBar {
        val current = run
        // Before a run: the end of "Nothing today" or a win, the win's box, or the question.
        if (current == null) {
            if (finishedWithoutRun) {
                return InputBar.Finished
            }
            if (winMode) {
                return InputBar.Win
            }
            return InputBar.Typing(starterPlace(), starterLanguage(), missedExample, demoExample())
        }
        val state = current.state
        val step = stepNow()
        val problem = problemNow()
        // A failure seen before is over once the run moved on: a new one (after "Try again") counts from its own moment.
        if (state !is RunState.Failed) {
            pauseSeenFor = null
        }
        if (state is RunState.Working) {
            return InputBar.None
        }
        if (problem != null) {
            return InputBar.Problem(
                problem = problem,
                canChange = step == StepId.UNDERSTAND,
                again = afterTryAgain,
                step = step,
                canGoBack = canGoBackFrom(current, step),
                internetOff = !store.settings.internetAllowed,
                phrasesReady = step == StepId.PROFILE_UPDATE && current.translation != null,
                phoneModel = problem.kind == ScreenProblemKind.BUSY && services.models.writerOnPhone() != null,
                pauseEndsAt = pauseEndOf(state, problem),
            )
        }
        val asked = reasonAskedFor
        if (asked != null) {
            return InputBar.Reason(asked)
        }
        if (state is RunState.Waiting) {
            val result = state.result
            // The understanding step asked a follow-up question: the learner answers or skips it.
            if (result is StepResult.Question) {
                return followUpBar(current, result)
            }
            // The profile update that waits is confirmed by the presenter at once: the learner never decides it.
            if (state.step != StepId.PROFILE_UPDATE) {
                return InputBar.Confirm(state.step, state.step == StepId.CONVERSATION)
            }
        }
        if (state is RunState.Done) {
            return InputBar.Done(current.translation != null, payoffOf(current), rememberOf(state.additions), bigMoment)
        }
        return InputBar.None
    }

    // The follow-up [question] of [current] as the bar shows it: the learner's words and their earlier answers, the
    // question, and what Gallito goes on with if the learner skips (the draft's intended message; none when blank).
    private fun followUpBar(current: Run, question: StepResult.Question): InputBar.FollowUp {
        val answers = ArrayList<String>()
        answers.add(current.words)
        for (followUp in current.followUps) {
            answers.add(followUp.answer)
        }
        var guess: String? = null
        if (question.draft.intendedMessage.isNotBlank()) {
            guess = question.draft.intendedMessage
        }
        return InputBar.FollowUp(question.question, question.number, question.of, answers, guess)
    }

    // True when the run's back() is allowed at the failed or stopped [step]: an earlier step has a result.
    private fun canGoBackFrom(current: RunView, step: StepId?): Boolean {
        if (step == StepId.CONVERSATION) {
            return current.situation != null
        }
        if (step == StepId.TRANSLATE) {
            return current.conversation != null
        }
        if (step == StepId.PROFILE_UPDATE) {
            return current.translation != null
        }
        return false
    }

    // The Demo answers only one sentence; while it is in use that sentence is offered (the screen says why).
    private fun demoExample(): String? {
        if (services.models.usesDemo(StepId.UNDERSTAND)) {
            return DEMO_SAMPLE_INPUT
        }
        return null
    }

    // The language of the sentence starters, which become the learner's words: the learner's own language by its
    // English name, or empty without a profile (the screen then uses the app's language).
    private fun starterLanguage(): String {
        val profile = store.profile
        if (profile == null) {
            return ""
        }
        return ownLanguageName(profile)
    }

    // The place a sentence starter names ("At the gym I wanted to ask"): the learner's first place, or null without a
    // place or a profile.
    private fun starterPlace(): String? {
        val profile = store.profile
        if (profile == null) {
            return null
        }
        val places = placeTypes(profile)
        if (places.isEmpty()) {
            return null
        }
        return places[0]
    }

    // When the pause that a busy free model asked for ends, by the app's clock: the moment this presenter first saw the
    // failure ([state]) plus the pause of [problem]. Null for any other problem, or when the provider gave no pause.
    private fun pauseEndOf(state: RunState, problem: ScreenProblem): Instant? {
        val pause = problem.retryAfterSeconds
        if (state !is RunState.Failed || problem.kind != ScreenProblemKind.BUSY || pause == null) {
            return null
        }
        if (pauseSeenFor != state) {
            pauseSince = services.clock.instant()
        }
        pauseSeenFor = state
        return pauseSince.plusSeconds(pause.toLong())
    }

    // When the step that works now ([working]) began, by the app's clock: the moment this presenter first saw it. The
    // states of the wait for the free tier (a new one each second) belong to the same start: the module gives them the
    // same startedAt.
    private fun busyStart(working: RunState.Working): Instant {
        val seen = busySeenFor
        if (seen == null || seen.step != working.step || seen.startedAt != working.startedAt) {
            busySince = services.clock.instant()
        }
        busySeenFor = working
        return busySince
    }
}

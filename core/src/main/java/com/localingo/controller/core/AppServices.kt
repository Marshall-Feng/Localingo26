package com.localingo.controller.core

// AppServices.kt
//
// What this file does: it is the one object that holds what the whole app shares: the saved data, the threads, the
// clock, the phone's services (speech, notifications, downloads, vibration), the place the learner is in (the
// navigator), the AI module with the app's choice of models, and the presenters.
//
// How it fits: the view's App makes one AppServices at start and gives it to every screen; every presenter gets it
// when it is made. Everything here is used from the main thread, except the call log (AttemptLog), which the AI
// module's worker thread fills, and writeFailed, which the io thread calls.

import com.localingo.ai.AiReadWrite
import com.localingo.ai.framework.Run
import com.localingo.controller.languages.LanguagesPresenter
import com.localingo.controller.quick.QuickSheetPresenter
import com.localingo.controller.quick.TerminatePresenter
import com.localingo.model.app.AppStore
import com.localingo.model.app.PhraseStatus
import com.localingo.controller.checkin.dropUnfinishedCheckIns
import java.io.File
import java.time.Clock
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * What the app shares:
 * - [store]: the saved data; [runner]: the threads; [clock]: the time;
 * - [speaker], [speechInput] and [notifier]: the phone's services (the speaker is used behind SlowerSpeaker, see the
 *   property speaker);
 * - [ai]: the AI module. It runs the check-ins and the phrase sets and knows which models can run; models (made here)
 *   tells it which model each step uses;
 * - [debuggable]: true in a debug build. Only then are model attempts kept for Developer options, and the Developer
 *   row is offered;
 * - [downloader]: the phone's download service (the default starts nothing). Presenters never see it, only downloads,
 *   which refuses while the Settings switch "Use the internet" is off;
 * - [documentSaver]: saves a file the learner chooses a place for ("Export my data"; the default does not work);
 * - [appVersion]: the app's version name, written in the export's header;
 * - [haptics]: the phone's vibrator (the default has none). Presenters never see it, only the property haptics, which
 *   plays only while the Settings switch "Vibration" is on;
 * - [dev]: what Developer options ask the Demo to do; the app gives the same object to the AI module's wrapDemo hook;
 * - [samplesDir]: the folder of the fictional sample learners (a debug build only; null: none);
 * - [testKeys]: the test keys the build carries (a debug build only; see TestKeys.kt). The app has already saved them
 *   when it makes the services, and Settings asks which saved key is one of them.
 */
class AppServices(
    val store: AppStore,
    val runner: Runner,
    val clock: Clock,
    speaker: Speaker,
    speechInput: SpeechInput,
    val notifier: Notifier,
    val ai: AiReadWrite,
    val debuggable: Boolean = false,
    downloader: Downloader = NoDownloader,
    val documentSaver: DocumentSaver = NoDocumentSaver,
    val appVersion: String = "",
    haptics: Haptics = NoHaptics,
    val dev: DevFlags = DevFlags(),
    val samplesDir: File? = null,
    val testKeys: TestKeys = TestKeys.NONE,
) {
    // The values below are made in the order they are written, and then the "init" block runs.

    /** Which model each step runs on: the choices of Settings, applied to the AI module. */
    val models: ModelChoices = ModelChoices(ai, store, debuggable)

    /**
     * "Hear it": the phone's speaker behind SlowerSpeaker, which reads at three quarters of the phone's speed while the
     * Settings switch "Hear it slower" is on. The switch is read at every speak, so a change applies at once.
     */
    val speaker: Speaker = SlowerSpeaker({ store.settings.hearItSlower }, speaker)

    /**
     * The phone's speech recognizer. In a debug build it is wrapped so that Developer options can make it say a fixed
     * sentence (DevSpeechInput); in a release build it is the phone's own.
     */
    val speechInput: SpeechInput = recognizerFor(speechInput)

    /**
     * The one way to fetch a file from the internet: the phone's download service behind GatedDownloader, which
     * refuses while the Settings switch "Use the internet" is off (except the download the setup asks for, see
     * setupDownloads), for an address that is not on an allowed host, and when the phone has too little space. A
     * presenter starts every download here and nowhere else. The switch is read at every start, so a change applies
     * at once.
     */
    val downloads: Downloader = GatedDownloader({ store.settings.internetAllowed || setupDownloads }, downloader)

    /**
     * True while the setup is on its downloads page: the learner chose the models there and asked for them, so that
     * download runs even while the switch "Use the internet" is off (the switch is about everything after the setup:
     * the online writer and later downloads). Only the setup's presenter sets it.
     */
    var setupDownloads: Boolean = false

    /**
     * Short vibrations as feedback: haptics.play(Haptic.SUCCESS) is the whole call. It is the phone's vibrator behind
     * GatedHaptics, which plays only while the Settings switch "Vibration" is on. Call it only as the answer to the
     * learner's own action on a screen that is shown (see GatedHaptics.kt). Today the review round calls it (Got it,
     * Again, the end of a round), and Developer options try each pattern.
     */
    val haptics: Haptics = GatedHaptics({ store.settings.vibration }, haptics)

    // The one LanguagesPresenter, made the first time it is asked for (see languages); null until then.
    private var languagesPresenter: LanguagesPresenter? = null

    /**
     * The language chip's presenter: which language is active, switching, adding one. It is not the
     * presenter of a route: there is one for the life of the process (a switch must reach every screen), made on first
     * use (it reads the store and the navigator, which must exist first), and it is kept when the app drops the
     * presenters of the screens (replaceData): it only follows the store.
     */
    val languages: LanguagesPresenter
        get() {
            val existing = languagesPresenter
            if (existing != null) {
                return existing
            }
            val made = LanguagesPresenter(this)
            languagesPresenter = made
            return made
        }

    // The one TerminatePresenter, made the first time it is asked for (see terminate); null until then.
    private var terminatePresenter: TerminatePresenter? = null

    /**
     * The presenter of the terminate key at the top left of a task's screens and its question (TerminatePresenter);
     * like quickSheet, one for the life of the process.
     */
    val terminate: TerminatePresenter
        get() {
            val existing = terminatePresenter
            if (existing != null) {
                return existing
            }
            val made = TerminatePresenter(this)
            terminatePresenter = made
            return made
        }

    // The one QuickSheetPresenter, made the first time it is asked for (see quickSheet); null until then.
    private var quickSheetPresenter: QuickSheetPresenter? = null

    /**
     * The presenter of the settings key and the quick sheet (QuickSheetPresenter). Like languages it is not the presenter
     * of a route: there is one for the life of the process, because the sheet lies over every screen, made on first use
     * (it reads the store and the navigator, which must exist first).
     */
    val quickSheet: QuickSheetPresenter
        get() {
            val existing = quickSheetPresenter
            if (existing != null) {
                return existing
            }
            val made = QuickSheetPresenter(this)
            quickSheetPresenter = made
            return made
        }

    /** The model steps that run now, by key. */
    val running: RunningSteps = RunningSteps()

    /** The last model attempts and repairs. Empty unless the build is a debug build. */
    val attempts: AttemptLog = AttemptLog()

    /**
     * The last file write that failed (the io thread reports it), for Developer options; null when none failed. The
     * data stays in memory. "Volatile": the io thread writes it and the main thread reads it.
     */
    @Volatile
    var writeProblem: String? = null
        private set

    /**
     * Called on the main thread after a run changed (a model attempt or a repair was made); Developer options redraw.
     */
    var onAttempts: (() -> Unit)? = null

    /** True when the setup should open on its key page (set by openSetup, read once by the setup's presenter). */
    var setupOnKeyPage: Boolean = false

    /** Where the learner is. It starts at onboarding until the first launch is done. */
    val navigator: Navigator = Navigator(store.settings.onboarded)

    // The one presenter of each route, by presenter key (see presenterKey), in the order they were made.
    private val presenters: LinkedHashMap<String, Presenter<*>> = LinkedHashMap()

    init {
        // The phone's speech engine tells the presenters when it becomes ready, so no screen keeps saying "getting the
        // voice ready" after the voice is there.
        speaker.setOnChange({ phoneChanged() })
        // The recognizer tells them when what the phone has for a language changes (a check came back, a speech pack
        // arrived). "this." names the property (which may be wrapped in a debug build), not the constructor parameter
        // of the same name.
        this.speechInput.setOnChange({ phoneChanged() })
        // The download service tells them about progress and ends.
        downloads.setOnChange({ phoneChanged() })
        // A download that outlived the switch (the learner turned it off, then the app was closed) is ended at start.
        if (!store.settings.internetAllowed) {
            downloads.cancel()
        }
        // A skipped phrase is deleted when its visit ends. A skipped phrase that is still saved when the app starts is
        // left from a visit that was cut off (or from an older version): no screen lists it and nothing needs it, so it
        // goes.
        store.removePhrases({ phrase -> phrase.status == PhraseStatus.SKIPPED })
        // A check-in that was not finished when the app last ended goes, with its new phrases: a new run of the app
        // starts with a fresh check-in. No presenter exists yet.
        dropUnfinishedCheckIns(store)
        // Every step is given its model from the saved choices.
        models.applyChoices()
    }

    // The recognizer the app uses: [phone] itself, or in a debug build [phone] wrapped in DevSpeechInput.
    private fun recognizerFor(phone: SpeechInput): SpeechInput {
        if (debuggable) {
            return DevSpeechInput(phone, dev)
        }
        return phone
    }

    /**
     * Called by the runner's io thread when a file write threw [error]. Keeps the exception's class and message, never
     * learner text.
     */
    fun writeFailed(error: Exception) {
        writeProblem = "${error::class.simpleName}: ${error.message}"
    }

    /**
     * A presenter calls this with every [run] it starts, so that a debug build keeps its attempts for Developer
     * options.
     */
    fun track(run: Run) {
        if (debuggable) {
            attempts.add(run)
        }
    }

    /** A presenter calls this after each state of a run; Developer options redraw the attempts. */
    fun attemptsChanged() {
        if (debuggable) {
            val listener = onAttempts
            if (listener != null) {
                listener()
            }
        }
    }

    /** Opens the setup ("How should Gallito think?"): on its key page when [keyPage] is true. */
    fun openSetup(keyPage: Boolean = false) {
        setupOnKeyPage = keyPage
        navigator.go(Route.Setup)
    }

    /**
     * Tells every presenter that the phone's services changed what a screen shows (see Presenter.phoneChanged). Main
     * thread.
     */
    fun phoneChanged() {
        for (presenter in presenters.values) {
            presenter.phoneChanged()
        }
    }

    /** The time now, by the clock. */
    fun now(): LocalDateTime {
        return LocalDateTime.now(clock)
    }

    /** Today's date, by the clock. */
    fun today(): LocalDate {
        return LocalDate.now(clock)
    }

    /**
     * Turns the Settings switch "Use the internet" on or off ([on]) and saves it. Turning it off ends the download that
     * is under way: while it is off the app fetches nothing. Screens that wait for it (the speech pack offer, the model
     * file) redraw by themselves.
     */
    fun setInternetAllowed(on: Boolean) {
        // A model that is online is not used while the switch is off: the AI module is told before the screens are.
        models.applyChoices(store.settings.copy(internetAllowed = on))
        store.updateSettings({ settings -> settings.copy(internetAllowed = on) })
        if (!on) {
            downloads.cancel()
        }
        phoneChanged()
    }

    /**
     * True when the learner meets the step [key] of a task ("checkin.focus") for the first time: Gallito's hint then
     * comes sooner.
     */
    fun firstTimeOnStep(key: String): Boolean {
        return key !in store.settings.hintsSeen
    }

    /** Remembers that the learner met the step [key] (saved with the settings; nothing happens a second time). */
    fun markStepSeen(key: String) {
        if (key in store.settings.hintsSeen) {
            return
        }
        store.updateSettings({ settings -> settings.copy(hintsSeen = settings.hintsSeen + key) })
    }

    /**
     * Runs [change], which replaces what the store holds as a whole (delete everything, load a sample learner). First
     * the presenters are told to stop listening (Presenter.dispose): a presenter stops the run it holds, so that its
     * result is not written into data that is about to be gone. Then the data is replaced and the presenters are
     * dropped; each is made again, empty, when it is next needed.
     */
    fun replaceData(change: () -> Unit) {
        for (presenter in presenters.values) {
            presenter.dispose()
        }
        running.clear()
        change()
        presenters.clear()
    }

    /**
     * Deletes everything the app saved and starts again (see replaceData). The daily reminder is cancelled (its time
     * was a setting), the model attempts, the Developer flags and the learner's keys are forgotten too, and onboarding
     * is shown.
     */
    fun deleteEverything() {
        replaceData({ store.deleteAll() })
        notifier.cancelDaily()
        // The settings are the defaults again, so the internet is off: a download that runs is ended.
        downloads.cancel()
        attempts.clear()
        dev.reset()
        // The learner's own keys are forgotten with everything else.
        for (provider in ai.providers()) {
            ai.disconnect(provider.id)
        }
        models.applyChoices()
        navigator.resetTo(Route.Onboarding)
    }

    /** The presenter of [route] when it was made already, or null (nothing is made here). */
    fun presenterIfMade(route: Route): Presenter<*>? {
        return presenters[presenterKey(route)]
    }

    /**
     * Drops the presenter of [route] (the terminate key ended its task): it stops what it runs (Presenter.dispose) and is
     * made again, fresh from the saved data, the next time its screen is shown.
     */
    fun forgetPresenter(route: Route) {
        val key = presenterKey(route)
        val presenter = presenters[key]
        if (presenter != null) {
            presenters.remove(key)
            presenter.dispose()
        }
    }

    // The key a presenter is kept under: the route's own, except that the ways to open the check-in (typing, speaking,
    // suggestions) share one presenter, because there is one check-in.
    private fun presenterKey(route: Route): String {
        if (route is Route.CheckIn) {
            return "checkin"
        }
        return route.key
    }

    /**
     * The one presenter of [route], made on first use (newPresenterFor, ScreenPresenters.kt) and kept for the life of
     * the process, so a screen that is shown again finds its state and any step that is running.
     */
    fun presenter(route: Route): Presenter<*> {
        val key = presenterKey(route)
        val existing = presenters[key]
        if (existing != null) {
            return existing
        }
        val made = newPresenterFor(this, route)
        presenters[key] = made
        return made
    }
}

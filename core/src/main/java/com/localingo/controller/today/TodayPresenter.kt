package com.localingo.controller.today

// TodayPresenter.kt
//
// What this file does: it decides what a tap on Today does: start or go on with the check-in, open the new phrases,
// practice, review, open a place or the setup (Settings opens from the window's settings key). It keeps the state
// of Today up to date: the state is built again whenever the store or the running steps change (so a step that
// finishes while Today is shown updates it), and when the screen attaches (the date may have changed while the app was
// in the background). Each time Today shows, Gallito picks a new line for his bubble (BubbleLineChooser.kt); the line
// stays while Today is shown, unless it stops being true, and it is saved so the next one is never the same.
//
// How it fits: the app services (AppServices) make one TodayPresenter for the route Route.Today; the screen
// (view/today/TodayScreen.kt) draws its TodayState and calls its TodayActions. The state is built in
// TodayStateBuilder.kt.

import com.localingo.controller.core.AppServices
import com.localingo.controller.core.CheckInMode
import com.localingo.controller.core.Presenter
import com.localingo.controller.core.Route
import com.localingo.model.app.NameProblem
import com.localingo.model.app.PhraseItem
import com.localingo.model.app.PhraseStatus
import com.localingo.model.app.SourceKind
import com.localingo.model.app.dataSourceOn
import com.localingo.model.app.knownLanguage
import com.localingo.model.app.nameProblem
import com.localingo.model.app.withDataSource
import com.localingo.model.app.withPlace
import java.time.LocalDate
import kotlin.random.Random

// The place profile's data source, turned on when the learner adds a place.
private const val LOCATION_PROFILE: String = "location_profile"

/** The presenter of Today, with the app's [services]. */
class TodayPresenter(private val services: AppServices) :
    Presenter<TodayState>(todayStateOf(services)),
    TodayActions {

    // What is wrong with the place the learner last tried to add ("Add a place"), or null.
    private var addPlaceError: NameProblem? = null

    // The function given to the store and to the running steps (called when the store changes or a step starts or
    // ends), kept so that dispose can take the same one off again.
    private val refresher: () -> Unit = { refresh() }

    // The line Gallito says now (null: none picked since Today last showed).
    private var bubbleLine: BubbleLine? = null

    // The day the bubble was shown before this showing (null: never), read when Today shows, so "Good to see you!"
    // stays true while Today is shown even after today's day is saved.
    private var shownBefore: LocalDate? = null

    init {
        services.store.addListener(refresher)
        services.running.addListener(refresher)
    }

    /** The app dropped this presenter: it stops listening to the store and to the running steps. */
    override fun dispose() {
        services.store.removeListener(refresher)
        services.running.removeListener(refresher)
    }

    // The phone's speech recognizer changed: "Say it" appears or goes.
    override fun phoneChanged() {
        refresh()
    }

    // The date may have changed since the last state, and a presenter that was not shown missed nothing else. Today
    // shows again, so Gallito picks a new line.
    override fun onAttached() {
        bubbleLine = null
        shownBefore = services.store.settings.bubbleShownOn
        refresh()
    }

    // Builds the state again from what the app holds now, with Gallito's line and what is wrong with the place the
    // learner last tried to add.
    private fun refresh() {
        val built = todayStateOf(services)
        state = built.copy(bubble = lineFor(built), addPlaceError = addPlaceError)
    }

    // Gallito's line for [built]: none while the bubble tells a task; the line he has while it is still true; else a
    // new one, picked at random and never the last one, and saved with today's date.
    private fun lineFor(built: TodayState): TodayLine? {
        if (!bubbleIsFree(built)) {
            return null
        }
        val facts = bubbleFactsOf(built, services.now(), shownBefore, activeLanguageName())
        val kept = bubbleLine
        if (kept != null && lineFits(kept, facts)) {
            return todayLineOf(kept, facts)
        }
        val chosen = chooseLine(facts, services.store.settings.bubbleLine, Random.Default)
        // Kept before the settings are saved: saving tells the listeners, and this presenter then finds the line.
        bubbleLine = chosen.line
        val key = chosen.line.key
        val day = facts.now.toLocalDate()
        services.store.updateSettings({ settings -> settings.copy(bubbleLine = key, bubbleShownOn = day) })
        return chosen
    }

    // The English name of the language being learned ("Spanish"), or empty when there is none.
    private fun activeLanguageName(): String {
        val key = services.store.activeLanguage
        for (language in services.store.learnedLanguages) {
            if (language.key == key) {
                // The table's own name, which the facts are labeled with: "Mandarin Chinese" saved by a learner is
                // "Chinese (Mandarin)" there. A language the table does not know keeps its saved name.
                val known = knownLanguage(language.name)
                if (known != null) {
                    return known.name
                }
                return language.name
            }
        }
        return ""
    }

    override fun checkIn(mode: CheckInMode) {
        services.navigator.go(Route.CheckIn(mode))
    }

    override fun openSetup() {
        services.openSetup()
    }

    override fun openNewPhrases() {
        // The newest new phrase of the week decides which screen opens.
        for (phrase in thisWeeksPhrases(services)) {
            if (phrase.status == PhraseStatus.NEW) {
                services.navigator.go(routeOfNew(phrase))
                return
            }
        }
    }

    override fun practice() {
        val record = latestWithTranslation(services.store.activeCheckIns)
        if (record == null) {
            return
        }
        services.navigator.go(Route.Practice(record.id))
    }

    override fun review() {
        if (state.reviewDue > 0) {
            services.navigator.go(Route.ReviewRound)
        }
    }

    override fun addPlace(type: String) {
        val profile = services.store.profile
        if (profile == null || type.isBlank()) {
            return
        }
        // Only a name is kept (letters, never an address or numbers); what is wrong is shown under the shortcuts.
        val problem = nameProblem(type)
        addPlaceError = problem
        if (problem != null) {
            refresh()
            return
        }
        // The place goes into the profile, and the place profile is turned on, so its chip shows here. Each edit makes
        // the store tell its listeners, which draws Today again.
        services.store.edit(withPlace(type, services.today()))
        if (!dataSourceOn(profile, LOCATION_PROFILE)) {
            services.store.edit(withDataSource(LOCATION_PROFILE, true))
        }
        refresh()
    }

    override fun openPlace(type: String) {
        if (type in state.places) {
            services.navigator.go(Route.PlacePractice(type))
        }
    }
}

// The screen where a new phrase is approved: its check-in's new phrases, or the practice of its place.
private fun routeOfNew(phrase: PhraseItem): Route {
    return when (phrase.source.kind) {
        SourceKind.CHECK_IN -> Route.NewPhrases(phrase.source.id)
        SourceKind.PLACE -> Route.PlacePractice(phrase.source.id)
    }
}

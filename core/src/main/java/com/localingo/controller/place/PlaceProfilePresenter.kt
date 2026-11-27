package com.localingo.controller.place

// PlaceProfilePresenter.kt
//
// What this file does: it decides what a tap does on Settings > Place profile: the switch, the learner's kinds of
// place (with an x to take one out and a way to add one), and "pause at places" (home is paused by default). It changes
// the profile only through the learner's own edits (withPlace, withoutPlace, withDataSource) and the settings. Turning
// the switch on asks the phone for notifications once, after the screen said why.
//
// How it fits: the app services (AppServices) make one PlaceProfilePresenter for the route Route.PlaceProfile; the
// screen (view/place/PlaceProfileScreen.kt) draws its PlaceProfileState and calls its PlaceProfileActions. It listens
// to the store, so a place deleted in My data disappears here too.

import com.localingo.controller.core.AppServices
import com.localingo.controller.core.Presenter
import com.localingo.controller.core.Route
import com.localingo.controller.core.ownLanguageName
import com.localingo.model.app.AppSettings
import com.localingo.model.app.NameProblem
import com.localingo.model.app.dataSourceOn
import com.localingo.model.app.nameProblem
import com.localingo.model.app.withDataSource
import com.localingo.model.app.withPlace
import com.localingo.model.app.withoutPlace

// The name of the profile's data source that the switch turns on and off.
private const val LOCATION_PROFILE = "location_profile"

/** The presenter of the place profile, with the app's [services]. */
class PlaceProfilePresenter(private val services: AppServices) :
    Presenter<PlaceProfileState>(placeProfileStateOf(services, null, false)),
    PlaceProfileActions {

    private val store = services.store

    // What is wrong with the text the learner last tried to add, or null. Only this presenter knows it.
    private var addError: NameProblem? = null

    // True while the app's own question about notifications waits for the learner's answer.
    private var askingNotifications: Boolean = false

    // The function given to the store, kept so that dispose can take the same one off again.
    private val refresher: () -> Unit = { refresh() }

    init {
        store.addListener(refresher)
    }

    /** The app dropped this presenter: it stops listening to the store. */
    override fun dispose() {
        store.removeListener(refresher)
    }

    // The phone's notification setting may have changed while the screen was away.
    override fun onAttached() {
        refresh()
    }

    // Builds the state again from the store, the phone and what this presenter remembers.
    private fun refresh() {
        state = placeProfileStateOf(services, addError, askingNotifications)
    }

    override fun setOn(on: Boolean) {
        val profile = store.profile
        if (profile == null) {
            return
        }
        // Already as asked: nothing to do (and nothing to ask the phone).
        if (dataSourceOn(profile, LOCATION_PROFILE) == on) {
            return
        }
        // Notifications are what the switch is for. When the phone does not allow them yet, the app first says why in
        // its own words (the app's rule: the phone's permission is asked only after the screen said why); the phone is
        // asked on "Continue". The edit makes the store tell its listeners, which draws the question.
        if (on && !services.notifier.canNotify()) {
            askingNotifications = true
        }
        store.edit(withDataSource(LOCATION_PROFILE, on))
    }

    override fun allowNotifications() {
        askingNotifications = false
        refresh()
        // A refusal is only shown (practice stays on Today), so the answer itself does not matter: the state is
        // built again either way. "_" stands for the phone's answer, which is not needed here.
        services.notifier.askPermission({ _ -> refresh() })
    }

    override fun notNowNotifications() {
        askingNotifications = false
        refresh()
    }

    override fun togglePause(type: String) {
        val key = type.trim().lowercase()
        store.updateSettings({ old -> withPauseToggled(old, key) })
    }

    override fun removePlace(type: String) {
        if (store.profile == null || type.isBlank()) {
            return
        }
        store.edit(withoutPlace(type))
    }

    override fun addPlace(type: String) {
        if (store.profile == null || type.isBlank()) {
            return
        }
        val problem = nameProblem(type)
        addError = problem
        if (problem == null) {
            // The edit makes the store tell its listeners, and that draws the new list.
            store.edit(withPlace(type, services.today()))
        } else {
            // Nothing is saved, so only the error is drawn.
            refresh()
        }
    }

    override fun seePlaces() {
        services.navigator.go(Route.MyData)
    }
}

// The settings [old] with the place [key] paused when it was not, and resumed when it was. Every saved name is written
// in lower case without spaces at the ends, as the keys are compared.
private fun withPauseToggled(old: AppSettings, key: String): AppSettings {
    val paused = ArrayList<String>()
    for (place in old.pausedPlaces) {
        paused.add(place.trim().lowercase())
    }
    if (key in paused) {
        // Resume: the first copy of the key is taken out (a list saved by hand could hold it twice).
        paused.remove(key)
    } else {
        paused.add(key)
    }
    // "copy" makes new settings with the same fields, except the one named.
    return old.copy(pausedPlaces = paused)
}

// The state of the place profile, from the profile, the settings and the phone's notification setting; [addError] is
// what is wrong with the text the learner last tried to add, and [asking] whether the app's question about
// notifications waits for an answer.
private fun placeProfileStateOf(services: AppServices, addError: NameProblem?, asking: Boolean): PlaceProfileState {
    val profile = services.store.profile
    var on = false
    var types: List<String> = emptyList()
    var ownLanguage = ""
    if (profile != null) {
        on = dataSourceOn(profile, LOCATION_PROFILE)
        types = placeTypes(profile)
        ownLanguage = ownLanguageName(profile)
    }

    // The paused places, compared in lower case without spaces at the ends.
    val paused = HashSet<String>()
    for (place in services.store.settings.pausedPlaces) {
        paused.add(place.trim().lowercase())
    }
    val places = ArrayList<PlaceEntry>()
    for (type in types) {
        places.add(PlaceEntry(type, type.trim().lowercase() in paused))
    }

    // The common kinds of place the learner does not have yet (compared without case and spaces at the ends).
    val suggestions = ArrayList<String>()
    for (common in COMMON_PLACES) {
        var listed = false
        for (type in types) {
            if (type.trim().equals(common, ignoreCase = true)) {
                listed = true
            }
        }
        if (!listed) {
            suggestions.add(common)
        }
    }

    return PlaceProfileState(
        on = on,
        places = places,
        notificationsOff = on && !services.notifier.canNotify(),
        suggestions = suggestions,
        ownLanguage = ownLanguage,
        addError = addError,
        askNotifications = asking,
    )
}

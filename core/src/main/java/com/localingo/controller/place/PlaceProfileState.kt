package com.localingo.controller.place

// PlaceProfileState.kt
//
// What this file does: it says what the Place profile screen (Settings > Place profile) shows and what the learner can
// do there: the learner's own list of kinds of place (gym, grocery store), the switch that lets the app offer practice
// at them, which places are paused, and the app's own question before the phone asks for notifications. Only kinds of
// place are saved: never an address, never a coordinate (the screen says so in one line).
//
// How it fits: PlaceProfilePresenter builds a PlaceProfileState and implements PlaceProfileActions; the screen
// (view/place/PlaceProfileScreen.kt) draws the state and calls the actions.

import com.localingo.model.app.NameProblem

/** A kind of place in the profile ([type], as the profile writes it) and whether the learner [paused] it there. */
data class PlaceEntry(val type: String, val paused: Boolean)

/**
 * What the Place profile screen shows:
 * - [on]: the switch (the profile's data source "location_profile");
 * - [places]: the learner's kinds of place, in the profile's order;
 * - [notificationsOff]: the switch is on but the phone does not let the app show notifications (practice is still on
 *   Today);
 * - [suggestions]: the common kinds of place that are not in the list yet;
 * - [ownLanguage]: the learner's own language by its English name ("Spanish"; empty without a profile), the language a
 *   place chosen from the chips is saved in;
 * - [addError]: what is wrong with the text the learner last tried to add, or null;
 * - [askNotifications]: the switch was just turned on and the phone does not let the app notify yet: the screen asks,
 *   in the app's own words, whether the phone may be asked (the phone's question comes only after that).
 */
data class PlaceProfileState(
    val on: Boolean,
    val places: List<PlaceEntry>,
    val notificationsOff: Boolean,
    val suggestions: List<String>,
    val ownLanguage: String,
    val addError: NameProblem?,
    val askNotifications: Boolean,
)

/** What the learner can do in the place profile. */
interface PlaceProfileActions {
    /**
     * The switch. Turning it on, when notifications are not allowed yet, first asks the learner in the app's words
     * ([PlaceProfileState.askNotifications]); the phone is asked only after "Continue".
     */
    fun setOn(on: Boolean)

    /** "Continue" on the app's question: the phone is asked for notifications now. */
    fun allowNotifications()

    /** "Not now" on the app's question (or it was closed): the phone is not asked; practice stays on Today. */
    fun notNowNotifications()

    /** Pauses or resumes notifications at the kind of place [type]. */
    fun togglePause(type: String)

    /** Takes the kind of place [type] out of the list. */
    fun removePlace(type: String)

    /**
     * Adds a kind of place (a blank text does nothing; a text that is not a name shows [PlaceProfileState.addError]).
     */
    fun addPlace(type: String)

    /** Opens "What Localingo saved" (My data), where the places can be seen and deleted. */
    fun seePlaces()
}

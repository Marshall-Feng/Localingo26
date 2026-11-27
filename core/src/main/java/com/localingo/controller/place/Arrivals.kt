package com.localingo.controller.place

// Arrivals.kt
//
// What this file does: it is the one way in for "the learner is at a place". It offers practice there only when all of
// these hold: the learner has the place profile switched on, the kind of place is in their profile and not paused,
// practice was not offered there today, and the phone lets the app show a notification. The notification says
// "Practice ready" and nothing else: no place, no phrase, no word of the learner's.
//
// How it fits: Developer options call arrived (their button "Arrive at <place>"); a sensor will call it later, with
// the same rules. It reads and writes the saved settings (the paused places and the day of each offer) and asks the
// phone's notifier (Notifier) to show the notification, which opens the place practice (Route.PlacePractice).

import com.localingo.controller.core.AppServices
import com.localingo.controller.core.Route
import com.localingo.model.app.AppSettings
import com.localingo.model.app.dataSourceOn
import java.time.LocalDate

/** What [arrived] did. */
enum class Arrival {
    // The notification was shown.
    OFFERED,

    // The place profile switch is off.
    SWITCH_OFF,

    // The kind of place is not in the learner's profile (or there is no profile yet).
    UNKNOWN_PLACE,

    // The learner paused notifications at this kind of place.
    PAUSED,

    // Practice was already offered at this kind of place today.
    ALREADY_TODAY,

    // The phone does not let the app show notifications: practice is still on Today.
    NO_NOTIFICATIONS,
}

/**
 * Decides what to do when the learner arrives at the kind of place [type], with the app's [services], and does it.
 * Gives back what it did. Only OFFERED changes anything: the notification is shown and today is saved as the day of
 * this place's offer.
 */
fun arrived(services: AppServices, type: String): Arrival {
    val profile = services.store.profile
    if (profile == null) {
        return Arrival.UNKNOWN_PLACE
    }
    if (!dataSourceOn(profile, "location_profile")) {
        return Arrival.SWITCH_OFF
    }
    val entry = placeEntry(profile, type)
    if (entry == null) {
        return Arrival.UNKNOWN_PLACE
    }

    // The type as the profile writes it (the notification opens the practice for it), and the same in lower case
    // without spaces at the ends: the key under which a place is paused and its offer of the day is saved.
    val written = entry["type"]
    if (written !is String) {
        // placeEntry only finds entries with a text type, so this does not happen; it tells Kotlin the type.
        return Arrival.UNKNOWN_PLACE
    }
    val key = written.trim().lowercase()

    // Paused at this kind of place? The saved names are compared the same way.
    val settings = services.store.settings
    for (paused in settings.pausedPlaces) {
        if (paused.trim().lowercase() == key) {
            return Arrival.PAUSED
        }
    }

    // Once a day for each kind of place.
    val today = services.today()
    if (settings.placeOffers[key] == today) {
        return Arrival.ALREADY_TODAY
    }
    if (!services.notifier.canNotify()) {
        return Arrival.NO_NOTIFICATIONS
    }

    // Show the notification, then remember today as the day of this place's offer.
    services.notifier.practiceReady(Route.PlacePractice(written))
    services.store.updateSettings({ old -> withOfferToday(old, key, today) })
    return Arrival.OFFERED
}

// The settings [old] with [today] as the day practice was offered at the place [key] (an earlier day is replaced).
private fun withOfferToday(old: AppSettings, key: String, today: LocalDate): AppSettings {
    val offers = LinkedHashMap(old.placeOffers)
    offers[key] = today
    // "copy" makes new settings with the same fields, except the one named.
    return old.copy(placeOffers = offers)
}

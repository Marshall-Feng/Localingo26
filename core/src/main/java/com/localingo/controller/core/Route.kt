package com.localingo.controller.core

// Route.kt
//
// What this file does: it lists the places the app can show (Route) and the app's one root (TABS: Today). A Route is plain data
// that says which screen, and which thing it is about (a check-in, a place). Each route has a text key ("today",
// "phrases:2026-10-14_203000", "place:gym") that reads back to the same route (Route.fromKey).
//
// How it fits: the navigator (Navigator.kt) keeps a stack of routes; the app services (AppServices) keep one presenter
// for each route; notifications and the debug link name a screen by its key. There is no tab bar: every screen opens from Today, which is always the bottom of the stack.

/**
 * How a check-in starts: the learner types (TYPE), speaks (VOICE), or picks from the suggestions (SUGGESTIONS).
 */
enum class CheckInMode { TYPE, VOICE, SUGGESTIONS }

/**
 * One screen of the app. [key] is its text form; Route.fromKey reads it back. "sealed" means the classes below are the
 * only kinds of Route, so a "when" over a route can list them all. A "data object" is a route with nothing more to
 * say; a "data class" carries what the screen is about, and two of them are equal when they carry the same value.
 */
sealed class Route(val key: String) {

    // Today, the app's root; Review, opened over Today from its key.
    data object Today : Route("today")
    data object Review : Route("review")

    // The check-in, in the mode it opens with ("checkin:voice"; a plain "checkin" means TYPE).
    data class CheckIn(val mode: CheckInMode) : Route("checkin:" + mode.name.lowercase())

    // The new phrases and the practice chat of one check-in ("phrases:<id>", "practice:<id>").
    data class NewPhrases(val checkInId: String) : Route("phrases:" + checkInId)
    data class Practice(val checkInId: String) : Route("practice:" + checkInId)

    // A round of the spaced review: the kept phrases that are due, one card at a time.
    data object ReviewRound : Route("reviewround")

    // Phrases for one kind of place ("place:gym").
    data class PlacePractice(val type: String) : Route("place:" + type)

    data object PlaceProfile : Route("placeprofile")
    data object MyData : Route("mydata")
    data object Settings : Route("settings")
    data object Developer : Route("developer")

    data object Onboarding : Route("onboarding")

    // "How should Gallito think?": the choice of models and the key, reached from the first launch, from Today and from
    // a step that is not ready.
    data object Setup : Route("setup")

    // The pages that add a language (the same pages as the first launch, without the question about the learner's own
    // language).
    data object AddLanguage : Route("addlanguage")

    // A route prints as its key. "final" keeps the data classes above from printing themselves another way.
    final override fun toString(): String {
        return key
    }

    // A "companion object" holds functions of the class itself; a caller writes Route.fromKey(...).
    companion object {

        /**
         * The route with this [key], or null for a key that names no route. A route that needs an id is null when the
         * id is missing ("phrases:"), and a route that takes none is null when one is given ("today:x").
         */
        fun fromKey(key: String): Route? {
            // A key is "name" or "name:argument": the argument is everything after the first colon (a place type has
            // no colon). With no colon there is no argument (null), which is not the same as an empty one ("name:").
            val name = key.substringBefore(':')
            var argument: String? = null
            if (key.contains(':')) {
                argument = key.substringAfter(':')
            }

            // The routes that carry something need a non-empty argument.
            if (name == "phrases" || name == "practice" || name == "place") {
                if (argument == null || argument.isEmpty()) {
                    return null
                }
                if (name == "phrases") {
                    return NewPhrases(argument)
                } else if (name == "practice") {
                    return Practice(argument)
                } else {
                    return PlacePractice(argument)
                }
            }

            // The check-in: no argument means TYPE; otherwise the argument must be a mode's name in lower case.
            if (name == "checkin") {
                if (argument == null) {
                    return CheckIn(CheckInMode.TYPE)
                }
                for (mode in CheckInMode.entries) {
                    if (mode.name.lowercase() == argument) {
                        return CheckIn(mode)
                    }
                }
                // The Diary's way in is gone: an old "checkin:diary" opens the typed check-in.
                if (argument == "diary") {
                    return CheckIn(CheckInMode.TYPE)
                }
                return null
            }

            // Every other route takes no argument.
            if (argument != null) {
                return null
            }
            return when (name) {
                "today" -> Today
                "review" -> Review
                "reviewround" -> ReviewRound
                "placeprofile" -> PlaceProfile
                "mydata" -> MyData
                "settings" -> Settings
                "developer" -> Developer
                "onboarding" -> Onboarding
                "setup" -> Setup
                "addlanguage" -> AddLanguage
                else -> null
            }
        }
    }
}

/**
 * Whether the window opens a screen from the "route" extra of an intent. A release build does it only for an intent
 * that came through the notification entry ([throughNotificationEntry]: a non-exported alias that only the app's own
 * notifications can start), so no other app can open a screen by sending a route. A debug build ([debuggable]) also
 * accepts it from any intent: that is the debug link (adb shell am start ... with the extra "route").
 */
fun acceptsRoute(debuggable: Boolean, throughNotificationEntry: Boolean): Boolean {
    return debuggable || throughNotificationEntry
}

/** A root of the app: its [id] and the [root] route that is the bottom of the stack (only Today). */
data class Tab(val id: String, val root: Route)

/**
 * The app's roots: only Today since the tab bar went. Review opens over Today from its key.
 */
val TABS: List<Tab> = listOf(
    Tab("today", Route.Today),
)

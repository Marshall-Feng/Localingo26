package com.localingo.controller.core

// Haptics.kt
//
// What this file does: it declares the phone's vibrator as the plain-Kotlin code sees it: the four short vibrations
// the app can give (Haptic), what the phone's vibrator can do (HapticSupport), the port (Haptics) and a phone with no
// vibrator (NoHaptics).
//
// How it fits: the view (view/platform, AndroidHaptics) fills in the port and holds the table of how each vibration
// feels. The app services (AppServices) put a GatedHaptics (GatedHaptics.kt) in front of it, so nothing plays while the
// Settings switch "Vibration" is off. A vibration is feedback, not an alert: it answers an action of the learner on a
// screen that is shown, and is never played from the background, from a notification or from a timer. Today only the
// review round and Developer options play one.

/**
 * One short vibration the app can give as feedback to the learner's own action, the way a learning app buzzes for a
 * right answer, a wrong one and a finished lesson. A presenter says which one, because it knows what happened.
 */
enum class Haptic {
    // A light tick: a choice or a press.
    TAP,

    // A crisp double tick, rising: a right answer or a kept phrase.
    SUCCESS,

    // One heavier, low buzz, short and soft, never alarming: a wrong answer.
    ERROR,

    // A short rising pattern that ends in taps: a finished round or a goal reached.
    CELEBRATE,
}

/**
 * What the phone's vibrator can do: NONE, it has none; BASIC, only the simple effects (a tick, a click); RICH, composed
 * patterns (its motor supports the composition primitives).
 */
enum class HapticSupport { NONE, BASIC, RICH }

/** The phone's vibrator. Called on the main thread. */
interface Haptics {

    /**
     * Plays [pattern]. A call while another one plays replaces it, so feedback never queues up. Does nothing when the
     * phone has no vibrator or its touch feedback is off.
     */
    fun play(pattern: Haptic)

    /** What the phone's vibrator can do (Developer options say it). */
    fun support(): HapticSupport
}

/** A phone with nothing to vibrate with: the default of AppServices, so a build without a phone class works. */
object NoHaptics : Haptics {

    override fun play(pattern: Haptic) {
    }

    override fun support(): HapticSupport {
        return HapticSupport.NONE
    }
}

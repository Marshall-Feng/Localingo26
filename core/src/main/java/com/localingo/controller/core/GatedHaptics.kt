package com.localingo.controller.core

// GatedHaptics.kt
//
// What this file does: it is the one place where the Settings switch "Vibration" is kept. While the switch is off,
// nothing reaches the phone's vibrator.
//
// How it fits: the app services (AppServices) put a GatedHaptics in front of the phone's Haptics, so a presenter calls
// services.haptics.play(...) and never asks about the switch itself. The rule for every caller: a vibration answers the
// learner's own action on a screen that is shown. Never play one from the background, from a notification, from a
// timer, or when a model step finishes while the learner looks away.

/**
 * The phone's vibrator [inner] behind the switch. [on] says whether the switch "Vibration" is on now; it is asked at
 * every call, so a change applies at once. play reaches the vibrator only while the switch is on; support always tells
 * what the phone can do, because Developer options show it whatever the switch says.
 */
class GatedHaptics(private val on: () -> Boolean, private val inner: Haptics) : Haptics {

    override fun play(pattern: Haptic) {
        if (on()) {
            inner.play(pattern)
        }
    }

    override fun support(): HapticSupport {
        return inner.support()
    }
}

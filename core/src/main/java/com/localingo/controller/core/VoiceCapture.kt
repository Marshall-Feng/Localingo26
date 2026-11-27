package com.localingo.controller.core

// VoiceCapture.kt
//
// What this file does: it keeps the state of one "hold to talk" for a presenter. The learner holds a button, the phone
// turns their voice into text on the phone (no audio is recorded or stored), and the text comes back once. The
// microphone is on only between hold and release.
//
// How it fits: a presenter (the check-in, the practice) owns one VoiceCapture, passes its state (Voice)
// to the screen, and gets the final text through a function. It talks to the phone's recognizer through the
// SpeechInput port of the app services. Every call and every callback runs on the main thread.

import java.time.Duration
import java.time.Instant

/** What the learner sees of the voice: nothing, "listening" with the text so far, or why it did not work. */
sealed interface Voice {

    /** Not listening, and nothing went wrong. */
    data object Idle : Voice

    /**
     * The learner is holding the button. [partial] is the text heard so far (empty at first). [startedAt] is when the
     * recognizer became ready, which is when the timer starts; it is null for the moment between the touch and that
     * (the screen says it is getting ready).
     */
    data class Listening(val partial: String, val startedAt: Instant?) : Voice

    /** The last hold did not give text, because of [error]. The screen says why in plain words and offers typing. */
    data class Failed(val error: SpeechError) : Voice
}

/**
 * One capture, using the phone's recognizer of [services]. [onChange] is called after every change of voice. The final
 * text of a hold (never blank) is given once to the function passed to hold. A new hold while listening starts again;
 * release ends the listening, and the recognizer then answers with the final text or an error.
 */
class VoiceCapture(private val services: AppServices, private val onChange: () -> Unit) {

    /** The state of the voice now. */
    var voice: Voice = Voice.Idle
        private set

    /**
     * How long the last hold lasted, in whole seconds (0 until a hold ends after the recognizer was ready). Only the
     * length is kept, never any audio.
     */
    var lastSeconds: Int = 0
        private set

    // The number of the latest hold. Each hold remembers its own number, so a late answer of an earlier hold (its
    // number is no longer the latest) is ignored.
    private var holdNumber: Int = 0

    /** Starts listening in the language [tag]; the final text goes to [onText]. */
    fun hold(tag: String, onText: (String) -> Unit) {
        holdNumber = holdNumber + 1
        val thisHold = holdNumber
        voice = Voice.Listening("", null)
        onChange()
        services.speechInput.start(
            tag,
            onReady = {
                // The timer starts when the recognizer really listens, not when the button was touched.
                val current = voice
                if (thisHold == holdNumber && current is Voice.Listening) {
                    voice = Voice.Listening(current.partial, services.clock.instant())
                    onChange()
                }
            },
            onPartial = { text ->
                val current = voice
                if (thisHold == holdNumber && current is Voice.Listening) {
                    // A recognizer that sends text before it says it is ready starts the timer then.
                    var startedAt = current.startedAt
                    if (startedAt == null) {
                        startedAt = services.clock.instant()
                    }
                    voice = Voice.Listening(text, startedAt)
                    onChange()
                }
            },
            onFinal = { text ->
                if (thisHold == holdNumber) {
                    val said = text.trim()
                    if (said.isEmpty()) {
                        voice = Voice.Failed(SpeechError.NOTHING_HEARD)
                    } else {
                        voice = Voice.Idle
                        onText(said)
                    }
                    onChange()
                }
            },
            onError = { error ->
                if (thisHold == holdNumber) {
                    voice = Voice.Failed(error)
                    onChange()
                }
            },
        )
    }

    /**
     * The learner tapped to stop: the microphone is turned off, and the answer follows (the words, or "nothing heard").
     * A stop before the recognizer was even ready ends at once as nothing heard, so the screen always moves on; a late answer of that hold is ignored.
     */
    fun release() {
        val current = voice
        if (current is Voice.Listening) {
            // The length of the hold counts from the moment the recognizer was ready (a hold that ends before that
            // lasted no time). coerceAtLeast(0) keeps it from being negative if the clock went back.
            val startedAt = current.startedAt
            if (startedAt == null) {
                lastSeconds = 0
                holdNumber = holdNumber + 1
                services.speechInput.stop()
                voice = Voice.Failed(SpeechError.NOTHING_HEARD)
                onChange()
                return
            }
            val length = Duration.between(startedAt, services.clock.instant())
            lastSeconds = length.seconds.toInt().coerceAtLeast(0)
            services.speechInput.stop()
        }
    }

    /** Forgets an error (the learner typed instead). Does nothing while listening. */
    fun clear() {
        if (voice is Voice.Failed) {
            voice = Voice.Idle
            onChange()
        }
    }

    /** Stops everything: the screen is gone or the data was replaced. onChange is not called. */
    fun cancel() {
        // A new number, so any answer of the hold that was going on is ignored.
        holdNumber = holdNumber + 1
        if (voice is Voice.Listening) {
            services.speechInput.stop()
        }
        voice = Voice.Idle
    }
}

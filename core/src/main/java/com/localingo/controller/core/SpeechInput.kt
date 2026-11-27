package com.localingo.controller.core

// SpeechInput.kt
//
// What this file does: it declares the phone's speech recognizer as the plain-Kotlin code sees it: speech to text, on
// the phone only, for "hold to talk". No audio is recorded or stored: only the text comes back. It also names why
// listening can end without text (SpeechError) and what the phone has for a language (SpeechAvailability).
//
// How it fits: this is a port. The view (view/platform) fills it in with Android's on-device recognizer. A debug build
// wraps it in DevSpeechInput (DevSpeechInput.kt), so Developer options can make it "say" a fixed sentence. Presenters
// use it through VoiceCapture (VoiceCapture.kt) and the offers of VoiceOffers.kt. Every function is called on the main
// thread, and every callback is called on it too.

/** Why speech input ended without text. */
enum class SpeechError {
    // The learner did not allow the microphone.
    NOT_ALLOWED,

    // The phone has no on-device recognizer for this language, or none at all, and none can be fetched.
    UNAVAILABLE,

    // The recognizer exists but the speech pack of this language is not on the phone: the learner is offered to get it.
    LANGUAGE_MISSING,

    // The recognizer ran and heard nothing it could write down.
    NOTHING_HEARD,

    // The phone just asked for the microphone for the first time: the learner is told to hold the button again.
    PERMISSION_ASKED,

    // Any other failure of the recognizer.
    FAILED,
}

/**
 * What the phone has for turning the speech of one language into text on the phone:
 * - AVAILABLE: the recognizer has the language's speech pack.
 * - CAN_GET_PACK: the pack is not on the phone but can be had: the phone fetches it (Android 13 and later) or the
 *   learner adds it in the phone's speech settings (Android 12).
 * - GETTING_PACK: the phone is fetching it now.
 * - UNAVAILABLE: the phone has no on-device recognizer for the language and none can be fetched: typing is the way.
 * - UNKNOWN: not known yet (the phone has not answered, or it is Android 12 and no recognition has failed yet): the
 *   mic is offered, and a hold finds out.
 */
enum class SpeechAvailability { AVAILABLE, CAN_GET_PACK, GETTING_PACK, UNAVAILABLE, UNKNOWN }

/** Speech to text, on the phone only. */
interface SpeechInput {

    /**
     * What the phone has for the language [tag]. It may change by itself (a pack arrives): see setOnChange. Asking may
     * start a check in the phone, so the first answer can be UNKNOWN and a better one follows.
     */
    fun availability(tag: String): SpeechAvailability

    /**
     * True when the mic is shown for the language [tag]: the pack is there, it is not known to be missing, or the phone
     * cannot turn voice into text at all (a tap then says so in plain words and offers typing, instead of a mic that
     * vanished; review). False while a pack can be fetched or is being fetched: the screen shows
     * the speech pack card in place of the mic.
     */
    fun available(tag: String): Boolean {
        val availability = availability(tag)
        if (availability == SpeechAvailability.CAN_GET_PACK || availability == SpeechAvailability.GETTING_PACK) {
            return false
        }
        return true
    }

    /**
     * Gets the speech pack of the language [tag] (only after the learner pressed "Get the speech pack"). On Android 13
     * and later the phone's own speech service fetches it, and availability says GETTING_PACK meanwhile; on Android 12
     * the phone's speech settings open. Does nothing when the pack is there or nothing can be fetched.
     */
    fun getPack(tag: String)

    /**
     * Gives the function to call, on the main thread, when the availability may have changed (a check came back, a
     * pack arrived); null takes it back. Nothing by default.
     */
    fun setOnChange(listener: (() -> Unit)?) {
    }

    /**
     * Starts listening in the language [tag]:
     * - [onReady] is called once when the recognizer is really listening (a moment after the learner pressed: that is
     *   when the timer starts);
     * - [onPartial] gets the text so far while the learner speaks;
     * - [onFinal] gets the final text, once;
     * - [onError] is called instead of onFinal when no text came.
     * A call while listening replaces it.
     */
    fun start(
        tag: String,
        onPartial: (String) -> Unit,
        onFinal: (String) -> Unit,
        onError: (SpeechError) -> Unit,
        onReady: () -> Unit = {},
    )

    /** Stops listening. The recognizer then ends with onFinal or onError. Does nothing when not listening. */
    fun stop()
}

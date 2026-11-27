package com.localingo.controller.core

// DevSpeechInput.kt
//
// What this file does: it is the "say this" option of Developer options (debug builds only). It stands in for the
// phone's speech recognizer: while a sentence is set, holding the mic button gives that sentence instead of listening,
// through the same hold-to-talk path as a real recognizer (ready, the first words as partial text, the whole sentence
// when the learner lets go). With no sentence set, it only passes every call on.
//
// How it fits: the app services (AppServices) wrap the phone's SpeechInput in a DevSpeechInput in a debug build. It
// lets the voice check-in and the practice mic be tried on an emulator whose recognizer cannot be used.

/**
 * Wraps the phone's [real] recognizer (whatever engine is behind the SpeechInput port). [flags] holds the sentence
 * (DevFlags.sayThis); a hold with no sentence set is the real recognizer's.
 */
class DevSpeechInput(private val real: SpeechInput, private val flags: DevFlags) : SpeechInput {

    // The sentence of the simulated hold that is going on, or null when none runs.
    private var saying: String? = null

    // The function that takes the final text of the simulated hold.
    private var sayFinal: ((String) -> Unit)? = null

    // With a sentence set, the mic is always there (the sentence stands in for the recognizer).
    override fun availability(tag: String): SpeechAvailability {
        if (flags.sayThis != null) {
            return SpeechAvailability.AVAILABLE
        }
        return real.availability(tag)
    }

    // The pack is the real recognizer's.
    override fun getPack(tag: String) {
        real.getPack(tag)
    }

    // The change listener is the real recognizer's.
    override fun setOnChange(listener: (() -> Unit)?) {
        real.setOnChange(listener)
    }

    override fun start(
        tag: String,
        onPartial: (String) -> Unit,
        onFinal: (String) -> Unit,
        onError: (SpeechError) -> Unit,
        onReady: () -> Unit,
    ) {
        val sentence = flags.sayThis
        if (sentence == null) {
            saying = null
            real.start(tag, onPartial, onFinal, onError, onReady)
            return
        }
        saying = sentence
        sayFinal = onFinal
        onReady()
        // The first three words as the text heard so far, as a recognizer shows what it has understood while the
        // learner speaks.
        onPartial(firstWords(sentence, 3))
    }

    override fun stop() {
        val sentence = saying
        if (sentence == null) {
            real.stop()
            return
        }
        // The learner let go: the whole sentence comes back, once.
        saying = null
        val final = sayFinal
        if (final != null) {
            final(sentence)
        }
    }

    // The first [count] words of [sentence] (the parts between single spaces), joined by single spaces again.
    private fun firstWords(sentence: String, count: Int): String {
        val words = sentence.split(' ')
        val result = StringBuilder()
        var index = 0
        while (index < count && index < words.size) {
            if (index > 0) {
                result.append(' ')
            }
            result.append(words[index])
            index = index + 1
        }
        return result.toString()
    }
}

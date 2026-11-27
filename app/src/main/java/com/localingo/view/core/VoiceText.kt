package com.localingo.view.core

// VoiceText.kt
//
// What this file does: it gives the words for a hold-to-talk that did not give text. The controller says which kind
// of error (SpeechError); the view says it in the learner's language, always with typing as the way on.
//
// How it fits: the check-in and the practice show these words under the mic.

import android.content.Context
import com.localingo.R
import com.localingo.controller.core.SpeechError

/** The sentence the learner reads for [error], in the words of [context]. */
fun voiceErrorText(context: Context, error: SpeechError): String {
    val words = when (error) {
        SpeechError.NOT_ALLOWED -> R.string.voice_error_not_allowed
        SpeechError.UNAVAILABLE -> R.string.voice_error_unavailable
        SpeechError.LANGUAGE_MISSING -> R.string.voice_error_language_missing
        SpeechError.NOTHING_HEARD -> R.string.voice_error_nothing_heard
        SpeechError.PERMISSION_ASKED -> R.string.voice_error_permission_asked
        SpeechError.FAILED -> R.string.voice_error_failed
    }
    return context.getString(words)
}

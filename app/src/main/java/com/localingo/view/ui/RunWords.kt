package com.localingo.view.ui

// RunWords.kt
//
// What this file does: it gives the words for where an open check-in's run is (RunPlace): a short tag ("Waiting for
// you", "Working", "Needs a retry", "Paused"). The tag is always words, never color alone. It only chooses words; it
// decides nothing.
//
// How it fits: Today's bubble (TodayBubble) and My data (MyDataTexts) show the tag.

import com.localingo.R
import com.localingo.controller.core.RunPlace

/** The words (a string resource) of the tag for [place]. */
fun placeText(place: RunPlace): Int {
    return when (place) {
        RunPlace.WAITING -> R.string.diary_state_waiting
        RunPlace.WORKING -> R.string.diary_state_working
        RunPlace.NEEDS_RETRY -> R.string.diary_state_retry
        RunPlace.PAUSED -> R.string.diary_state_paused
    }
}

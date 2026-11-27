package com.localingo.view.core

// LiveRegion.kt
//
// What this file does: it says how a busy line that counts seconds talks to a screen reader. The line is a polite live
// region, so TalkBack says what Gallito is doing when it appears; but its text changes every second, and a screen
// reader that read every change would talk without stopping. So the line is a live region only for the change that
// shows a multiple of 15 seconds (and the first), and the other changes are silent. The words on the screen change
// every second as before.
//
// How it fits: the check-in and the place phrases call it before they set the text of their busy line.

import android.view.View
import android.widget.TextView

/**
 * Sets whether the next change of the text of [line] is announced: yes for the first second and for every 15th second
 * ([seconds] is the number the new text will show: a multiple of 15, 0 included), no for the others. Call it just
 * before the text is set.
 */
fun announceEvery15Seconds(line: TextView, seconds: Int) {
    if (seconds % 15 == 0) {
        line.accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
    } else {
        line.accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_NONE
    }
}

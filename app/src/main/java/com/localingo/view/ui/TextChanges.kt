package com.localingo.view.ui

// TextChanges.kt
//
// What this file does: it tells a screen every time the text in a box changed, with the whole text, so the screen can
// hand the learner's typed words to its presenter. The presenter keeps them in memory only: the question asked before
// a task is ended knows of them, and a "Not quite" sheet gets its words back when its screen is made again. Nothing of
// them is kept when the app is closed.
//
// How it fits: the task screens with a box of the learner's own words call whenTextChanges once, when they are made:
// the check-in's ask page and "Not quite" sheet and the practice's answer box. The boxes of "Type it first" (the
// review round, a place's rehearsal) do not.

import android.text.Editable
import android.text.TextWatcher
import android.widget.EditText

/** Calls [listener] with the whole text of [box] after every change of it (typing, pasting, a text the app put in). */
fun whenTextChanges(box: EditText, listener: (String) -> Unit) {
    box.addTextChangedListener(TextChangeWatcher(listener))
}

// The framework's way to hear a box change: three calls for each change, of which only the last one, after the change,
// is needed here.
private class TextChangeWatcher(private val listener: (String) -> Unit) : TextWatcher {

    override fun beforeTextChanged(text: CharSequence?, start: Int, count: Int, after: Int) {
    }

    override fun onTextChanged(text: CharSequence?, start: Int, before: Int, count: Int) {
    }

    override fun afterTextChanged(text: Editable?) {
        // A box never gives null here, but the framework's signature allows it: an empty text is used then.
        if (text == null) {
            listener("")
            return
        }
        listener(text.toString())
    }
}

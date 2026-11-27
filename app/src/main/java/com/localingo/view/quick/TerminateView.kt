package com.localingo.view.quick

// TerminateView.kt
//
// What this file does: it asks the terminate key's question: "Return to the main screen? All unsaved progress will be
// lost." with a red "Return" and "Stay". It draws what it is given; the answers go to the
// presenter. Back or a tap outside the question means "Stay".
//
// How it fits: MainActivity makes one for its window and attaches it to the app services' TerminatePresenter, which
// lives as long as the app's process, so a question that is open when the window is made again is asked again in the
// new window. The question is Dialogs.confirm, like every question before something goes.

import android.app.Dialog
import com.localingo.R
import com.localingo.controller.quick.TerminateActions
import com.localingo.controller.quick.TerminateState
import com.localingo.view.core.MainActivity
import com.localingo.view.ui.Dialogs

/** The terminate key's question in the [window]; its answers call [actions]. */
class TerminateView(private val window: MainActivity, private val actions: TerminateActions) {

    // The question while it is shown, or null.
    private var question: Dialog? = null

    /** Draws [state]: the question while the presenter asks it, else none. */
    fun render(state: TerminateState) {
        if (!state.asking) {
            dismiss()
            return
        }
        if (question != null) {
            return
        }
        question = Dialogs.confirm(
            window,
            window.getString(R.string.quick_terminate_body),
            window.getString(R.string.quick_terminate_yes),
            window.getString(R.string.quick_terminate_no),
            { actions.confirm() },
            { actions.cancel() },
            true,
            window.getString(R.string.quick_terminate_title),
        )
    }

    /** The window goes away: the question closes with it and stays asked in the presenter. */
    fun detach() {
        dismiss()
    }

    // Closes the question when one is shown. (Closing it from the app does not count as "Stay": only Back or a tap
    // outside it, which Dialogs.confirm hears as a cancel, does.)
    private fun dismiss() {
        val shown = question
        if (shown != null) {
            question = null
            shown.dismiss()
        }
    }
}

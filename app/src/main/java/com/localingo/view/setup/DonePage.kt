package com.localingo.view.setup

// DonePage.kt
//
// What this file does: it draws the last page of the setup: Gallito happy, a line that says the setup is done (or
// that Gallito cannot write yet, when no writer can run) and the button that ends it.
//
// How it fits: SetupScreen makes it and gives it every state; it shows itself only on the last page. Its views are in
// setup_done.xml.

import android.view.View
import android.widget.Button
import android.widget.TextView
import com.localingo.R
import com.localingo.controller.setup.SetupActions
import com.localingo.controller.setup.SetupPage
import com.localingo.controller.setup.SetupState
import com.localingo.view.ui.GallitoMood
import com.localingo.view.ui.GallitoView

/** The last page of the setup screen [root]. */
class DonePage(root: View, actions: SetupActions) {

    private val page: View = root.findViewById(R.id.setup_done)
    private val gallito: GallitoView = root.findViewById(R.id.setup_done_gallito)
    private val text: TextView = root.findViewById(R.id.setup_done_text)

    init {
        root.findViewById<Button>(R.id.setup_finish).setOnClickListener({ actions.finish() })
    }

    /** Shows the page while the state is on it. */
    fun render(state: SetupState) {
        if (state.page != SetupPage.DONE) {
            page.visibility = View.GONE
            return
        }
        page.visibility = View.VISIBLE
        gallito.show(GallitoMood.HAPPY)
        // The end says the truth: a setup with no writer that can run (the small model alone, the internet off) is
        // not "ready".
        if (state.writerReady) {
            text.setText(R.string.setup_done_text)
        } else {
            text.setText(R.string.setup_done_no_writer)
        }
    }
}

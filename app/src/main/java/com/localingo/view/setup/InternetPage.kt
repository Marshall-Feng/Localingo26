package com.localingo.view.setup

// InternetPage.kt
//
// What this file does: it draws the second page of the setup, "Use the internet?": the switch whose answer is applied
// when the learner goes on, the line that says the chosen models are downloaded either way, and the plain sentence
// that appears when the answer is "off" and Gemma was not chosen (then nothing on the phone could write). The buttons
// are Continue and Back.
//
// How it fits: SetupScreen makes it and gives it every state; it shows itself only on the internet page. Its views
// are in setup_internet.xml.

import android.content.Context
import android.view.View
import android.widget.Button
import com.localingo.R
import com.localingo.controller.setup.SetupActions
import com.localingo.controller.setup.SetupPage
import com.localingo.controller.setup.SetupState
import com.localingo.view.ui.SwitchRow

/** The internet page of the setup screen [root], in the window [context]. */
class InternetPage(root: View, private val context: Context, private val actions: SetupActions) {

    private val page: View = root.findViewById(R.id.setup_internet)
    private val toggle: SwitchRow = root.findViewById(R.id.setup_internet_switch)
    private val needed: View = root.findViewById(R.id.setup_internet_needed)

    init {
        root.findViewById<Button>(R.id.setup_internet_continue).setOnClickListener({ actions.internetDone() })
        root.findViewById<Button>(R.id.setup_internet_back).setOnClickListener({ actions.back() })
    }

    /** Shows the page while the state is on it. */
    fun render(state: SetupState) {
        if (state.page != SetupPage.INTERNET) {
            page.visibility = View.GONE
            return
        }
        page.visibility = View.VISIBLE
        toggle.show(
            context.getString(R.string.setup_internet_switch),
            context.getString(R.string.setup_internet_switch_text),
            state.internetChoice,
            { on -> actions.chooseInternet(on) },
        )
        if (state.writingNeedsInternet) {
            needed.visibility = View.VISIBLE
        } else {
            needed.visibility = View.GONE
        }
    }
}

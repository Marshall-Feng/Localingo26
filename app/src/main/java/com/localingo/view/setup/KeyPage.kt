package com.localingo.view.setup

// KeyPage.kt
//
// What this file does: it draws the key page of the setup: the online providers as chips, the button that opens the
// provider's page for a free key in the browser, the sentence that says what is sent (above the field, in plain
// words), the field for the learner's own key and what is wrong with it (one sentence for each reason; "Connect" waits
// while the provider is asked). While the switch "Use the internet" is off, the page says that connecting needs it and
// offers the button that turns it on ("Connect" waits).
//
// The key is read from the field when "Connect" is pressed, given to the presenter and cleared from the field at once;
// it is never kept in a view or a state.
//
// How it fits: SetupScreen makes it and gives it every state; it shows itself only on the key page. Its views are in
// setup_key.xml.

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import com.localingo.R
import com.localingo.ai.framework.KeyProblem
import com.localingo.controller.setup.SetupActions
import com.localingo.controller.setup.SetupPage
import com.localingo.controller.setup.SetupState
import com.localingo.view.ui.ChipRow
import com.localingo.view.ui.appText

/** The key page of the setup screen [root], in the window [context]. */
class KeyPage(root: View, private val context: Context, private val actions: SetupActions) {

    private val page: View = root.findViewById(R.id.setup_key)
    private val providers: ChipRow = root.findViewById(R.id.setup_providers)
    private val field: EditText = root.findViewById(R.id.setup_key_field)
    private val error: TextView = root.findViewById(R.id.setup_key_error)
    private val connect: Button = root.findViewById(R.id.setup_connect)
    private val off: View = root.findViewById(R.id.setup_key_off_group)

    // The page for a free key of the provider chosen now: the state gives it, the button opens it.
    private var keyUrl = ""

    init {
        root.findViewById<Button>(R.id.setup_get_key).setOnClickListener({ open(keyUrl) })
        connect.setOnClickListener({
            val typed = field.text.toString()
            // Cleared at once: the key is only in the presenter's call.
            field.setText("")
            actions.connectKey(typed)
        })
        root.findViewById<Button>(R.id.setup_key_allow).setOnClickListener({ actions.allowInternet() })
        root.findViewById<Button>(R.id.setup_key_later).setOnClickListener({ actions.skipKey() })
        root.findViewById<Button>(R.id.setup_key_back).setOnClickListener({ actions.back() })
    }

    /** Shows the page while the state is on it. */
    fun render(state: SetupState) {
        if (state.page != SetupPage.KEY) {
            page.visibility = View.GONE
            return
        }
        page.visibility = View.VISIBLE

        // One chip for each provider ("Groq (connected)" when it has a key); the chosen one is marked.
        val labels = ArrayList<String>()
        var chosen: Int? = null
        keyUrl = ""
        for (index in state.providers.indices) {
            val provider = state.providers[index]
            if (provider.connected) {
                labels.add(context.getString(R.string.setup_provider_connected, provider.name))
            } else {
                labels.add(provider.name)
            }
            if (provider.id == state.provider) {
                // The first chip with that id is marked, and its page is the one the button opens.
                if (chosen == null) {
                    chosen = index
                    keyUrl = provider.keyUrl
                }
            }
        }
        providers.showChips(labels, chosen, { tapped -> actions.chooseProvider(state.providers[tapped].id) })

        // One sentence for each reason a key was not accepted.
        val problem = state.keyProblem
        if (problem != null) {
            error.visibility = View.VISIBLE
            error.text = appText(context, problemText(problem))
        } else {
            error.visibility = View.GONE
        }

        // Connecting sends a request: it waits for the internet switch, and while the provider is asked.
        if (state.keyNeedsInternet) {
            off.visibility = View.VISIBLE
        } else {
            off.visibility = View.GONE
        }
        connect.isEnabled = !state.keyChecking && !state.keyNeedsInternet
        if (state.keyChecking) {
            connect.setText(R.string.setup_key_checking)
        } else {
            connect.setText(R.string.setup_connect)
        }
    }

    // The sentence for a reason the key was not accepted (a string resource).
    private fun problemText(problem: KeyProblem): Int {
        when (problem) {
            KeyProblem.EMPTY -> return R.string.setup_key_empty
            KeyProblem.MALFORMED -> return R.string.setup_key_malformed
            KeyProblem.REFUSED -> return R.string.setup_key_rejected
            KeyProblem.NO_CONNECTION -> return R.string.setup_key_no_connection
            KeyProblem.RATE_LIMIT -> return R.string.setup_key_rate_limit
            KeyProblem.OTHER -> return R.string.setup_key_other
        }
    }

    // Opens the provider's page [url] in the phone's browser. A phone with no browser shows nothing: the key can be
    // made on any computer.
    private fun open(url: String) {
        if (url.isEmpty()) {
            return
        }
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
        // The browser opens as a task of its own, outside the app.
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(intent)
        } catch (error: ActivityNotFoundException) {
            // No browser on this phone: nothing opens.
        }
    }
}

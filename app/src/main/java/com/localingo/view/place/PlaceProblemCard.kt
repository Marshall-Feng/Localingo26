package com.localingo.view.place

// PlaceProblemCard.kt
//
// What this file does: it draws the two calm cards of a visit to a place that stand for something not working. The
// problem card of a failed or stopped step: a title in plain words for its kind, why, "Try again" and, when the state
// says the setup mends it, "Set up Gallito"; an unreachable model while the internet switch is off says so and offers
// "Open Settings", as the check-in does. And the setup card, which takes the place of the choices while no model can
// write the phrases. The choices stay under the problem card, so the learner can choose something else. It draws what
// the state gives and decides nothing.
//
// How it fits: PlacePracticeScreen makes one and calls render with every state. The cards are parts of
// place_practice_screen.xml (place_practice_problem.xml and ui_setup_card.xml); the words of a problem come from the
// check-in's problemTitle and problemBody.

import android.view.View
import android.widget.TextView
import com.localingo.R
import com.localingo.controller.core.ScreenProblemKind
import com.localingo.controller.place.PlacePracticeActions
import com.localingo.controller.place.PlacePracticeState
import com.localingo.view.checkin.problemBody
import com.localingo.view.checkin.problemTitle
import com.localingo.view.ui.appText

/** The problem card and the setup card in [root], calling [actions]. */
class PlaceProblemCard(root: View, actions: PlacePracticeActions) {

    private val card: View = root.findViewById(R.id.place_problem)
    private val title: TextView = root.findViewById(R.id.place_problem_title)
    private val text: TextView = root.findViewById(R.id.place_problem_text)
    private val setup: View = root.findViewById(R.id.place_setup)
    private val settings: View = root.findViewById(R.id.place_settings)
    private val setupCard: View = root.findViewById(R.id.place_setup_card)

    init {
        root.findViewById<View>(R.id.place_try_again).setOnClickListener({ actions.tryAgain() })
        setup.setOnClickListener({ actions.openSetup() })
        settings.setOnClickListener({ actions.openSettings() })
        setupCard.findViewById<View>(R.id.setup_card_button).setOnClickListener({ actions.openSetup() })
    }

    /** Draws the problem of [state] (none: hidden), and the setup card while the choices are shown ([choosing]). */
    fun render(state: PlacePracticeState, choosing: Boolean) {
        val failed = state.problem
        if (failed == null) {
            card.visibility = View.GONE
        } else {
            card.visibility = View.VISIBLE
            title.setText(problemTitle(failed.kind))
            text.text = appText(text.context, problemBody(failed.kind, state.internetOff))
        }

        // An unreachable model while "Use the internet" is off: the switch is the likely reason (as in the check-in).
        if (failed != null && failed.kind == ScreenProblemKind.UNREACHABLE && state.internetOff) {
            settings.visibility = View.VISIBLE
        } else {
            settings.visibility = View.GONE
        }
        if (failed != null && state.setupHelps) {
            setup.visibility = View.VISIBLE
        } else {
            setup.visibility = View.GONE
        }
        if (choosing && state.needsSetup) {
            setupCard.visibility = View.VISIBLE
        } else {
            setupCard.visibility = View.GONE
        }
    }
}

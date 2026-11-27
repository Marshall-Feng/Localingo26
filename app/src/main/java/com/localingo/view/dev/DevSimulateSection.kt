package com.localingo.view.dev

// DevSimulateSection.kt
//
// What this file does: it draws the simulations of Developer options: make the next call of the Demo fail, or every
// call slow (these work with the Demo only); the sentence that the microphone button gives in place of the phone's
// recognizer ("Say this"); and "Arrive at" a place (the entry point a sensor will call), with what the arrival did.
//
// How it fits: DeveloperScreen makes it with the screen's view (its part is dev_simulate.xml) and calls render with
// every state. The arrival's words are the Places feature's (strings_place.xml).

import android.content.Context
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import com.localingo.R
import com.localingo.controller.core.DEMO_SAMPLE_INPUT
import com.localingo.controller.dev.DevActions
import com.localingo.controller.dev.DevState
import com.localingo.controller.place.Arrival
import com.localingo.view.ui.ChipRow

// The wait choices of "Slow model", in seconds, in the order of the chips (the labels are string resources).
private val SLOW_CHOICES: List<Int> = listOf(0, 5, 30)

/** The simulations section, inside the screen's view [root]. */
class DevSimulateSection(root: View, context: Context, actions: DevActions) : DevSection(root, context, actions) {

    private val simulateNote: TextView = root.findViewById(R.id.dev_simulate_note)
    private val failNext: Button = root.findViewById(R.id.dev_fail_next)
    private val failPending: TextView = root.findViewById(R.id.dev_fail_pending)
    private val slow: ChipRow = root.findViewById(R.id.dev_slow)
    private val sayText: EditText = root.findViewById(R.id.dev_say_text)
    private val sayState: TextView = root.findViewById(R.id.dev_say_state)
    private val places: ChipRow = root.findViewById(R.id.dev_places)
    private val arrival: TextView = root.findViewById(R.id.dev_arrival)

    init {
        failNext.setOnClickListener({ actions.failNextCall() })
        root.findViewById<View>(R.id.dev_say_on).setOnClickListener({ actions.setSayThis(sayText.text.toString()) })
        root.findViewById<View>(R.id.dev_say_off).setOnClickListener({ actions.setSayThis(null) })
    }

    /** Draws the Demo's simulations, "Say this" and "Arrive at" of [state]. */
    override fun render(state: DevState) {
        // The note "works with the Demo only" shows while another model is in use, and the button is then off.
        showIf(simulateNote, !state.demo)
        failNext.isEnabled = state.demo
        showIf(failPending, state.failPending && state.demo)

        // "Slow model": off, 5 or 30 seconds; the chip of the wait in use is chosen (none when it is another wait).
        val labels = listOf(
            context.getString(R.string.dev_slow_off),
            context.getString(R.string.dev_slow_5),
            context.getString(R.string.dev_slow_30),
        )
        var chosen: Int? = SLOW_CHOICES.indexOf(state.slowSeconds)
        if (chosen == -1) {
            chosen = null
        }
        slow.showChips(labels, chosen, { index ->
            if (state.demo) {
                actions.setSlow(SLOW_CHOICES[index])
            }
        })
        renderSay(state)
        renderPlaces(state)
    }

    // "Say this": the sentence box (started with the Demo's example, so a voice note on the Demo gets a real answer)
    // and what the microphone button gives now.
    private fun renderSay(state: DevState) {
        val sayThis = state.sayThis
        if (sayText.text.isEmpty()) {
            if (sayThis != null) {
                sayText.setText(sayThis)
            } else {
                sayText.setText(DEMO_SAMPLE_INPUT)
            }
        }
        if (sayThis != null) {
            sayState.text = context.getString(R.string.dev_say_now, sayThis)
        } else {
            sayState.text = context.getString(R.string.dev_say_none)
        }
    }

    // "Arrive at <place>": a chip for each place of the profile (one chip that says there is none, which does nothing,
    // when the profile has none), and what the arrival did.
    private fun renderPlaces(state: DevState) {
        if (state.places.isEmpty()) {
            places.showChips(listOf(context.getString(R.string.place_dev_none)), null, { })
        } else {
            places.showChips(state.places, null, { index -> actions.arriveAt(state.places[index]) })
        }
        val last = state.arrival
        if (last == null) {
            arrival.visibility = View.GONE
            arrival.text = null
            return
        }
        arrival.visibility = View.VISIBLE
        val words = when (last) {
            Arrival.OFFERED -> R.string.place_dev_result_offered
            Arrival.SWITCH_OFF -> R.string.place_dev_result_switch_off
            Arrival.UNKNOWN_PLACE -> R.string.place_dev_result_unknown
            Arrival.PAUSED -> R.string.place_dev_result_paused
            Arrival.ALREADY_TODAY -> R.string.place_dev_result_today
            Arrival.NO_NOTIFICATIONS -> R.string.place_dev_result_notifications
        }
        arrival.text = context.getString(words)
    }

    // Makes [view] visible when [shown] is true, else takes it out of the layout.
    private fun showIf(view: View, shown: Boolean) {
        if (shown) {
            view.visibility = View.VISIBLE
        } else {
            view.visibility = View.GONE
        }
    }
}

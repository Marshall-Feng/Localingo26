package com.localingo.view.place

// PlaceProfileScreen.kt
//
// What this file does: it draws Settings > Place profile (Figma "Interface 2.2"). It shows a PlaceProfileState: the
// switch "Save places", "Exact location" as plain text (no coordinate is ever used), the places of the
// learner as chips that pause or resume notifications there, the dashed chip "+ Add place", and the way to see and
// delete the places (My data). Only kinds of place are ever shown or saved, never an address. It decides nothing.
//
// How it fits: ScreenFactory pairs it with PlaceProfilePresenter (the PlaceProfileActions it calls). The layout is
// place_profile_screen.xml.

import android.app.Dialog
import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.widget.TextView
import com.localingo.R
import com.localingo.controller.place.PlaceProfileActions
import com.localingo.controller.place.PlaceProfileState
import com.localingo.model.app.NameProblem
import com.localingo.view.core.Screen
import com.localingo.view.ui.ChipRow
import com.localingo.view.ui.Dialogs
import com.localingo.view.ui.SwitchRow
import com.localingo.view.core.unsavedOwnWords

/** The place profile, drawn in [context], calling [actions]. */
class PlaceProfileScreen(context: Context, private val actions: PlaceProfileActions) :
    Screen<PlaceProfileState>(context) {

    override val root: View = View.inflate(context, R.layout.place_profile_screen, null)

    // The views of the layout.
    private val switch: SwitchRow = root.findViewById(R.id.place_switch)
    private val notifyOff: View = root.findViewById(R.id.place_notify_off)
    private val pause: ChipRow = root.findViewById(R.id.place_pause)
    private val error: TextView = root.findViewById(R.id.place_add_error)

    // The app's question about notifications while it is open, or null.
    private var notifyQuestion: Dialog? = null

    init {
        // "Exact location" is plain text in the layout: no coordinate is ever used, so there is nothing to switch.
        root.findViewById<View>(R.id.place_see).setOnClickListener({ actions.seePlaces() })
    }

    // The state drawn last: "+ Add place" offers its chips in the learner's own language and leaves out their places.
    private var shown: PlaceProfileState? = null

    override fun render(state: PlaceProfileState) {
        shown = state
        switch.show(context.getString(R.string.place_save_title), context.getString(R.string.place_save_description),
            state.on, { on -> actions.setOn(on) })
        if (state.notificationsOff) {
            notifyOff.visibility = View.VISIBLE
        } else {
            notifyOff.visibility = View.GONE
        }

        // Pausing: a chip for each place; a paused one is drawn as chosen (and is marked selected for the screen
        // reader). A tap on a chip pauses or resumes that place.
        val names = ArrayList<String>()
        val pausedPositions = HashSet<Int>()
        for (index in state.places.indices) {
            val place = state.places[index]
            names.add(place.type)
            if (place.paused) {
                pausedPositions.add(index)
            }
        }
        pause.showChoices(names, pausedPositions, { index -> actions.togglePause(state.places[index].type) })
        // A paused place is marked by the chip's check and pressed-in face, and its spoken name says "Paused" too.
        for (index in pausedPositions) {
            val chip = pause.getChildAt(index)
            if (chip != null) {
                chip.contentDescription = names[index] + ", " + context.getString(R.string.place_paused)
            }
        }

        // The dashed chip "+ Add place" comes last.
        val add = LayoutInflater.from(context).inflate(R.layout.ui_chip, pause, false) as TextView
        add.setBackgroundResource(R.drawable.bg_chip_add)
        add.setTextColor(context.getColor(R.color.accent_strong))
        add.setText(R.string.place_add_chip)
        add.setOnClickListener({ askForPlace() })
        pause.addView(add)

        // The app's own question before the phone asks for notifications: shown once while the state asks it.
        showNotificationQuestion(state.askNotifications)

        // What is wrong with the text the learner last tried to add.
        val addError = state.addError
        if (addError == null) {
            error.visibility = View.GONE
            error.text = ""
        } else {
            error.visibility = View.VISIBLE
            error.text = when (addError) {
                NameProblem.EMPTY -> context.getString(R.string.place_add_error_missing)
                NameProblem.TOO_LONG -> context.getString(R.string.place_add_error_long)
                NameProblem.BAD_CHARACTERS -> context.getString(R.string.place_add_error_bad)
            }
        }
    }

    // Opens the question "A note when practice is ready?" when [asked] (once), or closes it when it is no longer asked.
    // "Continue" lets the phone ask next; "Not now" (or closing it) leaves notifications off.
    private fun showNotificationQuestion(asked: Boolean) {
        val open = notifyQuestion
        if (asked && open == null) {
            notifyQuestion = Dialogs.confirm(context, context.getString(R.string.place_notify_body),
                context.getString(R.string.place_notify_continue), context.getString(R.string.place_notify_not_now),
                {
                    notifyQuestion = null
                    actions.allowNotifications()
                },
                {
                    notifyQuestion = null
                    actions.notNowNotifications()
                },
                false, context.getString(R.string.place_notify_title))
        } else if (!asked && open != null) {
            notifyQuestion = null
            open.dismiss()
        }
    }

    // "+ Add place": a text box for the kind of place ("gym"); what is wrong with it is said under the chips. The
    // chips are the common kinds of place in the learner's own language (a tap saves the word as shown), without the
    // places they already have.
    private fun askForPlace() {
        var ownLanguage = ""
        val places = ArrayList<String>()
        val state = shown
        if (state != null) {
            ownLanguage = state.ownLanguage
            for (place in state.places) {
                places.add(place.type)
            }
        }
        val choices = unsavedOwnWords(context, R.array.place_choices, ownLanguage, places)
        Dialogs.askText(context, context.getString(R.string.place_add_title), "", context.getString(R.string.place_add),
            context.getString(R.string.action_cancel), { text -> actions.addPlace(text) },
            hint = context.getString(R.string.place_add_hint),
            choices = choices)
    }
}

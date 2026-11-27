package com.localingo.view.settings

// SettingsSection.kt
//
// What this file does: it is the base of the parts of the Settings screen. The screen is made of sections (the
// languages, the goals and roles, the choice of models, the model files and the internet switches, the preferences);
// each one owns the views of its part of settings_screen.xml, draws its part of the SettingsState and sends the
// learner's choices to the SettingsActions. A section decides nothing.
//
// How it fits: SettingsScreen makes the sections and gives each state to every one of them. The sections share two
// helpers here: the dialog for one line of text, and the line that says what is wrong with a text.

import android.content.Context
import android.os.Bundle
import android.view.View
import android.widget.TextView
import com.localingo.R
import com.localingo.controller.settings.SettingsActions
import com.localingo.controller.settings.SettingsError
import com.localingo.controller.settings.SettingsField
import com.localingo.controller.settings.SettingsState
import com.localingo.model.app.NameProblem
import com.localingo.view.ui.Dialogs

/**
 * One part of the Settings screen: [root] is the screen's view tree, [context] the window's, [actions] what a choice
 * calls.
 */
abstract class SettingsSection(
    protected val root: View,
    protected val context: Context,
    protected val actions: SettingsActions,
) {

    /** Draws the part of [state] that belongs to this section. */
    abstract fun render(state: SettingsState)

    /** The screen is hidden: a section that has a dialog open closes it. Nothing by default. */
    open fun hide() {
    }

    /**
     * The window is about to be made again: the section writes into [saved] what is purely visual and would be lost
     * (SettingsScreen.saveVisual). Nothing by default.
     */
    open fun saveVisual(saved: Bundle) {
    }

    /** The window was made again: the section shows itself as [saved] says. Nothing by default. */
    open fun restoreVisual(saved: Bundle) {
    }

    /** Opens a box for one line of text under the title [title] (a string resource), started with [initial]. */
    protected fun askText(title: Int, initial: String, onDone: (String) -> Unit) {
        Dialogs.askText(
            context,
            context.getString(title),
            initial,
            context.getString(R.string.action_ok),
            context.getString(R.string.action_cancel),
            onDone,
        )
    }

    /**
     * Says what is wrong in the line [lineId] (a view id) when [error] is about one of [fields]; hides the line
     * otherwise. "vararg" lets a caller name one field or several.
     */
    protected fun showError(lineId: Int, error: SettingsError?, vararg fields: SettingsField) {
        val line = root.findViewById<TextView>(lineId)
        if (error == null || !fields.contains(error.field)) {
            line.visibility = View.GONE
            return
        }
        // A goal has its own limit and its own forbidden marks; every other box is a name.
        val goal = error.field == SettingsField.GOAL
        // The "when" names every kind of problem and has no "else", so a new kind does not compile until it has words.
        val words: Int
        when (error.problem) {
            NameProblem.EMPTY -> words = R.string.settings_error_missing
            NameProblem.TOO_LONG -> {
                if (goal) {
                    words = R.string.settings_error_too_long_goal
                } else {
                    words = R.string.settings_error_too_long_name
                }
            }
            NameProblem.BAD_CHARACTERS -> {
                if (goal) {
                    words = R.string.settings_error_bad_goal
                } else {
                    words = R.string.settings_error_bad_name
                }
            }
        }
        line.text = context.getString(words)
        line.visibility = View.VISIBLE
    }
}

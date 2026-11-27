package com.localingo.view.settings

// ProfileLists.kt
//
// What this file does: it draws the sections "Goals" and "Roles" of Settings: a white card of rows, each with a delete
// button (which asks first), and the dashed chip that adds one. The text of a new goal or role is typed in a dialog and given to the
// presenter, which checks it and says what is wrong (shown under the card).
//
// How it fits: SettingsScreen makes it with the screen's SettingsActions. Its views are in settings_lists.xml, inside
// settings_screen.xml.

import android.app.Dialog
import android.content.Context
import android.view.View
import android.widget.LinearLayout
import com.localingo.R
import com.localingo.controller.settings.SettingsActions
import com.localingo.controller.settings.SettingsField
import com.localingo.controller.settings.SettingsState
import com.localingo.view.ui.Dialogs
import com.localingo.view.ui.ItemRow
import com.localingo.view.ui.addRowWithLine
import com.localingo.view.core.unsavedOwnWords

/** The sections "Goals" and "Roles". */
class ProfileLists(root: View, context: Context, actions: SettingsActions) : SettingsSection(root, context, actions) {

    private val goals: LinearLayout = root.findViewById(R.id.settings_goals)
    private val roles: LinearLayout = root.findViewById(R.id.settings_roles)

    // The state drawn last: the role chips are in its own language and leave out its roles.
    private var shown: SettingsState? = null

    // Purely visual memory: the question "Remove this goal?" or "Remove this role?" while it is open.
    private var question: Dialog? = null

    init {
        // A new goal: one line of text.
        root.findViewById<View>(R.id.settings_goal_add).setOnClickListener({
            askText(R.string.settings_goal_title, "", { typed -> actions.addGoal(typed) })
        })
        // A new role: the role and, in a second box, the kind of place (optional). Common roles stand over the boxes as
        // chips, in the learner's own language and without the roles they already have; a tap adds that role at once,
        // saved as shown.
        root.findViewById<View>(R.id.settings_role_add).setOnClickListener({
            var ownLanguage = ""
            val roles = ArrayList<String>()
            val state = shown
            if (state != null) {
                ownLanguage = state.ownLanguage
                for (line in state.roles) {
                    roles.add(line.role)
                }
            }
            val choices = unsavedOwnWords(context, R.array.role_choices, ownLanguage, roles)
            Dialogs.askTwoTexts(
                context,
                context.getString(R.string.settings_role_title),
                context.getString(R.string.settings_role_hint),
                context.getString(R.string.settings_where_hint),
                context.getString(R.string.action_ok),
                context.getString(R.string.action_cancel),
                { role, where -> actions.addRole(role, where) },
                choices,
            )
        })
    }

    override fun render(state: SettingsState) {
        shown = state
        showError(R.id.settings_goal_error, state.error, SettingsField.GOAL)
        showError(R.id.settings_role_error, state.error, SettingsField.ROLE, SettingsField.WHERE)

        // One row for each goal, with its delete button; a card with no row is hidden.
        goals.removeAllViews()
        for (goal in state.goals) {
            val row = ItemRow(context)
            row.show(goal, null, null, null, {
                askRemove(R.string.settings_goal_remove_question, { actions.removeGoal(goal) })
            })
            addRowWithLine(goals, row)
        }
        showCardIf(goals, state.goals.isNotEmpty())

        // One row for each role: "nurse at hospital", or the role alone when it has no kind of place.
        roles.removeAllViews()
        for (line in state.roles) {
            var text = line.role
            if (line.where.isNotEmpty()) {
                text = context.getString(R.string.settings_role_at, line.role, line.where)
            }
            val row = ItemRow(context)
            row.show(text, null, null, null, {
                askRemove(R.string.settings_role_remove_question, { actions.removeRole(line.role) })
            })
            addRowWithLine(roles, row)
        }
        showCardIf(roles, state.roles.isNotEmpty())
    }

    // Asks [message] before a goal or a role goes. The yes is red; a yes calls [remove], a no does nothing.
    private fun askRemove(message: Int, remove: () -> Unit) {
        closeQuestion()
        question = Dialogs.confirm(
            context,
            context.getString(message),
            context.getString(R.string.settings_remove_yes),
            context.getString(R.string.action_cancel),
            {
                question = null
                remove()
            },
            { question = null },
            true,
        )
    }

    // Closes the question if it is open.
    private fun closeQuestion() {
        val open = question
        if (open != null) {
            open.dismiss()
        }
        question = null
    }

    /** The screen is hidden: the question goes. */
    override fun hide() {
        closeQuestion()
    }

    // Shows [card] when [hasRows] is true, and hides it otherwise.
    private fun showCardIf(card: LinearLayout, hasRows: Boolean) {
        if (hasRows) {
            card.visibility = View.VISIBLE
        } else {
            card.visibility = View.GONE
        }
    }
}

package com.localingo.view.settings

// ModelChoiceSection.kt
//
// What this file does: it draws the choice of models in the group "How Gallito thinks" of Settings: the Writer tile
// (its line names the writer, and a tap opens the list of writers), and, on the page Each step, the switch "Small
// model first" and one row for each step (its model, and a tap opens the list of models it may be given), and, on the
// page Online keys, one row for each online provider (connected or not: a tap connects, or asks before the key is
// forgotten). A model that cannot run now is listed with its reason, never hidden; a choice applies from the next
// step.
//
// How it fits: SettingsScreen makes it with the screen's SettingsActions; it draws the state's ModelsState
// (ModelChoiceState.kt). Its views are in settings_models.xml, inside settings_screen.xml; ModelPages shows the
// group's tiles and pages and fills the other tiles.

import android.app.Dialog
import android.content.Context
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.localingo.R
import com.localingo.ai.framework.StepId
import com.localingo.controller.settings.ModelChoiceLine
import com.localingo.controller.settings.ModelsState
import com.localingo.controller.settings.ProviderLine
import com.localingo.controller.settings.SettingsActions
import com.localingo.controller.settings.SettingsState
import com.localingo.controller.settings.StepModelRow
import com.localingo.view.ui.Dialogs
import com.localingo.view.ui.ItemRow
import com.localingo.view.ui.SwitchRow
import com.localingo.view.ui.addRowWithLine

/** The choice of models. */
class ModelChoiceSection(root: View, context: Context, actions: SettingsActions) :
    SettingsSection(root, context, actions) {

    // The Writer tile (row_settings_tile.xml), the card of "Small model first" and its switch, and the columns of the
    // steps' rows and of the keys' rows (PagedColumns, which are LinearLayouts that turn pages when the card is short).
    private val writerTile: View = root.findViewById(R.id.settings_models_open_writer)
    private val smallCard: View = root.findViewById(R.id.settings_small_card)
    private val small: SwitchRow = root.findViewById(R.id.settings_small)
    private val steps: LinearLayout = root.findViewById(R.id.settings_steps)
    private val keys: LinearLayout = root.findViewById(R.id.settings_keys)

    // The dialog that is open, so that leaving the screen closes it.
    private var dialog: Dialog? = null

    // The choice of models last drawn, which a tap on the Writer tile lists (null until the AI module listed them).
    private var lastModels: ModelsState? = null

    init {
        writerTile.findViewById<ImageView>(R.id.group_icon).setImageResource(R.drawable.ic_edit)
        writerTile.findViewById<TextView>(R.id.group_title).setText(R.string.settings_writer_title)
        writerTile.setOnClickListener({
            val models = lastModels
            if (models != null) {
                chooseWriter(models.writerChoices, models.writer)
            }
        })
    }

    override fun render(state: SettingsState) {
        val models = state.models
        lastModels = models
        if (models == null) {
            return
        }

        // The Writer tile's line: the writer's name (with its reason when it cannot run), or "None chosen".
        val writerLine = models.writer
        var writerText = context.getString(R.string.settings_writer_none)
        if (writerLine != null) {
            writerText = describe(writerLine)
        }
        val tileLine = writerTile.findViewById<TextView>(R.id.group_line)
        if (tileLine.text.toString() != writerText) {
            tileLine.text = writerText
        }

        // "Small model first" is there only when the small model is installed.
        if (models.smallInstalled) {
            smallCard.visibility = View.VISIBLE
        } else {
            smallCard.visibility = View.GONE
        }
        small.show(
            context.getString(R.string.settings_small_title),
            context.getString(R.string.settings_small_description),
            models.smallModel,
            { on -> actions.setSmallModel(on) },
        )

        // One row for each step.
        steps.removeAllViews()
        for (row in models.steps) {
            val stepRow = ItemRow(context)
            stepRow.show(stepName(row.step), null, null, stepText(row), null)
            stepRow.setOnTap(true, { chooseStepModel(row) })
            addRowWithLine(steps, stepRow)
        }

        // One row for each online provider: the test key of the build, connected, or no key.
        keys.removeAllViews()
        for (provider in models.providers) {
            val keyWords: Int
            if (provider.fromBuild) {
                keyWords = R.string.settings_key_test
            } else if (provider.connected) {
                keyWords = R.string.settings_key_connected
            } else {
                keyWords = R.string.settings_key_none
            }
            val keyRow = ItemRow(context)
            keyRow.show(provider.name, null, null, context.getString(keyWords), null)
            keyRow.setOnTap(true, { onKey(provider) })
            addRowWithLine(keys, keyRow)
        }
    }

    // A connected key is forgotten after a question; a missing one is connected on the key page of the setup.
    private fun onKey(provider: ProviderLine) {
        if (!provider.connected) {
            actions.openKeyPage()
            return
        }
        closeDialog()
        dialog = Dialogs.confirm(
            context,
            context.getString(R.string.settings_key_forget, provider.name),
            context.getString(R.string.settings_key_forget_yes),
            context.getString(R.string.action_cancel),
            { actions.forgetKey(provider.id) },
            {},
            destructive = true,
        )
    }

    // The writers as a list of choices, with "None chosen" first; the one chosen now is marked.
    private fun chooseWriter(choices: List<ModelChoiceLine>, current: ModelChoiceLine?) {
        val items = ArrayList<String>()
        items.add(context.getString(R.string.settings_writer_none))
        for (choice in choices) {
            items.add(describe(choice))
        }
        // The marked row: the writer chosen now (one row down, after "None chosen"), or "None chosen".
        var checked = 0
        if (current != null) {
            checked = indexOfModel(choices, current.modelText) + 1
        }
        closeDialog()
        dialog = Dialogs.choose(
            context,
            context.getString(R.string.settings_writer_title),
            items,
            checked,
            context.getString(R.string.action_cancel),
            { picked ->
                if (picked == 0) {
                    actions.chooseWriter(null)
                } else {
                    actions.chooseWriter(choices[picked - 1].modelText)
                }
            },
        )
    }

    // The models a step may be given, with "Same as the writer" first; a model of its own is marked.
    private fun chooseStepModel(row: StepModelRow) {
        val items = ArrayList<String>()
        items.add(context.getString(R.string.settings_step_follows))
        for (choice in row.choices) {
            items.add(describe(choice))
        }
        // The marked row: the step's own model (one row down), or "Same as the writer" when it follows the writer.
        var checked = 0
        val current = row.current
        if (row.own) {
            var currentText: String? = null
            if (current != null) {
                currentText = current.modelText
            }
            checked = indexOfModel(row.choices, currentText) + 1
        }
        closeDialog()
        dialog = Dialogs.choose(
            context,
            stepName(row.step),
            items,
            checked,
            context.getString(R.string.action_cancel),
            { picked ->
                if (picked == 0) {
                    actions.chooseStepModel(row.step, null)
                } else {
                    actions.chooseStepModel(row.step, row.choices[picked - 1].modelText)
                }
            },
        )
    }

    // The position of the model [modelText] in [choices], or -1 when it is not there (or is null).
    private fun indexOfModel(choices: List<ModelChoiceLine>, modelText: String?): Int {
        for (index in choices.indices) {
            if (choices[index].modelText == modelText) {
                return index
            }
        }
        return -1
    }

    // What a step shows under its name: its model (and "own choice" when the learner gave it one), or that it has no
    // model that can run.
    private fun stepText(row: StepModelRow): String {
        val current = row.current
        if (current == null) {
            return context.getString(R.string.settings_step_nothing)
        }
        val text = describe(current)
        if (row.own) {
            return context.getString(R.string.settings_step_own, text)
        }
        return text
    }

    // The name of a model, with its reason when it cannot run now.
    private fun describe(line: ModelChoiceLine): String {
        val reason = line.reason
        if (line.canRun || reason == null) {
            return line.name
        }
        val words = reasonWords(context, reason, line.detail)
        return context.getString(R.string.settings_choice_with_reason, line.name, words)
    }

    // The name of [step] in the learner's language.
    private fun stepName(step: StepId): String {
        // The "when" names every step and has no "else", so a new step does not compile until it has a name.
        val name: Int
        when (step) {
            StepId.UNDERSTAND -> name = R.string.settings_step_understand
            StepId.CONVERSATION -> name = R.string.settings_step_conversation
            StepId.TRANSLATE -> name = R.string.settings_step_translate
            StepId.PROFILE_UPDATE -> name = R.string.settings_step_profile_update
            StepId.PHRASE_SET -> name = R.string.settings_step_phrase_set
        }
        return context.getString(name)
    }

    // Closes the open dialog, if any.
    private fun closeDialog() {
        val open = dialog
        if (open != null) {
            open.dismiss()
        }
        dialog = null
    }

    override fun hide() {
        closeDialog()
    }
}

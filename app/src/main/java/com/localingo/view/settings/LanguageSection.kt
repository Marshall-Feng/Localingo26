package com.localingo.view.settings

// LanguageSection.kt
//
// What this file does: it draws two pages of Settings, Languages. "I speak": one row for each language the app offers
//, the learner's own
// one with a check mark; a tap saves another. "I am learning": a row for each language the learner learns, the one
// practiced now marked "Practicing now" (and a check mark), a tap on another makes it the one practiced (the language
// the app follows), and a delete button when there are two or more. There is no dialect: this version has none. The question before a language is removed is a dialog, made once for each question.
//
// How it fits: SettingsScreen makes it with the screen's SettingsActions and the app's LanguagesActions (the Languages
// feature's presenter, which does the switch). Its views are in settings_languages.xml, inside settings_screen.xml;
// LanguagePages shows the pages and their tiles. The words about a language come from the app shell's LanguageText.kt
// and the shared LanguageNames.kt.

import android.app.Dialog
import android.content.Context
import android.view.View
import android.widget.LinearLayout
import com.localingo.R
import com.localingo.controller.languages.LanguagesActions
import com.localingo.controller.languages.RemovalQuestion
import com.localingo.controller.settings.SettingsActions
import com.localingo.controller.settings.SettingsField
import com.localingo.controller.settings.SettingsState
import com.localingo.view.core.removeLanguageQuestion
import com.localingo.view.ui.Dialogs
import com.localingo.view.ui.ItemRow
import com.localingo.view.ui.addRowWithLine
import com.localingo.view.ui.languageDisplayName

/** The section "Languages"; [languages] switches the language the app follows. */
class LanguageSection(
    root: View,
    context: Context,
    actions: SettingsActions,
    private val languages: LanguagesActions,
) : SettingsSection(root, context, actions) {

    private val ownList: LinearLayout = root.findViewById(R.id.settings_own_list)
    private val list: LinearLayout = root.findViewById(R.id.settings_language_list)

    // The state last drawn, which the dialogs start from (purely visual memory: the presenter owns the data).
    private var shown: SettingsState? = null

    // The question before a language is removed (a dialog), and the question it was made for.
    private var dialog: Dialog? = null
    private var dialogFor: RemovalQuestion? = null

    override fun render(state: SettingsState) {
        shown = state
        renderOwnLanguages(state)
        showError(R.id.settings_language_error, state.error, SettingsField.OWN_LANGUAGE)
        renderLanguages(state)
        renderQuestion(state.removeLanguage)
    }

    // "I speak": a row for each offered language (the first launch's chips), in the app language; the learner's own one
    // has a check mark and is read as selected, so the mark is never color alone. A tap saves another, by its English
    // name.
    private fun renderOwnLanguages(state: SettingsState) {
        val languages = context.resources.getStringArray(R.array.onboarding_languages)
        ownList.removeAllViews()
        for (saved in languages) {
            val row = ItemRow(context)
            row.show(languageDisplayName(context, saved), null, null, null, null)
            val chosen = saved.equals(state.ownLanguage, ignoreCase = true)
            if (chosen) {
                row.setLeading(R.drawable.ic_check_circle_filled)
            }
            row.isSelected = chosen
            row.setOnTap(false, { actions.setOwnLanguage(saved) })
            addRowWithLine(ownList, row)
        }
    }

    // "I am learning": a row for each language, the one practiced now marked in words ("Practicing now") and with a
    // check mark; a tap on another makes it the one practiced. The last language cannot be removed, so it has no
    // delete button.
    private fun renderLanguages(state: SettingsState) {
        list.removeAllViews()
        for (line in state.languages) {
            var onRemove: (() -> Unit)? = null
            if (state.languages.size > 1) {
                onRemove = { actions.askRemoveLanguage(line.key) }
            }
            var caption: String? = null
            if (line.active) {
                caption = context.getString(R.string.settings_practicing_now)
            }
            val row = ItemRow(context)
            row.show(languageDisplayName(context, line.name), null, null, caption, onRemove)
            if (line.active) {
                row.setLeading(R.drawable.ic_check_circle_filled)
            } else {
                row.setOnTap(false, { languages.switchTo(line.key) })
            }
            row.isSelected = line.active
            addRowWithLine(list, row)
        }
    }

    // The question before a language is removed, as a dialog made once for each question ([asking]; null: none).
    private fun renderQuestion(asking: RemovalQuestion?) {
        if (asking == null) {
            closeDialog()
            dialogFor = null
            return
        }
        // The same question is already open: nothing to do.
        if (dialog != null && dialogFor == asking) {
            return
        }
        closeDialog()
        dialogFor = asking
        dialog = Dialogs.confirm(
            context,
            removeLanguageQuestion(context, asking.name, asking.counts),
            context.getString(R.string.language_remove_yes),
            context.getString(R.string.action_cancel),
            {
                dialog = null
                dialogFor = null
                actions.confirmRemoveLanguage()
            },
            {
                dialog = null
                dialogFor = null
                actions.cancelRemoveLanguage()
            },
            destructive = true,
        )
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

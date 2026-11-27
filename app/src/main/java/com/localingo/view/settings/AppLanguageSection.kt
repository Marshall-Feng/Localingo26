package com.localingo.view.settings

// AppLanguageSection.kt
//
// What this file does: it draws the page "App language" of Settings, Languages: one row for each choice of the
// language of the app's own words, "Same as the phone" first, then English, Spanish and Chinese, each in its own name
// so a learner finds it whatever words are shown now. The choice in use has a check mark and is read as selected; a tap
// on another one chooses it, and the window is made again in that language. It also gives appLanguageName, the words
// for a choice, which the tile of the page and the first launch's Welcome chip use too. The row was the last one of
// Reminder and sound, where the learner did not find it.
//
// How it fits: SettingsScreen makes it with the screen's SettingsActions and gives it every state. Its rows go into
// settings_languages.xml (the page settings_languages_app), which LanguagePages shows. The app language's names and
// locale come from the app shell's AppLanguage, which applies the choice when the window is made
// (MainActivity.attachBaseContext).

import android.app.Activity
import android.content.Context
import android.view.View
import android.widget.LinearLayout
import com.localingo.R
import com.localingo.controller.settings.SettingsActions
import com.localingo.controller.settings.SettingsState
import com.localingo.view.core.AppLanguage
import com.localingo.view.ui.ItemRow
import com.localingo.view.ui.addRowWithLine

/**
 * The words for the app language choice [tag] in the window [context]: "Same as the phone" for the empty tag, else the
 * language's own name ("English", "Espanol" with its accent, the Chinese name).
 */
fun appLanguageName(context: Context, tag: String): String {
    if (tag.isEmpty()) {
        return context.getString(R.string.settings_ui_language_phone)
    }
    return AppLanguage.ownName(tag)
}

/** The page of the app language. */
class AppLanguageSection(root: View, context: Context, actions: SettingsActions) :
    SettingsSection(root, context, actions) {

    private val list: LinearLayout = root.findViewById(R.id.settings_ui_language_list)

    override fun render(state: SettingsState) {
        // The choices: "Same as the phone" (the empty tag), then each supported language.
        val tags = ArrayList<String>()
        tags.add("")
        tags.addAll(state.uiLanguages)
        list.removeAllViews()
        for (tag in tags) {
            val row = ItemRow(context)
            row.show(appLanguageName(context, tag), null, null, null, null)
            // The choice in use: a check mark, and "selected" for a screen reader, so the mark is never color alone.
            val chosen = tag == state.uiLanguage
            if (chosen) {
                row.setLeading(R.drawable.ic_check_circle_filled)
            }
            row.isSelected = chosen
            row.setOnTap(false, { actions.setUiLanguage(tag) })
            addRowWithLine(list, row)
        }
        // The window was made in the language of its resources: when the saved choice is another one, the window is
        // made again in that language (the presenters live on in the app services, so nothing is lost).
        val wanted = AppLanguage.localeOf(state.uiLanguage).toLanguageTag()
        val current = context.resources.configuration.locales[0].toLanguageTag()
        if (current != wanted && context is Activity) {
            context.recreate()
        }
    }
}

package com.localingo.view.settings

// SettingsScreen.kt
//
// What this file does: it draws the Settings screen as a short list of groups (the chosen design: "let
// user exposed to fewest things each time and don't need to scroll up/down for additional information"). The list
// has Languages, Goals and roles, How Gallito thinks, Reminder and sound, Look, then Place profile, My data and
// (debug builds) Developer options; each row has an icon, its title and a line that says what is set. A tap on one of
// the first five shows that group alone on the page, under its own title; the back button and the back gesture return
// to the list. When the window is made again (a new theme from Look, a new app language, a rotation), the group that was
// open is open again in the new window (saveVisual, restoreVisual). Opened over a task, the list starts with a line
// that Back returns to it (renderReturns). The groups are nine sections, each in its own
// file: the tiles and pages of Languages (LanguagePages; one level deeper, the back gesture first closes its open page),
// with the language of the app's own words (AppLanguageSection) and the learner's languages (LanguageSection, which
// also switches the language the app follows) on them, the goals and roles
// (ProfileLists), the tiles and pages of "How Gallito thinks" (ModelPages; one level deeper, the back gesture first
// closes its open page), with the choice of models (ModelChoiceSection) and the model files and the internet switches
// (ModelSection) on them, the preferences (PreferenceSection) and the look of the app (LookSection). The screen gives
// each state to every section and decides nothing; every text is typed in a dialog and given to the presenter, which
// checks it and says what is wrong.
//
// How it fits: the app shell's ScreenFactory makes it for Route.Settings with the SettingsPresenter (its
// SettingsActions) and the app's LanguagesPresenter (AppServices.languages, its LanguagesActions). Its layout is
// settings_screen.xml; each tile of the list is row_settings_tile.xml.

import android.content.Context
import android.os.Bundle
import android.view.View
import android.widget.ImageView
import android.widget.ScrollView
import android.widget.TextView
import com.localingo.R
import com.localingo.controller.languages.LanguagesActions
import com.localingo.controller.quick.TaskUnder
import com.localingo.controller.settings.SettingsActions
import com.localingo.controller.settings.SettingsState
import com.localingo.view.core.AppThemes
import com.localingo.view.core.Screen
import com.localingo.view.core.lookOnStage
import com.localingo.view.ui.AppHeader
import com.localingo.view.ui.clockText
import com.localingo.view.ui.languageDisplayName

// The groups that open on the page of Settings itself, in the order of the list.
private enum class SettingsGroup { LANGUAGES, LISTS, MODELS, PREFERENCES, LOOK }

// The name under which the window's saved state keeps the group whose page is open.
private const val SAVED_GROUP: String = "settings_group"

/** The Settings screen in the window [context]; [actions] are Settings' and [languages] switches the language. */
class SettingsScreen(
    context: Context,
    private val actions: SettingsActions,
    languages: LanguagesActions,
) : Screen<SettingsState>(context) {

    override val root: View = View.inflate(context, R.layout.settings_screen, null)

    // The tiles and pages of "How Gallito thinks", kept by name so the screen can show its tiles and give it the back
    // gesture.
    private val modelPages: ModelPages = ModelPages(root, context, actions)

    // The tiles and pages of "Languages", kept by name for the same reasons.
    private val languagePages: LanguagePages = LanguagePages(root, context, actions)

    // The sections, in the order they are drawn (the order of the groups, top to bottom).
    private val sections: List<SettingsSection> = listOf(
        languagePages,
        AppLanguageSection(root, context, actions),
        LanguageSection(root, context, actions, languages),
        ProfileLists(root, context, actions),
        ModelChoiceSection(root, context, actions),
        ModelSection(root, context, actions),
        modelPages,
        PreferenceSection(root, context, actions),
        LookSection(root, context, actions),
    )

    // The views of the layout: the header, the list and its rows, and the five group pages.
    private val header: AppHeader = root.findViewById(R.id.settings_header)
    private val scroll: ScrollView = root.findViewById(R.id.settings_scroll)
    private val list: View = root.findViewById(R.id.settings_list)
    private val version: TextView = root.findViewById(R.id.settings_version)
    private val returns: TextView = root.findViewById(R.id.settings_returns)
    private val developer: View = root.findViewById(R.id.settings_developer)
    private val languagesRow: View = root.findViewById(R.id.settings_open_languages)
    private val listsRow: View = root.findViewById(R.id.settings_open_lists)
    private val modelsRow: View = root.findViewById(R.id.settings_open_models)
    private val preferencesRow: View = root.findViewById(R.id.settings_open_preferences)
    private val lookRow: View = root.findViewById(R.id.settings_open_look)
    private val placesRow: View = root.findViewById(R.id.settings_open_places)
    private val myDataRow: View = root.findViewById(R.id.settings_open_mydata)
    private val developerRow: View = root.findViewById(R.id.settings_open_developer)
    private val pages: Map<SettingsGroup, View> = mapOf(
        SettingsGroup.LANGUAGES to root.findViewById(R.id.settings_group_languages),
        SettingsGroup.LISTS to root.findViewById(R.id.settings_group_lists),
        SettingsGroup.MODELS to root.findViewById(R.id.settings_group_models),
        SettingsGroup.PREFERENCES to root.findViewById(R.id.settings_group_preferences),
        SettingsGroup.LOOK to root.findViewById(R.id.settings_group_look),
    )

    // Purely visual memory: the group whose page is open (null: the list is shown).
    private var open: SettingsGroup? = null

    init {
        // The rows of the list: the first five open their page, the others another screen.
        setRow(languagesRow, R.drawable.ic_translate, R.string.settings_languages)
        setRow(listsRow, R.drawable.ic_outlined_flag, R.string.settings_group_lists)
        setRow(modelsRow, R.drawable.ic_auto_awesome, R.string.settings_group_models)
        setRow(preferencesRow, R.drawable.ic_notifications_none, R.string.settings_group_preferences)
        setRow(lookRow, R.drawable.ic_palette, R.string.settings_group_look)
        setRow(placesRow, R.drawable.ic_place, R.string.place_profile_title)
        setRow(myDataRow, R.drawable.ic_privacy_tip, R.string.mydata_title)
        setRow(developerRow, R.drawable.ic_science, R.string.settings_developer)
        languagesRow.setOnClickListener({ openGroup(SettingsGroup.LANGUAGES) })
        listsRow.setOnClickListener({ openGroup(SettingsGroup.LISTS) })
        modelsRow.setOnClickListener({ openGroup(SettingsGroup.MODELS) })
        preferencesRow.setOnClickListener({ openGroup(SettingsGroup.PREFERENCES) })
        lookRow.setOnClickListener({ openGroup(SettingsGroup.LOOK) })
        placesRow.setOnClickListener({ actions.openPlaceProfile() })
        myDataRow.setOnClickListener({ actions.openMyData() })
        developerRow.setOnClickListener({ actions.openDeveloper() })
        showGroup(null, false)
    }

    override fun render(state: SettingsState) {
        for (section in sections) {
            section.render(state)
        }
        renderReturns(state.returnsTo)
        version.text = context.getString(R.string.settings_version, state.version)
        version.contentDescription = context.getString(R.string.settings_version_description, state.version)
        if (state.developer) {
            developer.visibility = View.VISIBLE
        } else {
            developer.visibility = View.GONE
        }

        // The line under each row: what is set now. The languages are saved by their English names; they are shown in
        // the app language, inside a sentence ("inglés, aprendiendo español", the Chinese names in Chinese).
        setLine(languagesRow, context.getString(R.string.settings_group_languages_line,
            languageDisplayName(context, state.ownLanguage, inSentence = true),
            languageDisplayName(context, state.targetLanguage, inSentence = true)))
        val goals = context.resources.getQuantityString(R.plurals.settings_goals_count, state.goals.size,
            state.goals.size)
        val roles = context.resources.getQuantityString(R.plurals.settings_roles_count, state.roles.size,
            state.roles.size)
        setLine(listsRow, context.getString(R.string.settings_group_lists_line, goals, roles))
        setLine(modelsRow, context.getString(onOffWords(state.internetAllowed),
            context.getString(R.string.settings_internet_title)))
        val reminder = state.reminder
        if (reminder != null) {
            val clock = clockText(context, reminder)
            setLine(preferencesRow, context.getString(R.string.settings_group_reminder_on, clock))
        } else {
            setLine(preferencesRow, context.getString(R.string.settings_group_reminder_off))
        }
        setLine(lookRow, context.getString(AppThemes.nameOf(state.theme)))
        setLine(placesRow, context.getString(onOffWords(state.placeProfileOn),
            context.getString(R.string.place_profile_title)))
        setLine(myDataRow, context.getString(R.string.diary_saved))
        setLine(developerRow, null)
    }

    // "%1$s: on" or "%1$s: off" for [on] (the words the place profile row has always used).
    private fun onOffWords(on: Boolean): Int {
        if (on) {
            return R.string.settings_places_on
        }
        return R.string.settings_places_off
    }

    // Gives the tile [row] of row_settings_tile.xml its [icon] and its [title].
    private fun setRow(row: View, icon: Int, title: Int) {
        row.findViewById<ImageView>(R.id.group_icon).setImageResource(icon)
        row.findViewById<TextView>(R.id.group_title).setText(title)
    }

    // Sets the line under the row [row] to [line] (null: no line).
    private fun setLine(row: View, line: String?) {
        val text = row.findViewById<TextView>(R.id.group_line)
        text.text = line
        if (line == null) {
            text.visibility = View.GONE
        } else {
            text.visibility = View.VISIBLE
        }
    }

    // A tap on a row of the list: its group alone on the page.
    private fun openGroup(group: SettingsGroup) {
        showGroup(group, false)
    }

    // The line at the top of the list when Settings was opened over the task [task]: Back returns to it as it was. Gone
    // when Settings was opened from a tab's own page (null).
    private fun renderReturns(task: TaskUnder?) {
        if (task == null) {
            returns.visibility = View.GONE
            return
        }
        val words = when (task) {
            TaskUnder.CHECK_IN -> R.string.quick_back_check_in
            TaskUnder.PRACTICE -> R.string.quick_back_practice
            TaskUnder.PHRASES -> R.string.quick_back_phrases
            TaskUnder.REVIEW -> R.string.quick_back_review
        }
        returns.text = context.getString(words)
        returns.visibility = View.VISIBLE
    }

    // Shows the page of [group] (null: the list), with its title in the header, from the top. On the Look page Gallito
    // carries two parts of the app in the theme (lookOnStage), there [atOnce] when the window was made again on it.
    private fun showGroup(group: SettingsGroup?, atOnce: Boolean) {
        open = group
        // "Languages" and "How Gallito thinks" always open on their tiles.
        languagePages.showTiles()
        modelPages.showTiles()
        if (group == null) {
            list.visibility = View.VISIBLE
            header.show(null, context.getString(R.string.settings_title))
        } else {
            list.visibility = View.GONE
            header.show(context.getString(R.string.settings_title), context.getString(titleOf(group)))
        }
        for (entry in pages.entries) {
            if (entry.key == group) {
                entry.value.visibility = View.VISIBLE
            } else {
                entry.value.visibility = View.GONE
            }
        }
        scroll.scrollTo(0, 0)
        lookOnStage(root, group == SettingsGroup.LOOK, atOnce)
        // The back gesture now belongs to the screen (a group is open) or to the app: the window is told.
        drawn()
    }

    // The title of [group]'s page: the same words as its row.
    private fun titleOf(group: SettingsGroup): Int {
        return when (group) {
            SettingsGroup.LANGUAGES -> R.string.settings_languages
            SettingsGroup.LISTS -> R.string.settings_group_lists
            SettingsGroup.MODELS -> R.string.settings_group_models
            SettingsGroup.PREFERENCES -> R.string.settings_group_preferences
            SettingsGroup.LOOK -> R.string.settings_group_look
        }
    }

    /** The back gesture closes an open group; on the list it belongs to the app. */
    override fun canGoBack(): Boolean {
        return open != null
    }

    override fun onBack(): Boolean {
        if (open == null) {
            return false
        }
        // A page of "How Gallito thinks" closes first, back to its tiles; then the group closes, back to the list.
        if (open == SettingsGroup.MODELS && modelPages.onBack()) {
            return true
        }
        if (open == SettingsGroup.LANGUAGES && languagePages.onBack()) {
            return true
        }
        showGroup(null, false)
        return true
    }

    override fun onHidden() {
        for (section in sections) {
            section.hide()
        }
        // Gallito puts the Look page's parts away.
        lookOnStage(root, false, false)
    }

    // The window is about to be made again (the learner chose a new theme or app language, or the phone was rotated):
    // the group whose page is open is kept by its name, and each section keeps its own visual state.
    override fun saveVisual(saved: Bundle) {
        val group = open
        if (group != null) {
            saved.putString(SAVED_GROUP, group.name)
        }
        for (section in sections) {
            section.saveVisual(saved)
        }
    }

    // The new window: the group that was open opens again, so the learner stays on the page they were on (Android
    // gives the list its scroll position back itself, since it has an id), then each section shows itself as it was
    // (ModelPages opens the page of "How Gallito thinks" that was open).
    override fun restoreVisual(saved: Bundle) {
        val name = saved.getString(SAVED_GROUP)
        for (group in SettingsGroup.values()) {
            if (group.name == name) {
                showGroup(group, true)
            }
        }
        for (section in sections) {
            section.restoreVisual(saved)
        }
    }
}

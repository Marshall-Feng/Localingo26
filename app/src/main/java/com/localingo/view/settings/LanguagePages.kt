package com.localingo.view.settings

// LanguagePages.kt
//
// What this file does: it shows the group "Languages" of Settings as four tiles, two to a row, each with a short line
// of what is set: App language (the choice of the
// app's own words), I speak (the learner's own language), I am learning (the language practiced now, and how many
// more) and Add a language. A tap on one of the first three shows its page alone, under its own title, with
// "Languages" above it; the back button and the back gesture return to the tiles. Add a language opens its own screen.
// Which page is open is purely visual memory; it is kept when the window is made again (a new app language, a new
// theme, a rotation), so choosing an app language leaves the learner on that page.
//
// How it fits: SettingsScreen makes it with the other sections and gives it every state; it asks it to show the tiles
// when the group opens (showTiles) and to close a page on the back gesture (onBack). The pages' rows are drawn by
// AppLanguageSection (App language) and LanguageSection (I speak, I am learning). Its views are in
// settings_languages.xml; each tile is row_settings_tile.xml.

import android.content.Context
import android.os.Bundle
import android.view.View
import android.widget.ImageView
import android.widget.ScrollView
import android.widget.TextView
import com.localingo.R
import com.localingo.controller.settings.SettingsActions
import com.localingo.controller.settings.SettingsState
import com.localingo.view.ui.AppHeader
import com.localingo.view.ui.languageDisplayName

// The pages of "Languages" that a tile opens, in the order of the tiles.
private enum class LanguagePage { APP, OWN, LEARNING }

// The name under which the window's saved state keeps the page that is open.
private const val SAVED_PAGE: String = "settings_languages_page"

/** The tiles and the pages of "Languages". */
class LanguagePages(root: View, context: Context, actions: SettingsActions) : SettingsSection(root, context, actions) {

    // The screen's header and its scrolling frame (kept only for a single part taller than the card), and the tiles.
    private val header: AppHeader = root.findViewById(R.id.settings_header)
    private val scroll: ScrollView = root.findViewById(R.id.settings_scroll)
    private val tiles: View = root.findViewById(R.id.settings_languages_tiles)
    private val appTile: View = root.findViewById(R.id.settings_languages_open_app)
    private val ownTile: View = root.findViewById(R.id.settings_languages_open_own)
    private val learningTile: View = root.findViewById(R.id.settings_languages_open_learning)
    private val addTile: View = root.findViewById(R.id.settings_languages_open_add)

    // Each page and its view, in the order of the tiles.
    private val pages: Map<LanguagePage, View> = mapOf(
        LanguagePage.APP to root.findViewById(R.id.settings_languages_app),
        LanguagePage.OWN to root.findViewById(R.id.settings_languages_own),
        LanguagePage.LEARNING to root.findViewById(R.id.settings_languages_learning),
    )

    // Purely visual memory: the page that is open (null: the tiles are shown).
    private var open: LanguagePage? = null

    init {
        setTile(appTile, R.drawable.ic_translate, R.string.settings_ui_language_title)
        setTile(ownTile, R.drawable.ic_record_voice_over, R.string.onboarding_own_label)
        setTile(learningTile, R.drawable.ic_outlined_flag, R.string.onboarding_target_label)
        setTile(addTile, R.drawable.ic_add, R.string.language_add)
        appTile.setOnClickListener({ openPage(LanguagePage.APP) })
        ownTile.setOnClickListener({ openPage(LanguagePage.OWN) })
        learningTile.setOnClickListener({ openPage(LanguagePage.LEARNING) })
        addTile.setOnClickListener({ actions.addLanguage() })
        // Add a language has no line: there is nothing set to say.
        setLine(addTile, null)
        showTiles()
    }

    override fun render(state: SettingsState) {
        setLine(appTile, appLanguageName(context, state.uiLanguage))
        setLine(ownTile, languageDisplayName(context, state.ownLanguage))

        // I am learning: the language practiced now, and how many others the learner learns ("Spanish and 1 more").
        var practiced = ""
        for (line in state.languages) {
            if (line.active) {
                practiced = languageDisplayName(context, line.name)
            }
        }
        val others = state.languages.size - 1
        if (others > 0) {
            setLine(learningTile, context.getString(R.string.settings_learning_more, practiced, others))
        } else {
            setLine(learningTile, practiced)
        }
    }

    /** Shows the tiles (the group's first page), from the top. The header is the screen's (SettingsScreen.showGroup). */
    fun showTiles() {
        showPage(null)
    }

    // A tap on a tile: its page alone, under its title, with the group's name above it.
    private fun openPage(page: LanguagePage) {
        showPage(page)
        header.show(context.getString(R.string.settings_languages), context.getString(titleOf(page)))
    }

    // Shows [page] (null: the tiles) and hides the others, from the top.
    private fun showPage(page: LanguagePage?) {
        open = page
        if (page == null) {
            tiles.visibility = View.VISIBLE
        } else {
            tiles.visibility = View.GONE
        }
        for (entry in pages.entries) {
            if (entry.key == page) {
                entry.value.visibility = View.VISIBLE
            } else {
                entry.value.visibility = View.GONE
            }
        }
        scroll.scrollTo(0, 0)
    }

    /**
     * The back gesture or the back button while the group is open: an open page closes and the tiles come back, under
     * the group's own title (true); on the tiles it does nothing here (false), and the screen goes back to the list.
     */
    fun onBack(): Boolean {
        if (open == null) {
            return false
        }
        showTiles()
        header.show(context.getString(R.string.settings_title), context.getString(R.string.settings_languages))
        return true
    }

    // The title of [page]: the same words as its tile.
    private fun titleOf(page: LanguagePage): Int {
        return when (page) {
            LanguagePage.APP -> R.string.settings_ui_language_title
            LanguagePage.OWN -> R.string.onboarding_own_label
            LanguagePage.LEARNING -> R.string.onboarding_target_label
        }
    }

    // Gives the tile [tile] of row_settings_tile.xml its [icon] and its [title].
    private fun setTile(tile: View, icon: Int, title: Int) {
        tile.findViewById<ImageView>(R.id.group_icon).setImageResource(icon)
        tile.findViewById<TextView>(R.id.group_title).setText(title)
    }

    // Sets the line under the tile [tile] to [line] (null: no line), only when it changes, so the card is not laid out
    // again for nothing.
    private fun setLine(tile: View, line: String?) {
        val text = tile.findViewById<TextView>(R.id.group_line)
        if (line == null || line.isEmpty()) {
            text.visibility = View.GONE
            return
        }
        if (text.text.toString() != line) {
            text.text = line
        }
        text.visibility = View.VISIBLE
    }

    // The window is about to be made again: the open page is kept by its name.
    override fun saveVisual(saved: Bundle) {
        val page = open
        if (page != null) {
            saved.putString(SAVED_PAGE, page.name)
        }
    }

    // The new window: the page that was open opens again (SettingsScreen has opened the group first).
    override fun restoreVisual(saved: Bundle) {
        val name = saved.getString(SAVED_PAGE)
        for (page in LanguagePage.values()) {
            if (page.name == name) {
                openPage(page)
            }
        }
    }
}

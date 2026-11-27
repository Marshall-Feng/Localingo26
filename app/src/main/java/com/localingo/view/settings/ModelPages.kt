package com.localingo.view.settings

// ModelPages.kt
//
// What this file does: it shows the group "How Gallito thinks" of Settings as tiles that open their own pages, so
// nothing on it scrolls. The first page is six tiles, two to a row, each with a short line of what
// is set: Writer, Each step, Online keys, Model files, Use the internet and Set up Gallito. A tap on Each step, Online
// keys, Model files or Use the internet shows that page alone, under its own title, with "How Gallito thinks" above
// it; the back button and the back gesture return to the tiles. Set up Gallito opens the setup. The Writer tile
// belongs to ModelChoiceSection, since a tap on it opens the list of writers at once. Which page is open is purely
// visual memory; it is kept when the window is made again (a new theme or app language, a rotation).
//
// How it fits: SettingsScreen makes it with the other sections and gives it every state; it asks it to show the tiles
// when the group opens (showTiles) and to close a page on the back gesture (onBack). The pages' rows and blocks are
// drawn by ModelChoiceSection (the steps and the keys) and ModelSection (the model files and the switches). Its views
// are in settings_models.xml; each tile is row_settings_tile.xml.

import android.content.Context
import android.os.Bundle
import android.view.View
import android.widget.ImageView
import android.widget.ScrollView
import android.widget.TextView
import com.localingo.R
import com.localingo.controller.settings.ModelFileKind
import com.localingo.controller.settings.SettingsActions
import com.localingo.controller.settings.SettingsState
import com.localingo.view.ui.AppHeader

// The pages of "How Gallito thinks" that a tile opens, in the order of the tiles.
private enum class ModelPage { STEPS, KEYS, FILES, INTERNET }

// The name under which the window's saved state keeps the page that is open.
private const val SAVED_PAGE: String = "settings_models_page"

/** The tiles and the pages of "How Gallito thinks". */
class ModelPages(root: View, context: Context, actions: SettingsActions) : SettingsSection(root, context, actions) {

    // The screen's header and its scrolling frame (kept only for a single part taller than the card), and the tiles.
    private val header: AppHeader = root.findViewById(R.id.settings_header)
    private val scroll: ScrollView = root.findViewById(R.id.settings_scroll)
    private val tiles: View = root.findViewById(R.id.settings_models_tiles)
    private val stepsTile: View = root.findViewById(R.id.settings_models_open_steps)
    private val keysTile: View = root.findViewById(R.id.settings_models_open_keys)
    private val filesTile: View = root.findViewById(R.id.settings_models_open_files)
    private val internetTile: View = root.findViewById(R.id.settings_models_open_internet)
    private val setupTile: View = root.findViewById(R.id.settings_models_open_setup)

    // Each page and its view, in the order of the tiles.
    private val pages: Map<ModelPage, View> = mapOf(
        ModelPage.STEPS to root.findViewById(R.id.settings_models_steps),
        ModelPage.KEYS to root.findViewById(R.id.settings_models_keys),
        ModelPage.FILES to root.findViewById(R.id.settings_models_files),
        ModelPage.INTERNET to root.findViewById(R.id.settings_models_internet),
    )

    // Purely visual memory: the page that is open (null: the tiles are shown).
    private var open: ModelPage? = null

    init {
        setTile(stepsTile, R.drawable.ic_tune, R.string.settings_models_steps)
        setTile(keysTile, R.drawable.ic_privacy_tip, R.string.settings_models_keys)
        setTile(filesTile, R.drawable.ic_download, R.string.settings_models_files)
        setTile(internetTile, R.drawable.ic_public, R.string.settings_internet_title)
        setTile(setupTile, R.drawable.ic_auto_awesome, R.string.settings_setup_button)
        stepsTile.setOnClickListener({ openPage(ModelPage.STEPS) })
        keysTile.setOnClickListener({ openPage(ModelPage.KEYS) })
        filesTile.setOnClickListener({ openPage(ModelPage.FILES) })
        internetTile.setOnClickListener({ openPage(ModelPage.INTERNET) })
        setupTile.setOnClickListener({ actions.openSetup() })
        showTiles()
    }

    override fun render(state: SettingsState) {
        // Use the internet: on or off.
        if (state.internetAllowed) {
            setLine(internetTile, context.getString(R.string.settings_switch_on))
        } else {
            setLine(internetTile, context.getString(R.string.settings_switch_off))
        }
        setLine(filesTile, filesLine(state))

        // The other lines need the choice of models, which the state has once the AI module has listed the models.
        val models = state.models
        if (models == null) {
            return
        }

        // Each step: "Not ready" when a step has no model that can run, else how many have a model of their own, else
        // that they all follow the writer.
        var notReady = false
        var own = 0
        for (row in models.steps) {
            if (row.current == null) {
                notReady = true
            }
            if (row.own) {
                own = own + 1
            }
        }
        if (notReady) {
            setLine(stepsTile, context.getString(R.string.settings_step_nothing))
        } else if (own > 0) {
            setLine(stepsTile, context.resources.getQuantityString(R.plurals.settings_steps_own_count, own, own))
        } else {
            setLine(stepsTile, context.getString(R.string.settings_step_follows))
        }

        // Online keys: the names of the providers that have a key (the build's test key counts), or "No key yet".
        val connected = ArrayList<String>()
        for (provider in models.providers) {
            if (provider.connected) {
                connected.add(provider.name)
            }
        }
        if (connected.isEmpty()) {
            setLine(keysTile, context.getString(R.string.settings_keys_none))
        } else {
            setLine(keysTile, connected.joinToString(context.getString(R.string.list_separator)))
        }

        // Set up Gallito: "Not ready" while no writer that can run is chosen; no line otherwise.
        val writer = models.writer
        if (writer == null || !writer.canRun) {
            setLine(setupTile, context.getString(R.string.settings_step_nothing))
        } else {
            setLine(setupTile, null)
        }
    }

    // The line of the Model files tile: a download or a check under way, or a failed download, says so (the words of
    // the file's own block); otherwise how many of the files are on this phone.
    private fun filesLine(state: SettingsState): String {
        var present = 0
        for (file in state.modelFiles) {
            // The "when" lists the kinds that have their own line; the others (on the phone, offered, by cable, none)
            // only count.
            when (file.kind) {
                ModelFileKind.RUNNING -> {
                    return context.getString(R.string.settings_file_running, fileSizeText(file.doneBytes),
                        fileSizeText(file.sizeBytes))
                }
                ModelFileKind.WAITING -> return context.getString(R.string.settings_file_waiting)
                ModelFileKind.CHECKING -> return context.getString(R.string.settings_file_checking)
                ModelFileKind.FAILED -> return context.getString(R.string.settings_file_failed)
                ModelFileKind.PRESENT -> present = present + 1
                ModelFileKind.NONE, ModelFileKind.OFFER, ModelFileKind.CABLE -> {
                }
            }
        }
        return context.getString(R.string.settings_files_present, present, state.modelFiles.size)
    }

    /** Shows the tiles (the group's first page), from the top. The header is the screen's (SettingsScreen.showGroup). */
    fun showTiles() {
        showPage(null)
    }

    // A tap on a tile: its page alone, under its title, with the group's name above it.
    private fun openPage(page: ModelPage) {
        showPage(page)
        header.show(context.getString(R.string.settings_group_models), context.getString(titleOf(page)))
    }

    // Shows [page] (null: the tiles) and hides the others, from the top.
    private fun showPage(page: ModelPage?) {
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
        header.show(context.getString(R.string.settings_title), context.getString(R.string.settings_group_models))
        return true
    }

    // The title of [page]: the same words as its tile.
    private fun titleOf(page: ModelPage): Int {
        return when (page) {
            ModelPage.STEPS -> R.string.settings_models_steps
            ModelPage.KEYS -> R.string.settings_models_keys
            ModelPage.FILES -> R.string.settings_models_files
            ModelPage.INTERNET -> R.string.settings_internet_title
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
        if (line == null) {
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
        for (page in ModelPage.values()) {
            if (page.name == name) {
                openPage(page)
            }
        }
    }
}

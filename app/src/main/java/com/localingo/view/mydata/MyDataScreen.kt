package com.localingo.view.mydata

// MyDataScreen.kt
//
// What this file does: it draws My data: a first page with three tiles and "Delete everything", and each tile's group
// on its own page, as Settings does: "What Localingo may use" (the switch for each kind of data), "Saved on this phone"
// (Gallito's message after a delete and the list of what is saved) and "Export my data" (with the message about how it
// went). Each tile says what is set in a short line. Which group is open is the screen's visual memory, like the
// Settings groups; the back gesture closes it. The list of what is saved is MyDataList, and the questions before
// anything is deleted are MyDataQuestion. It decides nothing: every delete goes through the presenter, which asks
// first.
//
// How it fits: the app's screen factory makes one for the My data route and connects it to the MyDataPresenter, whose
// MyDataState it draws and whose MyDataActions it calls. Its layout is mydata_screen.xml.

import android.content.Context
import android.os.Bundle
import android.view.View
import android.widget.ImageView
import android.widget.Button
import android.widget.TextView
import com.localingo.R
import com.localingo.controller.core.SaveProblem
import com.localingo.controller.mydata.ExportState
import com.localingo.controller.mydata.MyDataActions
import com.localingo.controller.mydata.MyDataState
import com.localingo.controller.mydata.Removed
import com.localingo.view.core.Screen
import com.localingo.view.ui.AppHeader
import com.localingo.view.ui.SwitchRow

// The key under which the open group is kept while the window is made again.
private const val SAVED_GROUP: String = "mydata_group"

// The groups of My data, each on its own page.
private enum class MyDataGroup { USE, SAVED, EXPORT }

/** The My data screen of the window [context], calling [actions]. */
class MyDataScreen(context: Context, private val actions: MyDataActions) : Screen<MyDataState>(context) {

    override val root: View = View.inflate(context, R.layout.mydata_screen, null)

    // 1. Find the views.
    private val header: AppHeader = root.findViewById(R.id.mydata_header)
    private val main: View = root.findViewById(R.id.mydata_main)
    private val useTile: View = root.findViewById(R.id.mydata_open_use)
    private val savedTile: View = root.findViewById(R.id.mydata_open_saved)
    private val exportTile: View = root.findViewById(R.id.mydata_open_export)
    private val pages: Map<MyDataGroup, View> = mapOf(
        Pair(MyDataGroup.USE, root.findViewById(R.id.mydata_group_use)),
        Pair(MyDataGroup.SAVED, root.findViewById(R.id.mydata_group_saved)),
        Pair(MyDataGroup.EXPORT, root.findViewById(R.id.mydata_group_export)),
    )
    private val removed: View = root.findViewById(R.id.mydata_removed)
    private val removedText: TextView = root.findViewById(R.id.mydata_removed_text)
    private val export: Button = root.findViewById(R.id.mydata_export)
    private val exportMessage: View = root.findViewById(R.id.mydata_export_message)
    private val exportMessageText: TextView = root.findViewById(R.id.mydata_export_message_text)

    // The list of saved items and the question that waits (a dialog) are classes of their own.
    private val list: MyDataList = MyDataList(root, context, actions)
    private val question: MyDataQuestion = MyDataQuestion(context, actions)

    // The group whose page is open, or null for the first page.
    private var open: MyDataGroup? = null

    init {
        // The tiles: their icons and titles, and a tap opens the group's page.
        setTile(useTile, R.drawable.ic_tune, context.getString(R.string.mydata_group_use))
        setTile(savedTile, R.drawable.ic_list, context.getString(R.string.mydata_saved_title))
        setTile(exportTile, R.drawable.ic_download, context.getString(R.string.mydata_export))
        useTile.setOnClickListener({ showGroup(MyDataGroup.USE) })
        savedTile.setOnClickListener({ showGroup(MyDataGroup.SAVED) })
        exportTile.setOnClickListener({ showGroup(MyDataGroup.EXPORT) })
        showPage(null)

        // 2. Connect the clicks.
        root.findViewById<View>(R.id.mydata_removed_ok).setOnClickListener({ actions.dismissRemoved() })
        root.findViewById<View>(R.id.mydata_everything).setOnClickListener({ actions.askDeleteEverything() })
        export.setOnClickListener({ actions.exportData() })
        root.findViewById<View>(R.id.mydata_export_ok).setOnClickListener({ actions.dismissExport() })
    }

    /** 3. Draws [state]. */
    override fun render(state: MyDataState) {
        renderTiles(state)
        renderSwitches(state)
        val gone = state.removed
        if (gone == null) {
            removed.visibility = View.GONE
            removedText.text = null
        } else {
            removed.visibility = View.VISIBLE
            removedText.text = removedMessage(gone)
        }
        renderExport(state.export)
        list.render(state)
        question.render(state.ask)
    }

    // Gallito's message after a check-in was deleted: "Removed the check-in, 4 phrases and 2 things from your profile",
    // and the real uses when some went too. Each count is a plural of its own, so "1 phrase" and "2 things" both read
    // right in every language.
    private fun removedMessage(gone: Removed): String {
        val phrases = context.resources.getQuantityString(R.plurals.mydata_removed_phrases, gone.phrases, gone.phrases)
        val things = context.resources.getQuantityString(R.plurals.mydata_removed_things, gone.profileThings,
            gone.profileThings)
        var message = context.getString(R.string.mydata_removed, phrases, things)
        if (gone.uses > 0) {
            val uses = context.resources.getQuantityString(R.plurals.mydata_removed_uses, gone.uses, gone.uses)
            message = context.getString(R.string.join_sentences, message, uses)
        }
        return message
    }

    // The export button waits while a save is under way; how it went is a message with OK (nothing for the learner who
    // closed the picker).
    private fun renderExport(state: ExportState) {
        val saving = state == ExportState.Saving
        export.isEnabled = !saving
        if (saving) {
            export.setText(R.string.mydata_export_saving)
        } else {
            export.setText(R.string.mydata_export)
        }
        var words: Int? = null
        if (state == ExportState.Saved) {
            words = R.string.mydata_export_saved
        } else if (state is ExportState.Failed) {
            if (state.problem == SaveProblem.NO_PLACE) {
                words = R.string.mydata_export_failed_place
            } else {
                words = R.string.mydata_export_failed_write
            }
        }
        if (words == null) {
            exportMessage.visibility = View.GONE
        } else {
            exportMessage.visibility = View.VISIBLE
            exportMessageText.setText(words)
        }
    }

    // The switches: check-ins, the place profile and voice notes, and "Exact location", which is shown off and locked
    // (no coordinate is ever used).
    private fun renderSwitches(state: MyDataState) {
        root.findViewById<SwitchRow>(R.id.mydata_checkins).show(
            context.getString(R.string.mydata_switch_checkins),
            context.getString(R.string.mydata_switch_checkins_description),
            state.switches.checkIns,
            { on -> actions.setCheckIns(on) },
        )
        root.findViewById<SwitchRow>(R.id.mydata_places).show(
            context.getString(R.string.mydata_switch_places),
            context.getString(R.string.mydata_switch_places_description),
            state.switches.places,
            { on -> actions.setPlaces(on) },
        )
        root.findViewById<SwitchRow>(R.id.mydata_voice).show(
            context.getString(R.string.mydata_switch_voice),
            context.getString(R.string.mydata_switch_voice_description),
            state.switches.voiceNotes,
            { on -> actions.setVoiceNotes(on) },
        )
        val exact = root.findViewById<SwitchRow>(R.id.mydata_exact)
        // A tap on it does nothing.
        exact.show(
            context.getString(R.string.mydata_switch_exact),
            context.getString(R.string.mydata_switch_exact_description),
            false,
            { },
        )
        exact.isEnabled = false
        exact.setOnClickListener(null)
    }

    // The line under each tile: the switches that are on, how many things are saved, what the export makes.
    private fun renderTiles(state: MyDataState) {
        val on = ArrayList<String>()
        if (state.switches.checkIns) {
            on.add(context.getString(R.string.mydata_switch_checkins))
        }
        if (state.switches.places) {
            on.add(context.getString(R.string.mydata_switch_places))
        }
        if (state.switches.voiceNotes) {
            on.add(context.getString(R.string.mydata_switch_voice))
        }
        if (on.isEmpty()) {
            setTileLine(useTile, context.getString(R.string.mydata_group_use_none))
        } else {
            setTileLine(useTile, on.joinToString(context.getString(R.string.list_separator)))
        }
        val count = state.items.size
        if (count == 0) {
            setTileLine(savedTile, context.getString(R.string.mydata_saved_empty))
        } else {
            setTileLine(savedTile, context.resources.getQuantityString(R.plurals.mydata_group_saved_count, count, count))
        }
        setTileLine(exportTile, context.getString(R.string.mydata_group_export_line))
    }

    // Gives the tile [tile] (row_settings_tile.xml) its [icon] and its [title].
    private fun setTile(tile: View, icon: Int, title: String) {
        tile.findViewById<ImageView>(R.id.group_icon).setImageResource(icon)
        tile.findViewById<TextView>(R.id.group_title).text = title
    }

    // Sets the line under the tile [tile] to [line] (only when it changes, so the card is not laid out for nothing).
    private fun setTileLine(tile: View, line: String) {
        val text = tile.findViewById<TextView>(R.id.group_line)
        if (text.text.toString() != line) {
            text.text = line
        }
    }

    // Shows the page of [group] (null: the first page) and tells the window, which may now give the back gesture to the
    // screen.
    private fun showGroup(group: MyDataGroup?) {
        showPage(group)
        drawn()
    }

    // Shows the page of [group] (null: the first page), with its title in the header.
    private fun showPage(group: MyDataGroup?) {
        open = group
        if (group == null) {
            main.visibility = View.VISIBLE
            header.show(context.getString(R.string.settings_title), context.getString(R.string.mydata_title))
        } else {
            main.visibility = View.GONE
            header.show(context.getString(R.string.mydata_title), titleOf(group))
        }
        for (entry in pages.entries) {
            if (entry.key == group) {
                entry.value.visibility = View.VISIBLE
            } else {
                entry.value.visibility = View.GONE
            }
        }
    }

    // The title of [group]'s page: the same words as its tile.
    private fun titleOf(group: MyDataGroup): String {
        return when (group) {
            MyDataGroup.USE -> context.getString(R.string.mydata_group_use)
            MyDataGroup.SAVED -> context.getString(R.string.mydata_saved_title)
            MyDataGroup.EXPORT -> context.getString(R.string.mydata_export)
        }
    }

    /** The back gesture closes an open group; on the first page it belongs to the app. */
    override fun canGoBack(): Boolean {
        return open != null
    }

    override fun onBack(): Boolean {
        if (open == null) {
            return false
        }
        showGroup(null)
        return true
    }

    /** The screen is hidden: the question's dialog goes. */
    override fun onHidden() {
        question.hide()
    }

    // The window is about to be made again: the open group is kept by its name.
    override fun saveVisual(saved: Bundle) {
        val group = open
        if (group != null) {
            saved.putString(SAVED_GROUP, group.name)
        }
    }

    // The new window: the group that was open opens again.
    override fun restoreVisual(saved: Bundle) {
        val name = saved.getString(SAVED_GROUP)
        for (group in MyDataGroup.values()) {
            if (group.name == name) {
                showGroup(group)
            }
        }
    }
}

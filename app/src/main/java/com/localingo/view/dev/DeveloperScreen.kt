package com.localingo.view.dev

// DeveloperScreen.kt
//
// What this file does: it draws Developer options (debug builds only): load a sample learner, pick how many phrases a
// check-in offers and Gallito's colors, read the prompts and choose a variant, make the Demo fail or slow down, set the
// sentence the microphone gives, try "Arrive at" a place, read the model attempts and repairs, and delete everything.
// The screen is made of four sections (DevToolsSection, DevPromptsSection, DevSimulateSection, DevLogsSection) that
// each draw their part of the DevState. As Settings since the redesign, the first page is a short list of
// the four groups; a tap shows one group alone on the page, and the back button and the back gesture return to the
// list. The screen itself asks the question that waits (a sample to load, delete everything) as a dialog, and lets the
// back gesture close the page of one attempt. The words around the data are string resources; the data (a model's
// reply, a message, a file name) is shown as it is.
//
// How it fits: the app's screen factory makes one for the Developer route, which only a debug build offers, and
// connects it to the DevPresenter, whose DevState it draws and whose DevActions it calls. Its layout is dev_screen.xml.

import android.app.Dialog
import android.content.Context
import android.os.Bundle
import android.view.View
import android.widget.ImageView
import android.widget.ScrollView
import android.widget.TextView
import com.localingo.R
import com.localingo.controller.dev.DevActions
import com.localingo.controller.dev.DevState
import com.localingo.controller.dev.Pending
import com.localingo.view.core.Screen
import com.localingo.view.ui.AppHeader
import com.localingo.view.ui.Dialogs


// The name under which saveVisual keeps the row id of the group whose page is open.
private const val SAVED_DEV_GROUP: String = "dev_group"
/** The Developer options screen of the window [context], calling [actions]. */
class DeveloperScreen(context: Context, private val actions: DevActions) : Screen<DevState>(context) {

    override val root: View = View.inflate(context, R.layout.dev_screen, null)

    // The four sections, in the order they are drawn.
    private val sections: List<DevSection> = listOf(
        DevToolsSection(root, context, actions),
        DevPromptsSection(root, context, actions),
        DevSimulateSection(root, context, actions),
        DevLogsSection(root, context, actions),
    )

    // Purely visual memory of this screen: the question being asked, the last state (for the back gesture), and the
    // group whose page is open (null: the list is shown).
    private var dialog: Dialog? = null
    private var last: DevState? = null
    private var openGroup: View? = null

    // The header, the list, the rows of the list and the page of each group (row id to page).
    private val header: AppHeader = root.findViewById(R.id.dev_header)
    private val scroll: ScrollView = root.findViewById(R.id.dev_scroll)
    private val list: View = root.findViewById(R.id.dev_list)
    private val groups: Map<Int, View> = mapOf(
        R.id.dev_open_tools to root.findViewById(R.id.dev_group_tools),
        R.id.dev_open_prompts to root.findViewById(R.id.dev_group_prompts),
        R.id.dev_open_simulate to root.findViewById(R.id.dev_group_simulate),
        R.id.dev_open_logs to root.findViewById(R.id.dev_group_logs),
    )
    private val titles: Map<Int, Int> = mapOf(
        R.id.dev_open_tools to R.string.dev_samples_heading,
        R.id.dev_open_prompts to R.string.dev_prompts_heading,
        R.id.dev_open_simulate to R.string.dev_simulate_heading,
        R.id.dev_open_logs to R.string.dev_attempts_heading,
    )
    private val icons: Map<Int, Int> = mapOf(
        R.id.dev_open_tools to R.drawable.ic_person,
        R.id.dev_open_prompts to R.drawable.ic_description,
        R.id.dev_open_simulate to R.drawable.ic_science,
        R.id.dev_open_logs to R.drawable.ic_list,
    )

    init {
        root.findViewById<View>(R.id.dev_reset).setOnClickListener({ actions.askReset() })
        // Each row of the list: its icon and title, and a tap that opens its group.
        for (rowId in groups.keys) {
            val row = root.findViewById<View>(rowId)
            val icon = icons[rowId]
            val title = titles[rowId]
            if (icon != null && title != null) {
                row.findViewById<ImageView>(R.id.group_icon).setImageResource(icon)
                row.findViewById<TextView>(R.id.group_title).setText(title)
            }
            row.findViewById<View>(R.id.group_line).visibility = View.GONE
            row.setOnClickListener({ showGroup(rowId) })
        }
        showGroup(null)
    }

    // Shows the page of the group of the row [rowId] (null: the list), with its title in the header, from the top.
    private fun showGroup(rowId: Int?) {
        var shown: View? = null
        if (rowId != null) {
            shown = groups[rowId]
        }
        openGroup = shown
        if (shown == null) {
            list.visibility = View.VISIBLE
            header.show(null, context.getString(R.string.dev_title))
        } else {
            list.visibility = View.GONE
            var title = R.string.dev_title
            val named = titles[rowId]
            if (named != null) {
                title = named
            }
            header.show(context.getString(R.string.dev_title), context.getString(title))
        }
        for (page in groups.values) {
            if (page === shown) {
                page.visibility = View.VISIBLE
            } else {
                page.visibility = View.GONE
            }
        }
        scroll.scrollTo(0, 0)
        // The back gesture now belongs to the screen (a group is open) or to the app: the window is told.
        drawn()
    }

    /** Draws [state]: every section, then the question that waits. */
    override fun render(state: DevState) {
        last = state
        for (section in sections) {
            section.render(state)
        }
        renderQuestion(state.pending)
    }

    // The question waiting for yes or no ([pending]; null: none), as a dialog. It is made once for each question and
    // taken away when answered. Both questions replace the learner's data, so the yes is red.
    private fun renderQuestion(pending: Pending?) {
        if (pending == null) {
            closeDialog()
            return
        }
        // The question is already on the screen.
        if (dialog != null) {
            return
        }
        val message: String
        when (pending) {
            is Pending.LoadSample -> message = context.getString(R.string.dev_sample_confirm, pending.learner.name)
            Pending.Reset -> message = context.getString(R.string.dev_reset_confirm)
        }
        dialog = Dialogs.confirm(
            context,
            message,
            context.getString(R.string.action_yes),
            context.getString(R.string.action_no),
            {
                dialog = null
                actions.confirm()
            },
            {
                dialog = null
                actions.cancel()
            },
            true,
        )
    }

    // Takes the question away, if it is open.
    private fun closeDialog() {
        val open = dialog
        if (open != null) {
            open.dismiss()
        }
        dialog = null
    }

    // The open group is kept when another screen is pushed over this one (or the window is made again), so Back returns
    // to it, one level back. It is kept as the id of its row in the list.
    override fun saveVisual(saved: Bundle) {
        for (entry in groups.entries) {
            if (entry.value === openGroup) {
                saved.putInt(SAVED_DEV_GROUP, entry.key)
            }
        }
    }

    override fun restoreVisual(saved: Bundle) {
        val rowId = saved.getInt(SAVED_DEV_GROUP, 0)
        if (rowId != 0 && groups.containsKey(rowId)) {
            showGroup(rowId)
        }
    }

    /** The back gesture closes the attempt page first, then an open group, before the screen is left. */
    override fun canGoBack(): Boolean {
        val state = last
        if (state != null && state.detail != null) {
            return true
        }
        return openGroup != null
    }

    override fun onBack(): Boolean {
        val state = last
        if (state != null && state.detail != null) {
            actions.closeAttempt()
            return true
        }
        if (openGroup != null) {
            showGroup(null)
            return true
        }
        return false
    }

    /** The screen is hidden: the question's dialog goes. */
    override fun onHidden() {
        closeDialog()
    }
}

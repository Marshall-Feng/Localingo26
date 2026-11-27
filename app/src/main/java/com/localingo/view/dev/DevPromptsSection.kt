package com.localingo.view.dev

// DevPromptsSection.kt
//
// What this file does: it draws the prompts of Developer options: one row for each step, with its prompt file in use.
// A tap on a row chooses one of the step's variants when there are any; "Show" opens the system prompt as it is sent,
// in a dialog. The prompts are the team's text: nothing here edits one; it only reads them and chooses a variant the
// team wrote or approved.
//
// How it fits: DeveloperScreen makes it with the screen's view (its part is dev_prompts.xml) and calls render with
// every state; the choices go to the DevActions (showPrompt, closePrompt, choosePromptVariant).

import android.app.AlertDialog
import android.app.Dialog
import android.content.Context
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.localingo.R
import com.localingo.controller.dev.DevActions
import com.localingo.controller.dev.DevState
import com.localingo.controller.dev.PromptLine
import com.localingo.controller.dev.PromptPage
import com.localingo.view.ui.Dialogs
import com.localingo.view.ui.ItemRow
import com.localingo.view.ui.addRowWithLine

// The padding around the prompt's text in its dialog, in density-independent pixels (dp).
private const val PAGE_PADDING_DP: Int = 16

/** The prompts section, inside the screen's view [root]. */
class DevPromptsSection(root: View, context: Context, actions: DevActions) : DevSection(root, context, actions) {

    private val rows: LinearLayout = root.findViewById(R.id.dev_prompts)

    // The dialog that shows a prompt and the one that chooses a variant, while they are open, and the prompt page the
    // dialog shows.
    private var page: Dialog? = null
    private var chooser: Dialog? = null
    private var shownPage: PromptPage? = null

    /** Draws a row for each step's prompt of [state], and the prompt page when one is open. */
    override fun render(state: DevState) {
        rows.removeAllViews()
        for (line in state.prompts) {
            val row = ItemRow(context)
            row.show(
                context.getString(R.string.dev_prompt_row, line.step.key, line.file),
                context.getString(R.string.dev_prompt_show),
                { actions.showPrompt(line.step) },
                null,
                null,
            )
            if (line.variants.isNotEmpty()) {
                row.setOnTap(true, { choose(line) })
            }
            addRowWithLine(rows, row)
        }
        renderPage(state.promptPage)
    }

    // The variants of one step ([line]) as single-choice rows, the step's own file first.
    private fun choose(line: PromptLine) {
        val items = ArrayList<String>()
        items.add(context.getString(R.string.dev_prompt_own))
        items.addAll(line.variants)
        // The row of the one in use: the step's own file (0), or the variant's place in the list plus one.
        var checked = 0
        val variant = line.variant
        if (variant != null) {
            checked = line.variants.indexOf(variant) + 1
        }
        val open = chooser
        if (open != null) {
            open.dismiss()
        }
        chooser = Dialogs.choose(
            context,
            context.getString(R.string.dev_prompt_variants, line.step.key),
            items,
            checked,
            context.getString(R.string.action_cancel),
            { picked ->
                if (picked == 0) {
                    actions.choosePromptVariant(line.step, null)
                } else {
                    actions.choosePromptVariant(line.step, line.variants[picked - 1])
                }
            },
        )
    }

    // The prompt page [prompt] (null: none) as a dialog with the system prompt in a scroll view. A redraw with the
    // same page keeps the dialog; closing it tells the presenter.
    private fun renderPage(prompt: PromptPage?) {
        if (prompt == shownPage) {
            return
        }
        shownPage = prompt
        val open = page
        if (open != null) {
            open.dismiss()
        }
        page = null
        if (prompt == null) {
            return
        }
        // The prompt as text that can be selected and copied.
        val text = TextView(context)
        text.text = prompt.system
        text.setTextIsSelectable(true)
        val padding = (PAGE_PADDING_DP * context.resources.displayMetrics.density).toInt()
        text.setPadding(padding, padding, padding, padding)
        val scroll = ScrollView(context)
        scroll.addView(text)
        val builder = AlertDialog.Builder(context)
        builder.setTitle(context.getString(R.string.dev_prompt_page_title, prompt.step.key, prompt.file))
        builder.setView(scroll)
        builder.setPositiveButton(R.string.dev_prompt_close, { _, _ -> actions.closePrompt() })
        builder.setOnCancelListener({ actions.closePrompt() })
        page = builder.show()
    }
}

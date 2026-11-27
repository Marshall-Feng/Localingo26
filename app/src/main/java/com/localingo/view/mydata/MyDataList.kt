package com.localingo.view.mydata

// MyDataList.kt
//
// What this file does: it draws the list of what is saved, in My data: a white card for each item (its words, what it
// was used for, "See why" and a delete button) and, under the item, the "See why" panel when it is open: what came
// from a check-in or a note, or where a phrase came from, with "Fix" for a phrase. It decides nothing: every tap goes
// to the presenter.
//
// How it fits: MyDataScreen makes one and calls render with every state. A card is row_mydata_item.xml (an ItemRow
// inside), the panel row_mydata_why.xml, and each line of the panel row_day_line.xml (Today's line layout). The words
// of an item come from MyDataTexts.kt.

import android.content.Context
import android.graphics.Typeface
import android.view.LayoutInflater
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import com.localingo.R
import com.localingo.controller.mydata.DataItem
import com.localingo.controller.mydata.DataKind
import com.localingo.controller.mydata.MyDataActions
import com.localingo.controller.mydata.MyDataState
import com.localingo.controller.mydata.WhyOpen
import com.localingo.view.ui.Dialogs
import com.localingo.view.ui.ItemRow

/**
 * The list of saved items inside the screen's view [root], in the window [context], calling [actions].
 */
class MyDataList(root: View, private val context: Context, private val actions: MyDataActions) {

    private val list: LinearLayout = root.findViewById(R.id.mydata_list)
    private val empty: View = root.findViewById(R.id.mydata_empty)

    /**
     * Draws the list again from [state]: one row for each item in the list's card, with a thin line between two rows,
     * and the open "See why" panel under its item.
     */
    fun render(state: MyDataState) {
        list.removeAllViews()
        if (state.items.isEmpty()) {
            empty.visibility = View.VISIBLE
            list.visibility = View.GONE
        } else {
            empty.visibility = View.GONE
            list.visibility = View.VISIBLE
        }
        for (item in state.items) {
            if (list.childCount > 0) {
                list.addView(LayoutInflater.from(context).inflate(R.layout.row_divider, list, false))
            }
            val card = LayoutInflater.from(context).inflate(R.layout.row_mydata_item, list, false)
            // The code of the item's language ("ES") follows its words when the learner learns more than one
            // language.
            var text = itemText(context, item)
            if (item.language.isNotEmpty()) {
                text = context.getString(R.string.mydata_item_in_language, text, item.language)
            }
            val row = card.findViewById<ItemRow>(R.id.mydata_item)
            row.show(
                text,
                context.getString(R.string.mydata_see_why),
                { actions.seeWhy(item.key) },
                usedForText(context, item.usedFor),
                { actions.askDelete(item.key) },
            )
            val why = state.why
            if (why != null && why.item.key == item.key) {
                card.findViewById<LinearLayout>(R.id.mydata_why).addView(whyPanel(why))
            }
            list.addView(card)
        }
    }

    // The "See why" panel of [why]: for a check-in or a note, its phrases and what it added to the profile; for a
    // phrase, where it came from (with "Fix", except for a reported phrase); for the rest, one line.
    private fun whyPanel(why: WhyOpen): View {
        val panel = LayoutInflater.from(context).inflate(R.layout.row_mydata_why, null)
        val lines = panel.findViewById<LinearLayout>(R.id.why_lines)
        val kind = why.item.kind
        if (kind == DataKind.CHECK_IN || kind == DataKind.NOTE) {
            if (why.phrases.isNotEmpty()) {
                addLine(lines, context.getString(R.string.mydata_why_phrases), true)
                for (phrase in why.phrases) {
                    addLine(lines, phrase, false)
                }
            }
            addLine(lines, context.getString(R.string.mydata_why_added), true)
            if (why.additions.isEmpty()) {
                addLine(lines, context.getString(R.string.mydata_why_added_none), false)
            }
            for (addition in why.additions) {
                // The words of the profile list ("mydata_path_daily_life_recurring_places"), looked up by a built
                // name; a path without words shows as its own name.
                val name = "mydata_path_" + addition.path.replace('.', '_')
                val id = context.resources.getIdentifier(name, "string", context.packageName)
                var where = addition.path
                if (id != 0) {
                    where = context.getString(id)
                }
                addLine(lines, context.getString(R.string.mydata_addition, where, addition.text), false)
            }
        } else if (kind == DataKind.PHRASE) {
            if (why.source.isNotEmpty()) {
                addLine(lines, context.getString(R.string.mydata_why_from, why.source), false)
            }
            val fix = panel.findViewById<View>(R.id.why_fix)
            fix.visibility = View.VISIBLE
            fix.setOnClickListener({ fixPhrase(why.item) })
        } else if (kind == DataKind.REPORTED_PHRASE) {
            // A reported phrase has no "Fix" (the learner said it is wrong), only where it came from.
            if (why.source.isNotEmpty()) {
                addLine(lines, context.getString(R.string.mydata_why_from, why.source), false)
            }
        } else if (kind == DataKind.MODEL_FILE) {
            addLine(lines, context.getString(R.string.mydata_why_model), false)
        } else if (kind == DataKind.RATING) {
            addLine(lines, context.getString(R.string.mydata_why_rating), false)
        } else {
            addLine(lines, context.getString(R.string.mydata_why_you), false)
        }
        panel.findViewById<View>(R.id.why_hide).setOnClickListener({ actions.closeWhy() })
        return panel
    }

    // Adds one line of [text] to [lines]; a [heading] is bold. The line's layout is one TextView, so the cast ("as")
    // cannot fail.
    private fun addLine(lines: LinearLayout, text: String, heading: Boolean) {
        val line = LayoutInflater.from(context).inflate(R.layout.row_day_line, lines, false) as TextView
        line.text = text
        if (heading) {
            line.setTypeface(null, Typeface.BOLD)
        }
        lines.addView(line)
    }

    // "Fix": a text box that starts with the phrase of [item]; OK sends the new text.
    private fun fixPhrase(item: DataItem) {
        Dialogs.askText(
            context,
            context.getString(R.string.phrases_edit_title),
            item.text,
            context.getString(R.string.action_ok),
            context.getString(R.string.action_cancel),
            { text -> actions.fix(item.key, text) },
        )
    }
}

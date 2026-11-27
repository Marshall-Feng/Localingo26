package com.localingo.view.phrases

// NewPhrasesScreen.kt
//
// What this file does: it draws the new phrases of a check-in (Figma "Interface 1.3.7 Phrases"): a card for each
// phrase that waits, with the phrase, what it means, the culture tip and the likely reply, "Hear it" and a "More" menu
// with the other version, Edit, Skip and Report. "Why these phrases?" opens what the learner wrote and wanted to say,
// and "Start practice" keeps every phrase that waits and opens the practice (the learner keeps phrases by practicing
// them). With nothing waiting it says so and offers the way back to Today. It decides nothing.
//
// How it fits: the app's screen factory makes one for the route "phrases:<id>" and connects it to the
// NewPhrasesPresenter. Its layout is phrases_screen.xml; a card is row_phrase_card.xml. The header is the check-in
// flow's (StepHeader.kt).

import android.content.Context
import android.view.LayoutInflater
import android.view.MenuItem
import android.view.View
import android.widget.Button
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.TextView
import com.localingo.view.core.ScreenHints
import com.localingo.R
import com.localingo.controller.phrases.NewPhrasesActions
import com.localingo.controller.phrases.NewPhrasesState
import com.localingo.model.app.PhraseItem
import com.localingo.model.app.PhraseStatus
import com.localingo.view.core.Screen
import com.localingo.view.ui.AppHeader
import com.localingo.view.ui.Dialogs
import com.localingo.view.ui.ownText
import com.localingo.view.ui.ownTextInside
import com.localingo.view.ui.targetText
import com.localingo.view.ui.targetTextInside
import com.localingo.view.ui.appText

// The ids of the items of a card's "More" menu.
private const val MORE_VERSION: Int = 1
private const val MORE_EDIT: Int = 2
private const val MORE_SKIP: Int = 3
private const val MORE_REPORT: Int = 4

/** The New phrases screen of the window [context], calling [actions]. */
class NewPhrasesScreen(context: Context, private val actions: NewPhrasesActions) : Screen<NewPhrasesState>(context) {

    override val root: View = View.inflate(context, R.layout.phrases_screen, null)

    // 1. Find the views.
    private val header: AppHeader = root.findViewById(R.id.phrases_header)
    private val hint: View = root.findViewById(R.id.phrases_hint)
    private val none: View = root.findViewById(R.id.phrases_none)
    private val list: LinearLayout = root.findViewById(R.id.phrases_list)
    private val whyPanel: View = root.findViewById(R.id.phrases_why_panel)
    private val start: Button = root.findViewById(R.id.phrases_start)
    private val keptLine: View = root.findViewById(R.id.phrases_kept_line)
    private val today: Button = root.findViewById(R.id.phrases_today)

    init {
        // 2. Connect the clicks.
        root.findViewById<View>(R.id.phrases_why_button).setOnClickListener({ actions.why() })
        start.setOnClickListener({ actions.keepAllAndPractice() })
        today.setOnClickListener({ actions.leave() })
    }

    // Gallito's hints on this screen's main keys.
    private val hints: ScreenHints = ScreenHints(root, listOf(
            Pair(root.findViewById(R.id.phrases_start), "phrases.start"),
        ))

    /** 3. Draws [state]. */
    override fun render(state: NewPhrasesState) {
        // The hint names "Hear it", drawn as a mention while the keyword colors are on.
        root.findViewById<TextView>(R.id.phrases_hint).text = appText(context, R.string.phrases_hint)
        hints.refresh()
        val waiting = ArrayList<PhraseItem>()
        for (item in state.items) {
            if (item.status == PhraseStatus.NEW) {
                waiting.add(item)
            }
        }
        // The conversation's title over "Your phrases", with no bar of steps (the chosen design).
        header.show(state.sourceLabel, context.getString(R.string.phrases_your))
        val nothing = waiting.isEmpty()
        // The hint "Tap Hear it to listen ..." shows only where there is a "Hear it" to tap: the language has a voice
        // tag and the phone has (or is getting ready) an offline voice for it.
        val hearShown = state.voiceTag != null && (state.voiceAvailable || state.voiceStarting)
        showIf(hint, !nothing && hearShown)
        showIf(none, nothing)
        showIf(start, !nothing)
        // "Start practice" keeps the phrases: the line over it says where they go.
        showIf(keptLine, !nothing)
        showIf(today, nothing)
        list.removeAllViews()
        for (item in waiting) {
            list.addView(card(item, state))
        }
        val why = state.why
        showIf(whyPanel, why != null)
        if (why != null) {
            root.findViewById<TextView>(R.id.phrases_why_wrote).text = why.learnerText
            root.findViewById<TextView>(R.id.phrases_why_wanted).text = why.intendedMessage
        }
    }

    // One card for [item] (row_phrase_card.xml), with "Hear it" as [state] allows.
    private fun card(item: PhraseItem, state: NewPhrasesState): View {
        val row = LayoutInflater.from(context).inflate(R.layout.row_phrase_card, list, false)
        // The keyword colors: a kept phrase inside this one, the learned words in its meaning and tip, and this talk's
        // phrases in the likely reply.
        row.findViewById<TextView>(R.id.phrase_target).text = targetText(context, item.text, state.highlights, true)

        val meaning = row.findViewById<TextView>(R.id.phrase_meaning)
        meaning.text = ownText(context, item.meaning, state.highlights)
        showIf(meaning, item.meaning.isNotEmpty())

        val reply = row.findViewById<TextView>(R.id.phrase_reply)
        reply.text = targetTextInside(context, context.getString(R.string.phrases_reply, item.likelyReply),
            item.likelyReply, state.highlights)
        showIf(reply, item.likelyReply.isNotEmpty())

        val tip = row.findViewById<TextView>(R.id.phrase_tip)
        tip.text = ownTextInside(context, context.getString(R.string.ui_phrase_tip, item.cultureTip), item.cultureTip,
            state.highlights)
        showIf(tip, item.cultureTip.isNotEmpty())

        // "Hear it" is hidden for a language the phone has no name for; with no voice the button gives way to a line
        // that says so. While the voice is getting ready the button is off and says so.
        val noVoice = state.voiceTag != null && !state.voiceAvailable && !state.voiceStarting
        val hear = row.findViewById<Button>(R.id.phrase_hear)
        showIf(hear, state.voiceTag != null && !noVoice)
        hear.isEnabled = state.voiceAvailable
        if (state.voiceAvailable) {
            hear.setText(R.string.phrases_hear)
        } else {
            hear.setText(R.string.phrases_hear_starting)
        }
        hear.setOnClickListener({ actions.hear(item.id) })
        showIf(row.findViewById(R.id.phrase_no_voice), noVoice)
        val more = row.findViewById<ImageButton>(R.id.phrase_more)
        more.setOnClickListener({ showMore(more, item) })
        return row
    }

    // The menu of the card of [item], under [anchor]: the other version (when the phrase has one), Edit, Skip and
    // Report.
    private fun showMore(anchor: View, item: PhraseItem) {
        val menu = PopupMenu(context, anchor)
        // The first version that is not the chosen one, or -1 when the phrase has one version only.
        var other = -1
        for (index in item.versions.indices) {
            if (index != item.chosen) {
                other = index
                break
            }
        }
        if (other >= 0) {
            if (item.versions[other].level == "fuller") {
                menu.menu.add(0, MORE_VERSION, 0, R.string.phrases_use_fuller)
            } else {
                menu.menu.add(0, MORE_VERSION, 0, R.string.phrases_use_simple)
            }
        }
        menu.menu.add(0, MORE_EDIT, 1, R.string.phrases_edit)
        menu.menu.add(0, MORE_SKIP, 2, R.string.phrases_skip_phrase)
        menu.menu.add(0, MORE_REPORT, 3, R.string.phrases_report)
        val otherVersion = other
        menu.setOnMenuItemClickListener({ chosen -> menuTapped(chosen, item, otherVersion) })
        menu.show()
    }

    // The learner tapped [chosen] in the menu of [item] ([other] is the position of its other version). Gives back
    // true: the tap is handled.
    private fun menuTapped(chosen: MenuItem, item: PhraseItem, other: Int): Boolean {
        if (chosen.itemId == MORE_VERSION) {
            actions.choose(item.id, item.versions[other].level)
        } else if (chosen.itemId == MORE_EDIT) {
            Dialogs.askText(
                context,
                context.getString(R.string.phrases_edit_title),
                item.text,
                context.getString(R.string.action_ok),
                context.getString(R.string.action_cancel),
                { text -> actions.edit(item.id, text) },
            )
        } else if (chosen.itemId == MORE_SKIP) {
            actions.skip(item.id)
        } else {
            // The reason is optional: a blank one is no reason.
            Dialogs.askText(
                context,
                context.getString(R.string.phrases_report_title),
                "",
                context.getString(R.string.phrases_report_send),
                context.getString(R.string.action_cancel),
                { text -> report(item, text) },
            )
        }
        return true
    }

    // Reports [item] with the reason [text] (blank: none).
    private fun report(item: PhraseItem, text: String) {
        if (text.isBlank()) {
            actions.report(item.id, null)
        } else {
            actions.report(item.id, text)
        }
    }

    // Shows [view] when [shown] is true, else hides it.
    private fun showIf(view: View, shown: Boolean) {
        if (shown) {
            view.visibility = View.VISIBLE
        } else {
            view.visibility = View.GONE
        }
    }

    // Gallito's hints go when the screen is hidden.
    override fun onHidden() {
        hints.stop()
    }
}

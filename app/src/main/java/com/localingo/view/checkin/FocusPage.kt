package com.localingo.view.checkin

// FocusPage.kt
//
// What this file does: it draws the page where the learner confirms what the first step understood, "Did I get it
// right?" (Figma "Interface 1.3.5 Choose focus", made clearer; the chosen design D-2 a: one situation). Gallito asks
// in one line; the safety note comes first, calmly; a line says what changed after the learner's note; the card has
// three labeled rows (where, what the learner wants to say, what makes it hard) and the guesses as plain lines (not
// buttons: "Not quite" offers each guess as a quick reason, so there is one way to say no). The buttons are pinned: "Yes, write my practice talk"
// (the learner's yes) and "Not quite". The versions turned down are folded under the card. It decides nothing.
//
// How it fits: CheckInScreen makes one and shows it while the situation waits (InputBar.Confirm or InputBar.Reason
// for the understanding step). Its layout is checkin_focus.xml, with a ReasonPanel and a TurnedDown list.

import android.content.Context
import android.view.View
import android.widget.TextView
import com.localingo.R
import com.localingo.ai.framework.ContextIssue
import com.localingo.controller.checkin.CardStatus
import com.localingo.controller.checkin.CheckInActions
import com.localingo.controller.checkin.CheckInState
import com.localingo.controller.checkin.ChatItem
import com.localingo.controller.checkin.InputBar
import com.localingo.view.ui.AppHeader
import com.localingo.view.ui.GallitoMood
import com.localingo.view.ui.GallitoView
import com.localingo.view.ui.ownText
import com.localingo.view.ui.ownTextInside

// How many of the quick reasons fit any situation ("I meant something else", "Wrong place or person"): they come
// first in the sheet "Not quite" and always stay in view.
private const val GENERAL_REASONS: Int = 2

/** The focus page, with the words of [context], calling [actions]. */
class FocusPage(private val context: Context, private val actions: CheckInActions) {

    /** The page's view tree. */
    val root: View = View.inflate(context, R.layout.checkin_focus, null)

    // 1. Find the views. Gallito's line and the safety note are small included layouts with their own ids.
    private val header: AppHeader = root.findViewById(R.id.focus_header)
    private val says: View = root.findViewById(R.id.focus_says)
    private val gallito: GallitoView = says.findViewById(R.id.says_gallito)
    private val saysText: TextView = says.findViewById(R.id.says_text)
    private val note: View = root.findViewById(R.id.focus_note)
    private val noteText: TextView = note.findViewById(R.id.safety_note_text)
    private val changed: TextView = root.findViewById(R.id.focus_changed)
    private val where: TextView = root.findViewById(R.id.focus_context)
    private val wanted: TextView = root.findViewById(R.id.focus_wanted)
    private val hard: TextView = root.findViewById(R.id.focus_hard)
    private val guessesPart: View = root.findViewById(R.id.focus_guesses_part)
    private val guesses: TextView = root.findViewById(R.id.focus_guesses)
    private val earlier: TurnedDown = TurnedDown(context, root.findViewById(R.id.focus_earlier))
    private val buttons: View = root.findViewById(R.id.focus_buttons)
    private val reason: ReasonPanel = root.findViewById(R.id.focus_reason)
    private val content: View = root.findViewById(R.id.focus_scroll)

    init {
        // 2. Connect the clicks.
        root.findViewById<View>(R.id.focus_build).setOnClickListener({ actions.approve() })
        root.findViewById<View>(R.id.focus_not_quite).setOnClickListener({ actions.notQuite() })
        reason.onSend = { text -> actions.sendReason(text) }
        reason.onAgain = { actions.justTryAgain() }
        reason.onCancel = { actions.cancelReason() }
        reason.onTyped = { text -> actions.keepReasonTyped(text) }
    }

    /** 3. Draws [state]: the situation that waits (the newest card of the first step that is not rejected). */
    fun show(state: CheckInState) {
        showStep(header, context, context.getString(R.string.checkin_title_focus), FlowStep.FOCUS, null)
        // The card that waits, and the ones turned down before it (oldest first).
        var card: ChatItem.Situation? = null
        val rejected = ArrayList<ChatItem.Situation>()
        for (item in state.chat) {
            if (item is ChatItem.Situation) {
                if (item.status == CardStatus.REJECTED) {
                    rejected.add(item)
                } else {
                    card = item
                }
            }
        }
        if (card == null) {
            return
        }
        val result = card.result

        if (rejected.isNotEmpty()) {
            saysText.setText(R.string.checkin_focus_says_again)
        } else {
            saysText.setText(R.string.checkin_focus_says)
        }
        showIf(note, result.safetyNote.isNotBlank())
        noteText.text = result.safetyNote

        // What the learner said the last time they turned a version down, when they said something.
        var lastNote: String? = null
        if (rejected.isNotEmpty()) {
            val reasonGiven = rejected[rejected.size - 1].reason
            if (reasonGiven != null && reasonGiven.isNotBlank()) {
                lastNote = reasonGiven
            }
        }
        showIf(changed, lastNote != null)
        if (lastNote == null) {
            changed.text = null
        } else {
            changed.text = context.getString(R.string.checkin_changed, lastNote)
        }

        // The keyword colors: the words of the language being learned inside what Gallito understood.
        where.text = ownText(context, result.context, state.highlights)
        wanted.text = ownTextInside(context, context.getString(R.string.practice_quoted, result.intendedMessage),
            result.intendedMessage, state.highlights)
        hard.text = ownText(context, result.issue, state.highlights)
        showIf(guessesPart, result.assumptions.isNotEmpty())
        // One guess a line, each after a dash.
        val lines = StringBuilder()
        for (assumption in result.assumptions) {
            if (lines.isNotEmpty()) {
                lines.append("\n")
            }
            lines.append("- ")
            lines.append(assumption)
        }
        guesses.text = ownText(context, lines.toString(), state.highlights)

        val turnedDown = ArrayList<TurnedDownItem>()
        for (item in rejected) {
            turnedDown.add(TurnedDownItem(item.result.intendedMessage, item.reason))
        }
        earlier.show(turnedDown)

        // While the learner is asked what is different, the sheet takes the place of the buttons and the page is the
        // sheet alone: what Gallito understood is out of view, so the card measures only the sheet (on a short card
        // nothing above it would be seen anyway). The two reasons that fit any situation always stay in view; the
        // guesses are left out on a short card.
        val asking = state.bar is InputBar.Reason
        showIf(buttons, !asking)
        showIf(content, !asking)
        reason.setOpen(asking, reasons(result), null, GENERAL_REASONS)
        reason.showDraft(state.reasonDraft)
        // A card with a safety note is calm: Gallito stays at rest.
        gallito.show(GallitoMood.IDLE)
    }

    // The quick reasons of the sheet for [result]: two that fit any situation (GENERAL_REASONS), then one for each
    // guess.
    private fun reasons(result: ContextIssue): List<String> {
        val reasons = ArrayList<String>()
        reasons.add(context.getString(R.string.checkin_quick_else))
        reasons.add(context.getString(R.string.checkin_quick_place))
        for (assumption in result.assumptions) {
            reasons.add(context.getString(R.string.checkin_quick_guess, assumption))
        }
        return reasons
    }

    // Shows [view] when [shown] is true, else hides it.
    private fun showIf(view: View, shown: Boolean) {
        if (shown) {
            view.visibility = View.VISIBLE
        } else {
            view.visibility = View.GONE
        }
    }
}

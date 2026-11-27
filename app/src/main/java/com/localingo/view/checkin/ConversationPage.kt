package com.localingo.view.checkin

// ConversationPage.kt
//
// What this file does: it draws the page where the learner confirms the practice conversation, "Your talk" (step 3 of
// 4). The conversation is shown as its title, who the learner talks to, where, every line as a bubble (the learner's
// pale on the right, the other person's gray on the left under their name), and what the learner will practice as tags, all in the learner's own language: it is translated only
// after the learner confirms it (a line in the pinned bar says so). The buttons stay in view: "Yes, let us practice
// this" (the learner's yes), "Not quite" (the reason sheet) and "Back to your focus". A safety note comes first,
// calmly; a line says what changed after the learner's note; the versions turned down are folded. It decides nothing.
//
// How it fits: CheckInScreen makes one and shows it while the conversation waits (InputBar.Confirm or InputBar.Reason
// for the conversation step). Its layout is checkin_conversation.xml; the bubbles are row_turn_speaker.xml,
// row_turn_learner.xml and row_turn_partner.xml.

import android.content.Context
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import com.localingo.R
import com.localingo.ai.framework.Conversation
import com.localingo.controller.checkin.CardStatus
import com.localingo.controller.checkin.CheckInActions
import com.localingo.controller.checkin.CheckInState
import com.localingo.controller.checkin.ChatItem
import com.localingo.controller.checkin.InputBar
import com.localingo.view.core.StageGeometry
import com.localingo.view.ui.AppHeader
import com.localingo.view.ui.ChipRow
import com.localingo.view.ui.LabelKind
import com.localingo.view.ui.PhraseLabel

/** The conversation page, with the words of [context], calling [actions]. */
class ConversationPage(private val context: Context, actions: CheckInActions) {

    /** The page's view tree. */
    val root: View = View.inflate(context, R.layout.checkin_conversation, null)

    // 1. Find the views. The safety note is a small included layout with its own ids.
    private val header: AppHeader = root.findViewById(R.id.conversation_header)
    private val note: View = root.findViewById(R.id.conversation_note)
    private val noteText: TextView = note.findViewById(R.id.safety_note_text)
    private val changed: TextView = root.findViewById(R.id.conversation_changed)
    private val title: TextView = root.findViewById(R.id.conversation_title)
    private val partner: TextView = root.findViewById(R.id.conversation_partner)
    private val setting: TextView = root.findViewById(R.id.conversation_setting)
    private val turns: LinearLayout = root.findViewById(R.id.conversation_turns)
    private val pointsPart: View = root.findViewById(R.id.conversation_points_part)
    private val points: ChipRow = root.findViewById(R.id.conversation_points)
    private val earlier: TurnedDown = TurnedDown(context, root.findViewById(R.id.conversation_earlier))
    private val buttons: View = root.findViewById(R.id.conversation_buttons)
    private val back: View = root.findViewById(R.id.conversation_back)
    private val reason: ReasonPanel = root.findViewById(R.id.conversation_reason)

    init {
        // 2. Connect the clicks.
        root.findViewById<View>(R.id.conversation_yes).setOnClickListener({ actions.approve() })
        root.findViewById<View>(R.id.conversation_no).setOnClickListener({ actions.notQuite() })
        back.setOnClickListener({ actions.back() })
        reason.onSend = { text -> actions.sendReason(text) }
        reason.onAgain = { actions.justTryAgain() }
        reason.onCancel = { actions.cancelReason() }
        reason.onTyped = { text -> actions.keepReasonTyped(text) }
    }

    /** 3. Draws [state]: the conversation that waits (the newest that is not rejected). */
    fun show(state: CheckInState) {
        showStep(header, context, context.getString(R.string.checkin_title_conversation), FlowStep.TALK, null)
        // The card that waits, and the ones turned down before it (oldest first).
        var card: ChatItem.ConversationCard? = null
        val rejected = ArrayList<ChatItem.ConversationCard>()
        for (item in state.chat) {
            if (item is ChatItem.ConversationCard) {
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

        showIf(note, result.safetyNote.isNotBlank())
        noteText.text = result.safetyNote
        // What the learner said the last time they turned a talk down, when they said something.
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

        title.text = result.title
        partner.text = context.getString(R.string.conversation_you_and, result.partnerRole)
        setting.text = result.setting
        showTurns(result)
        showIf(pointsPart, result.practicePoints.isNotEmpty())
        val tags = ArrayList<PhraseLabel>()
        for (point in result.practicePoints) {
            tags.add(PhraseLabel(LabelKind.FUNCTION, point))
        }
        points.showTags(tags)

        val turnedDown = ArrayList<TurnedDownItem>()
        for (item in rejected) {
            turnedDown.add(TurnedDownItem(item.result.title, item.reason))
        }
        earlier.show(turnedDown)

        // While the learner is asked what is different, the sheet takes the place of the buttons.
        val bar = state.bar
        val asking = bar is InputBar.Reason
        showIf(buttons, !asking)
        val quickReasons = ArrayList<String>()
        quickReasons.add(context.getString(R.string.checkin_quick_formal))
        quickReasons.add(context.getString(R.string.checkin_quick_casual))
        quickReasons.add(context.getString(R.string.checkin_quick_person))
        quickReasons.add(context.getString(R.string.checkin_quick_long))
        // On a short phone only the first two reasons ("Too formal", "Too casual") stay sure to be in view: the others
        // are left out when the card is too short for the whole sheet, and the learner writes them in the box. Taller phones keep all four.
        var kept = quickReasons.size
        if (StageGeometry.isShortPhone(context.resources)) {
            kept = 2
        }
        reason.setOpen(asking, quickReasons, null, kept)
        reason.showDraft(state.reasonDraft)
        // "Back to your focus" keeps its place when it is not offered, so the buttons do not move.
        if (bar is InputBar.Confirm && bar.canGoBack) {
            back.visibility = View.VISIBLE
        } else {
            back.visibility = View.INVISIBLE
        }
    }

    // Every line of [result] as a bubble: the learner's at the end, pale terracotta; the other person's at the start,
    // gray, under their name when the speaker changes (the chosen design). A screen reader hears who says
    // each line ("You...", "Gym receptionist...").
    private fun showTurns(result: Conversation) {
        turns.removeAllViews()
        val inflater = LayoutInflater.from(context)
        // The model writes the role in lower case ("gym receptionist"); as a name over a line it starts with a capital.
        val partnerName = withCapitalFirst(result.partnerRole)
        var lastSpeaker: String? = null
        for (turn in result.turns) {
            val mine = turn.speaker == "user"
            var named = false
            if (!mine && turn.speaker != lastSpeaker) {
                val name = inflater.inflate(R.layout.row_turn_speaker, turns, false)
                if (name is TextView) {
                    name.text = partnerName
                    name.gravity = Gravity.START
                }
                turns.addView(name)
                named = true
            }
            lastSpeaker = turn.speaker
            val layout: Int
            val speaker: String
            if (mine) {
                layout = R.layout.row_turn_learner
                speaker = context.getString(R.string.conversation_you)
            } else {
                layout = R.layout.row_turn_partner
                speaker = partnerName
            }
            val bubble = inflater.inflate(layout, turns, false)
            if (bubble is TextView) {
                bubble.text = turn.text
            }
            bubble.contentDescription = context.getString(R.string.conversation_line_spoken, speaker, turn.text)
            // A bubble under a name sits close to it (the row layouts keep a larger space between two lines).
            if (named) {
                val params = bubble.layoutParams
                if (params is ViewGroup.MarginLayoutParams) {
                    params.topMargin = context.resources.getDimensionPixelSize(R.dimen.gap_xs)
                }
            }
            turns.addView(bubble)
        }
    }

    // [text] with its first character in upper case ("" stays "").
    private fun withCapitalFirst(text: String): String {
        if (text.isEmpty()) {
            return text
        }
        return text.substring(0, 1).uppercase() + text.substring(1)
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

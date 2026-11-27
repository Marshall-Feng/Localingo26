package com.localingo.view.practice

// PracticeScreen.kt
//
// What this file does: it draws the practice with Gallito as a chat (Figma "Interface 1.3.8 and 1.3.9", made a chat
// as approved): the talk so far as bubbles, the other person's on the left and the learner's on the right,
// each answer with Gallito's soft tip under it (never "wrong"); the line the other person says now, beside Gallito,
// with its meaning, "Hear it" and "Rehearse it"; the line the learner is asked to say in a gray box; the answer box
// with Send, and the words heard when the learner rehearsed; the way to see the whole conversation; the microphone
// chip (on: the learner speaks and hears; off: quiet mode); and "Skip practice" at the top right. Nothing scrolls: the
// answer is pinned to the bottom of the card and the oldest lines fade out at the top. When the talk is over (or there is nothing to
// practice) the page at the end (PracticeDonePage) takes its place. It decides nothing.
//
// How it fits: the app's screen factory makes one for the route "practice:<id>" and connects it to the
// PracticePresenter. Its layout is practice_screen.xml (with practice_turn.xml inside); the voice part is
// PracticeVoice and the whole conversation ConversationDialog.kt.

import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ImageView
import android.widget.TextView
import com.localingo.view.core.ScreenHints
import com.localingo.R
import com.localingo.controller.core.Voice
import com.localingo.controller.practice.PracticeActions
import com.localingo.controller.practice.PracticeItem
import com.localingo.controller.practice.PracticeState
import com.localingo.controller.practice.TargetLine
import com.localingo.model.app.TipKind
import com.localingo.view.checkin.showHeaderAction
import com.localingo.view.core.Screen
import com.localingo.view.core.expressOnStage
import com.localingo.view.core.typingOnStage
import com.localingo.view.ui.AppHeader
import com.localingo.view.ui.ChipRow
import com.localingo.view.ui.GallitoExpression
import com.localingo.view.ui.GallitoMood
import com.localingo.view.ui.GallitoView
import com.localingo.view.ui.ownText
import com.localingo.view.ui.slantedText
import com.localingo.view.ui.targetText
import com.localingo.view.ui.targetTextInside
import com.localingo.view.ui.whenTextChanges

/** The practice screen of the window [context], calling [actions]. */
class PracticeScreen(context: Context, private val actions: PracticeActions) : Screen<PracticeState>(context) {

    // The page of a turn and the page at the end, one over the other; only one is visible at a time.
    private val turnPage: View = View.inflate(context, R.layout.practice_screen, null)
    private val done: PracticeDonePage = PracticeDonePage(context, actions)
    override val root: View = pagesFrame(context)

    // 1. Find the views.
    private val header: AppHeader = turnPage.findViewById(R.id.practice_header)
    private val gallito: GallitoView = turnPage.findViewById(R.id.practice_gallito)
    private val chat: LinearLayout = turnPage.findViewById(R.id.practice_chat)
    private val card: View = turnPage.findViewById(R.id.practice_card)
    private val asks: TextView = turnPage.findViewById(R.id.practice_asks)
    private val line: TextView = turnPage.findViewById(R.id.practice_line)
    private val pronunciation: TextView = turnPage.findViewById(R.id.practice_pronunciation)
    private val meaning: TextView = turnPage.findViewById(R.id.practice_meaning)
    private val hear: Button = turnPage.findViewById(R.id.practice_hear)
    private val noVoice: View = turnPage.findViewById(R.id.practice_no_voice)
    private val turn: View = turnPage.findViewById(R.id.practice_turn)
    private val say: TextView = turnPage.findViewById(R.id.practice_say)
    private val wanted: TextView = turnPage.findViewById(R.id.practice_wanted)
    private val chips: ChipRow = turnPage.findViewById(R.id.practice_chips)
    private val use: View = turnPage.findViewById(R.id.practice_use)
    private val box: EditText = turnPage.findViewById(R.id.practice_box)
    private val microphone: ImageView = turnPage.findViewById(R.id.practice_quiet)
    private val voice: PracticeVoice = PracticeVoice(turnPage, context, actions, { redrawLast() })

    // Purely visual memory: the serial of the draft last put in the box (-1: none yet), and the last state (for the
    // buttons and the conversation).
    private var draftSerial: Int = -1
    private var last: PracticeState? = null


    init {
        // 2. Connect the clicks.
        hear.setOnClickListener({ hearTapped() })
        turnPage.findViewById<View>(R.id.practice_send).setOnClickListener({ actions.send(box.text.toString()) })
        turnPage.findViewById<View>(R.id.practice_all).setOnClickListener({ showAllTapped() })
        microphone.setOnClickListener({ microphoneTapped() })
        // Gallito takes notes on a tiny pad while the learner types an answer.
        typingOnStage(box)
        // The words as they are typed are handed to the presenter, which keeps them in memory (the question asked
        // before the task is ended knows of them).
        whenTextChanges(box, { words -> actions.keepTyped(words) })
    }

    // The frame that holds the two pages, each filling it.
    private fun pagesFrame(context: Context): View {
        val frame = FrameLayout(context)
        frame.addView(turnPage, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        frame.addView(done.root, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        return frame
    }

    // Draws the last state again (the voice part asks for it).
    private fun redrawLast() {
        val state = last
        if (state != null) {
            render(state)
        }
    }

    // "Hear it" reads the other person's line, or the line to say when the learner starts.
    private fun hearTapped() {
        val state = last
        if (state == null) {
            return
        }
        var heardLine: TargetLine? = null
        val partner = currentLine(state)
        val yourTurn = state.turn
        if (partner != null) {
            heardLine = partner.line
        } else if (yourTurn != null) {
            heardLine = yourTurn.line
        }
        if (heardLine != null) {
            actions.hear(heardLine.target)
        }
    }

    // "Show the whole conversation".
    private fun showAllTapped() {
        val state = last
        if (state != null) {
            showConversation(context, state.chat, state.highlights)
        }
    }

    // The learner's line just before the newest line of the other person in [state] (null when there is none).
    private fun learnerBefore(state: PracticeState): PracticeItem.Learner? {
        val chat = state.chat
        var newestPartner = -1
        for (index in chat.indices) {
            if (chat[index] is PracticeItem.Partner) {
                newestPartner = index
            }
        }
        val before = newestPartner - 1
        if (before < 0) {
            return null
        }
        val item = chat[before]
        if (item is PracticeItem.Learner) {
            return item
        }
        return null
    }

    // The line of the other person that the learner answers now: the newest of the chat of [state] (null: none yet).
    private fun currentLine(state: PracticeState): PracticeItem.Partner? {
        var newest: PracticeItem.Partner? = null
        for (item in state.chat) {
            if (item is PracticeItem.Partner) {
                newest = item
            }
        }
        return newest
    }

    // Gallito's hints on this screen's main keys.
    private val hints: ScreenHints = ScreenHints(root, listOf(
            Pair(root.findViewById(R.id.practice_send), "practice.answer"),
            Pair(done.root.findViewById(R.id.done_today), "practice.done"),
        ))

    /** 3. Draws [state]. */
    override fun render(state: PracticeState) {
        hints.refresh()
        last = state
        val end = state.over || state.missing
        showIf(turnPage, !end)
        showIf(done.root, end)
        // A talk that goes on lets its next ending celebrate again.
        if (!state.over) {
            done.reset()
        }
        if (end) {
            done.show(state)
            return
        }
        // The conversation's title over "Practice with Gallito", with no bar of steps (the chosen design).
        header.show(state.title, context.getString(R.string.practice_page_title))
        showHeaderAction(header, context, context.getString(R.string.practice_skip), false, { actions.leave() })
        renderMicrophone(state.quietMode)
        val partner = currentLine(state)
        renderChat(state, partner)
        renderLine(state, partner)

        // The learner's turn: what to say, what they want to say, "Use it" (puts that line in the box), and the other
        // replies as chips (the line to say is not repeated as a chip).
        val yourTurn = state.turn
        showIf(turn, yourTurn != null)
        val otherReplies = ArrayList<String>()
        if (yourTurn != null) {
            say.text = targetTextInside(context, context.getString(R.string.practice_quoted, yourTurn.line.target),
                yourTurn.line.target, state.highlights)
            wanted.text = ownText(context, yourTurn.wanted, state.highlights)
            for (reply in yourTurn.replies) {
                if (reply.trim() != yourTurn.line.target.trim()) {
                    otherReplies.add(reply)
                }
            }
            val line = yourTurn.line.target
            use.setOnClickListener({ actions.useReply(line) })
            chips.showChips(otherReplies, null, { index -> actions.useReply(otherReplies[index]) })
        }
        showIf(chips, otherReplies.isNotEmpty())
        voice.render(state)

        // The text the presenter puts in the box is applied once for each draft. The very first draft is put only when
        // it has a text (the words typed before Settings), so an empty start leaves what Android restored.
        if (state.draft.serial != draftSerial) {
            if (draftSerial >= 0 || state.draft.text.isNotEmpty()) {
                box.setText(state.draft.text)
                box.setSelection(box.text.length)
            }
            draftSerial = state.draft.serial
        }
    }

    // The other person's line [partner] of [state] with its translation, "Hear it", and Gallito's mood: listening while
    // the mic is held, else at rest or reacting to the last tip.
    private fun renderLine(state: PracticeState, partner: PracticeItem.Partner?) {
        // The card of the other person's line is there once they have spoken; before that the gray box alone asks.
        showIf(card, partner != null)
        asks.text = context.getString(R.string.practice_asks, state.partnerRole)
        var pronunciationText: String? = null
        if (partner == null) {
            line.text = null
            meaning.text = null
        } else {
            // The keyword colors: this talk's phrases and the kept ones in the line, the learned words in its meaning.
            line.text = targetText(context, partner.line.target, state.highlights, false)
            meaning.text = ownText(context, partner.line.meaning, state.highlights)
            if (partner.line.pronunciation.isNotBlank()) {
                pronunciationText = context.getString(R.string.practice_pronunciation, partner.line.pronunciation)
            }
        }
        // The way to say the line is slanted (with the keyword colors on), so it never reads as its meaning.
        if (pronunciationText == null) {
            pronunciation.text = null
        } else {
            pronunciation.text = slantedText(pronunciationText, state.highlights)
        }
        showIf(pronunciation, pronunciationText != null && pronunciationText.isNotEmpty())

        // "Hear it" is hidden for a language the phone has no name for; with no voice a line says so. While the voice
        // is getting ready the button is off and says so.
        val noVoiceAtAll = state.voiceTag != null && !state.voiceAvailable && !state.voiceStarting
        showIf(hear, state.voiceTag != null && !noVoiceAtAll)
        hear.isEnabled = state.voiceAvailable
        if (state.voiceAvailable) {
            hear.setText(R.string.practice_hear)
        } else {
            hear.setText(R.string.practice_hear_starting)
        }
        showIf(noVoice, noVoiceAtAll)

        // Gallito reacts to the tip of the learner's last line: happy for the same words, cheering for close ones,
        // thinking about other words, at rest before any.
        var rest = GallitoMood.IDLE
        val before = learnerBefore(state)
        if (before != null) {
            val given = before.tip
            if (given == TipKind.SAME) {
                rest = GallitoMood.HAPPY
            } else if (given == TipKind.CLOSE) {
                rest = GallitoMood.CHEER
            } else if (given == TipKind.OTHER) {
                rest = GallitoMood.THINKING
            }
        }
        if (state.voice is Voice.Listening) {
            gallito.show(GallitoMood.LISTENING)
        } else {
            gallito.show(rest)
            // A tip that nudges (close words, other words) comes with a wink, once for each line of the learner.
            if (before != null && (before.tip == TipKind.CLOSE || before.tip == TipKind.OTHER)) {
                expressOnStage(gallito, GallitoExpression.WINK, before)
            }
        }
    }

    // The talk so far, as bubbles: every line of the chat of [state] except the one the learner answers now
    // ([partner], drawn in its own card). The other person's lines are gray on the left, the learner's pale on the
    // right, each with Gallito's soft tip under it. The newest lines stand at the bottom (NewestLinesColumn). With the
    // keyword colors on, these lines are already answered, so their words are quiet and the line said now stands out
    // (direction C); their marks keep their colors.
    private fun renderChat(state: PracticeState, partner: PracticeItem.Partner?) {
        chat.removeAllViews()
        val inflater = LayoutInflater.from(context)
        for (item in state.chat) {
            if (item === partner) {
                continue
            }
            if (item is PracticeItem.Partner) {
                val bubble = inflater.inflate(R.layout.row_turn_partner, chat, false) as TextView
                quietIfHighlighted(bubble, state)
                bubble.text = targetText(context, item.line.target, state.highlights, false)
                bubble.contentDescription =
                    context.getString(R.string.conversation_line_spoken, state.partnerRole, item.line.target)
                chat.addView(bubble)
            } else if (item is PracticeItem.Learner) {
                val bubble = inflater.inflate(R.layout.row_turn_learner, chat, false) as TextView
                quietIfHighlighted(bubble, state)
                bubble.text = targetText(context, item.text, state.highlights, false)
                bubble.contentDescription = context.getString(R.string.conversation_line_spoken,
                    context.getString(R.string.conversation_you), item.text)
                chat.addView(bubble)
                val words = tipWords(item)
                if (words != null) {
                    val tip = inflater.inflate(R.layout.row_practice_tip, chat, false) as TextView
                    tip.text = words
                    chat.addView(tip)
                }
            }
        }
    }

    // A bubble of a line already answered, in the quiet text color while the keyword colors are on ([state]).
    private fun quietIfHighlighted(bubble: TextView, state: PracticeState) {
        if (state.highlights != null) {
            bubble.setTextColor(context.getColor(R.color.text_soft))
        }
    }

    // The soft tip about the learner's line [line]: "That says it.", "Close. You could also say: ...". Never "wrong".
    // Null when there is no tip.
    private fun tipWords(line: PracticeItem.Learner): String? {
        val given = line.tip
        if (given == TipKind.SAME) {
            return context.getString(R.string.practice_tip_same)
        }
        if (given == TipKind.CLOSE) {
            return context.getString(R.string.practice_tip_close, line.expected.target)
        }
        if (given == TipKind.OTHER) {
            return context.getString(R.string.practice_tip_other, line.expected.target)
        }
        return null
    }

    // The microphone chip, the other way round from quiet mode ([quietMode]): while the microphone and sound are on it is
    // pressed in and shows the microphone; while they are off (quiet mode, the default) it shows the microphone with a
    // slash. A screen reader hears "Microphone and sound" and "on" or "off"; a long press shows what it does.
    private fun renderMicrophone(quietMode: Boolean) {
        val on = !quietMode
        microphone.isSelected = on
        if (on) {
            microphone.setImageResource(R.drawable.ic_mic_filled)
        } else {
            microphone.setImageResource(R.drawable.ic_mic_off)
        }
        microphone.stateDescription = context.getString(onOffWords(on))
        microphone.tooltipText = context.getString(R.string.practice_voice_description)
    }

    // A tap on the microphone chip turns quiet mode the other way.
    private fun microphoneTapped() {
        val state = last
        if (state != null) {
            actions.setQuietMode(!state.quietMode)
        }
    }

    // The words "On" or "Off" for [on].
    private fun onOffWords(on: Boolean): Int {
        if (on) {
            return R.string.practice_quiet_on
        }
        return R.string.practice_quiet_off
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

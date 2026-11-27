package com.localingo.view.checkin

// AskPage.kt
//
// What this file does: it draws the first page of the check-in (Figma "Interface 1.3.1 to 1.3.4"): Gallito's question
// with an example sentence, the microphone, the chip "Type instead" and the quiet button "Skip for today".
// The box and the sentence starters take their places when the state asks for them.
// Without a model that can run the first step, a card that opens the setup takes the place of the box and the mic. The
// text being typed lives in the box and survives every redraw, because the page is made once. It decides nothing.
//
// How it fits: CheckInScreen makes one and shows it while the state asks the question or the win. Its layout is
// checkin_ask.xml; the microphone is AskVoice.

import android.content.Context
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.TextView
import com.localingo.R
import com.localingo.controller.checkin.CheckInActions
import com.localingo.controller.checkin.CheckInState
import com.localingo.controller.checkin.GallitoLine
import com.localingo.controller.checkin.InputBar
import com.localingo.controller.core.CheckInMode
import com.localingo.controller.core.Voice
import com.localingo.view.core.expressOnStage
import com.localingo.view.core.typingOnStage
import com.localingo.view.ui.AppHeader
import com.localingo.view.ui.ChipRow
import com.localingo.view.ui.GallitoExpression
import com.localingo.view.ui.GallitoMood
import com.localingo.view.ui.GallitoView
import com.localingo.view.ui.whenTextChanges
import com.localingo.view.core.ownLanguageContext

/** The question page, with the words of [context], calling [actions]; [mode] is how the check-in was opened. */
class AskPage(private val context: Context, private val actions: CheckInActions, private val mode: CheckInMode) {

    /** The page's view tree. */
    val root: View = View.inflate(context, R.layout.checkin_ask, null)

    // 1. Find the views.
    private val header: AppHeader = root.findViewById(R.id.ask_header)

    /**
     * True while the page offers "Skip for today" (the learner may type). CheckInScreen shows it at the top right of the
     * header, where "Start over" is on the later pages.
     */
    var skipOffered: Boolean = false
        private set
    private val gallito: GallitoView = root.findViewById(R.id.ask_gallito)
    private val bubble: TextView = root.findViewById(R.id.ask_bubble)
    private val question: TextView = root.findViewById(R.id.ask_question)
    private val exampleBox: View = root.findViewById(R.id.ask_example_box)
    private val example: TextView = root.findViewById(R.id.ask_example)
    private val demoNote: View = root.findViewById(R.id.ask_demo_note)
    private val chips: ChipRow = root.findViewById(R.id.ask_chips)
    private val typing: View = root.findViewById(R.id.ask_typing)
    private val box: EditText = root.findViewById(R.id.ask_box)
    private val send: View = root.findViewById(R.id.ask_send)
    private val typeInstead: View = root.findViewById(R.id.ask_type)
    private val setup: View = root.findViewById(R.id.ask_setup)
    private val voice: AskVoice = AskVoice(root, context, actions)

    // Purely visual memory: the serial of the draft last put in the box (-1: none yet), whether the learner asked to
    // type or a recording ended without words, whether the keyboard was asked for, and the bar drawn last (the send
    // button needs it).
    private var draftSerial: Int = -1
    private var typingAsked: Boolean = false
    private var keyboardAsked: Boolean = false
    private var bar: InputBar? = null

    init {
        // 2. Connect the clicks.
        typeInstead.setOnClickListener({ typeInsteadTapped() })
        send.setOnClickListener({ sendTapped() })
        setup.findViewById<View>(R.id.setup_card_button).setOnClickListener({ actions.openSetup() })
        // Gallito takes notes on a tiny pad while the learner types here.
        typingOnStage(box)
        // The words as they are typed are handed to the presenter, which keeps them in memory (the question asked
        // before the task is ended knows of them).
        whenTextChanges(box, { words -> actions.keepTyped(words) })
    }

    // "Type instead": the box comes, in place of the button, with the keyboard.
    private fun typeInsteadTapped() {
        typingAsked = true
        typing.visibility = View.VISIBLE
        typeInstead.visibility = View.GONE
        focusBox()
    }

    // The send button sends a win while the box asks what worked, else the learner's words.
    private fun sendTapped() {
        if (bar is InputBar.Win) {
            actions.sendWin(box.text.toString())
        } else {
            actions.send(box.text.toString())
        }
    }

    /** 3. Draws [state]. */
    fun show(state: CheckInState) {
        val now = state.bar
        bar = now
        // Without a model that can run the first step, the setup card takes the place of the box and the mic.
        val blocked = state.needsSetup && now is InputBar.Typing
        showIf(setup, blocked)
        val isTyping = now is InputBar.Typing && !blocked
        val isWin = now is InputBar.Win

        val title: Int
        if (isWin) {
            title = R.string.checkin_title_win
        } else {
            title = R.string.checkin_title_ask
        }
        showStep(header, context, context.getString(title), FlowStep.TELL, null)

        // What the learner said before shows as a bubble, while the question is about something that follows it.
        val said = saidBefore(context, state.chat)
        bubble.text = said
        showIf(bubble, said != null && !isTyping)

        if (isWin) {
            question.text = context.getString(gallitoText(GallitoLine.WIN_ASK))
        } else {
            question.text = context.getString(gallitoText(GallitoLine.ASK))
        }

        // A recording that ended without words (nothing heard, the microphone refused, any problem) moves on like one
        // that heard words: the box opens, empty, for the learner to type into, and the calm line under the mic says
        // why (review: "even if nothing is recorded, it should still proceed to the next
        // stage"). Before, the page stayed on the big mic, as if the recording had not happened.
        if (state.voice is Voice.Failed) {
            typingAsked = true
        }
        if (blocked) {
            renderTyping(state, InputBar.None)
        } else {
            renderTyping(state, now)
        }
        voice.render(state, isTyping && state.voiceOffered)
        // "Skip for today" is offered while the learner may type; CheckInScreen puts it at the top right of the header.
        skipOffered = now is InputBar.Typing
        if (state.voice is Voice.Listening) {
            gallito.show(GallitoMood.LISTENING)
        } else {
            gallito.show(GallitoMood.IDLE)
            // He asks: a curious look, once for each question.
            expressOnStage(gallito, GallitoExpression.CURIOUS, question.text.toString())
        }
    }

    // The box, the example and the suggestions for the bar [now] of [state] (with the microphone offered, the box waits
    // behind "Type instead").
    private fun renderTyping(state: CheckInState, now: InputBar) {
        val isTyping = now is InputBar.Typing
        val showBox = now is InputBar.Win ||
            (isTyping && (!state.voiceOffered || typingAsked || state.draft.text.isNotEmpty()))
        showIf(typing, showBox)
        // The box's grey example matches the page's question: what worked, or what the learner wants to say (a talk
        // coming up or a moment they could not say).
        if (now is InputBar.Win) {
            box.setHint(R.string.checkin_win_hint)
        } else {
            box.setHint(R.string.checkin_box_hint)
        }
        showIf(typeInstead, isTyping && state.voiceOffered && !showBox)

        // The text the presenter puts in the box (a suggestion, "Change what I said") is applied once for each draft.
        // The very first draft is put only when it has a text, so an empty start leaves what Android restored.
        if (state.draft.serial != draftSerial) {
            if (draftSerial >= 0 || state.draft.text.isNotEmpty()) {
                box.setText(state.draft.text)
                box.setSelection(box.text.length)
            }
            draftSerial = state.draft.serial
        }

        // The example: the Demo's sentence in a debug build with the Demo (a tap puts it in the box, the one sentence
        // the Demo answers for real), else a sentence in the app's words that shows what an answer looks like (only
        // an example: it is not a button): for a check-in, the missed moment's or the coming talk's, as the state
        // chose for this opening. Sentence starters are chips under it.
        var sample: String? = null
        val starters = ArrayList<String>()
        var demoExample: String? = null
        if (now is InputBar.Typing) {
            demoExample = now.demoExample
            starters.addAll(startersFor(now.starterPlace, now.ownLanguage))
            if (demoExample != null) {
                sample = demoExample
            } else if (now.missedExample) {
                sample = context.getString(R.string.checkin_example_missed_sentence)
            } else {
                sample = context.getString(R.string.checkin_example_sentence)
            }
        }
        showIf(exampleBox, sample != null)
        example.text = sample
        val shownDemo = demoExample
        if (shownDemo != null) {
            exampleBox.setOnClickListener({ actions.useSuggestion(shownDemo) })
        } else {
            exampleBox.setOnClickListener(null)
            exampleBox.isClickable = false
        }
        showIf(demoNote, demoExample != null)
        // A starter's chip reads "I want to say..."; a tap starts the sentence in the box, and the learner goes on.
        val labels = ArrayList<String>()
        for (starter in starters) {
            labels.add(starter.trim() + "...")
        }
        showIf(chips, starters.isNotEmpty())
        chips.showChips(labels, null, { index -> actions.useSuggestion(starters[index]) })

        // A check-in opened by typing asks for the keyboard once, when the box first shows.
        if (showBox && !keyboardAsked && mode == CheckInMode.TYPE) {
            keyboardAsked = true
            focusBox()
        }
    }

    // The sentence starters for this page, each ending where the learner
    // goes on: "I want to say", "I couldn't say" and, with a place ([place], or none when null), "At the gym I wanted to ask". They become
    // the learner's words, so they are in the learner's own language, while the
    // box's hint and the example stay in the app's language (the app talking).
    private fun startersFor(place: String?, ownLanguage: String): List<String> {
        val words = ownLanguageContext(context, ownLanguage)
        val starters = ArrayList<String>()
        starters.add(words.getString(R.string.checkin_starter_say))
        starters.add(words.getString(R.string.checkin_starter_couldnt))
        if (place != null) {
            starters.add(words.getString(R.string.checkin_starter_place, place))
        }
        return starters
    }

    // Puts the cursor in the box and asks for the keyboard, after the box is laid out ("post" runs it then).
    private fun focusBox() {
        box.requestFocus()
        box.post({ showKeyboard() })
    }

    // Asks the phone to show the keyboard for the box.
    private fun showKeyboard() {
        val keyboard = context.getSystemService(InputMethodManager::class.java)
        if (keyboard != null) {
            keyboard.showSoftInput(box, 0)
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
}

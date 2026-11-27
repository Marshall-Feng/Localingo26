package com.localingo.view.checkin

// MessagePage.kt
//
// What this file does: it draws the page that says something and offers a way on (design 05): a step did not work or
// was stopped, "Nothing today" or a win was saved, or the phrases are being made in the background. A problem has a
// title in plain words, a line under it, the card "Kept" (what the run made so far) and the action that fits its kind:
// the setup for a missing setup, a refused key or an unknown model; Settings when "Use the internet" is off; a "Try
// again" that counts down while the free tier asks for a long pause, with "Use the model on the phone" beside it when
// that model can write; "Go on" after a stop. Gallito's mood says what
// happened: he is sad about his own trouble, cries when it failed again after "Try again", and is calm when the
// learner stopped the step, and while the free model is busy or out of reach (a pause or the network, not his
// trouble). When no model could write, the problem's ready content follows: a joke under "While we wait" and three
// phrases for the learner's situation; when the card is too short for the page, it turns pages
// instead of scrolling: the ready card from a page of its own (checkin_message.xml), one phrase per page; on a short
// phone the main key and the outlined one stand side by side to leave that room. It decides nothing.
//
// How it fits: CheckInScreen makes one and shows it for a problem, for the end of "Nothing today" or a win, and for
// anything else that is not one of the other pages. Its layout is checkin_message.xml; the problem's words and the
// card "Kept" come from ProblemParts.kt.

import android.content.Context
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import com.localingo.R
import com.localingo.ai.framework.ReadyContent
import com.localingo.ai.framework.ReadyPhrase
import com.localingo.ai.framework.StepId
import com.localingo.controller.checkin.CheckInActions
import com.localingo.controller.checkin.CheckInState
import com.localingo.controller.checkin.ChatItem
import com.localingo.controller.checkin.GallitoLine
import com.localingo.controller.checkin.InputBar
import com.localingo.controller.core.ScreenProblemKind
import com.localingo.view.core.StageGeometry
import com.localingo.view.ui.AppHeader
import com.localingo.view.ui.GallitoMood
import com.localingo.view.ui.GallitoView
import com.localingo.view.ui.appText

/** The message page, with the words of [context], calling [actions]. */
class MessagePage(private val context: Context, private val actions: CheckInActions) {

    /** The page's view tree. */
    val root: View = View.inflate(context, R.layout.checkin_message, null)

    // 1. Find the views.
    private val header: AppHeader = root.findViewById(R.id.message_header)
    private val gallito: GallitoView = root.findViewById(R.id.message_gallito)
    private val title: TextView = root.findViewById(R.id.message_title)
    private val text: TextView = root.findViewById(R.id.message_text)
    private val kept: View = root.findViewById(R.id.message_kept)
    private val keptRows: ViewGroup = root.findViewById(R.id.message_kept_rows)
    private val ready: ViewGroup = root.findViewById(R.id.message_ready)
    private val joke: TextView = root.findViewById(R.id.message_joke)
    private val jokeTitle: TextView = root.findViewById(R.id.message_joke_title)
    private val phrasesTitle: TextView = root.findViewById(R.id.message_phrases_title)
    private val keys: LinearLayout = root.findViewById(R.id.message_keys)
    private val main: Button = root.findViewById(R.id.message_main)
    private val second: Button = root.findViewById(R.id.message_second)
    private val quiet: Button = root.findViewById(R.id.message_quiet)

    // What the three buttons do now: the page sets them for the bar it shows.
    private var onMain: () -> Unit = {}
    private var onSecond: () -> Unit = {}
    private var onQuiet: () -> Unit = {}

    // The phrase rows shown in the ready card, after its title "Key phrases" (each a part of its own, so the card can
    // turn pages between them).
    private val phraseRows: MutableList<View> = ArrayList()

    // The countdown of "Try again" during a long rate limit.
    private val countdown: RetryCountdown = RetryCountdown(context, main)

    init {
        // 2. Connect the clicks.
        main.setOnClickListener({ onMain() })
        second.setOnClickListener({ onSecond() })
        quiet.setOnClickListener({ onQuiet() })

        // On a short phone the main key and the outlined one stand side by side, as tall as each other, so the page
        // above them keeps room for a page with its keys (a busy model's "Try again" countdown and "Use the model on
        // the phone"): their words may take two lines, never a smaller size. Alone, the main key takes the whole row.
        if (StageGeometry.isShortPhone(context.resources)) {
            keys.orientation = LinearLayout.HORIZONTAL
            standInRow(main, 0)
            standInRow(second, context.resources.getDimensionPixelSize(R.dimen.gap_s))
        }
    }

    // Makes [button] share the row of keys with the other key, [startGap] pixels after it, as tall as the row, with a
    // small padding at its sides so its words keep room on a half-width key.
    private fun standInRow(button: Button, startGap: Int) {
        val params = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f)
        params.marginStart = startGap
        button.layoutParams = params
        val side = context.resources.getDimensionPixelSize(R.dimen.gap_s)
        button.setPaddingRelative(side, button.paddingTop, side, button.paddingBottom)
    }

    /** 3. Draws [state]. */
    fun show(state: CheckInState) {
        stop()
        // Every button starts hidden and on; the bar decides which are shown.
        for (button in listOf(main, second, quiet)) {
            button.visibility = View.GONE
            button.isEnabled = true
        }
        val bar = state.bar
        if (bar is InputBar.Problem) {
            showProblem(state, bar)
            return
        }
        ready.visibility = View.GONE

        // "Nothing today" or a win was saved, or the phrases are being made in the background: Gallito's last words
        // and the way back to Today.
        var line: GallitoLine? = null
        for (index in state.chat.size - 1 downTo 0) {
            val item = state.chat[index]
            if (item is ChatItem.Gallito) {
                line = item.line
                break
            }
        }
        header.show(context.getString(R.string.checkin_caption), context.getString(R.string.checkin_title_finished))
        title.visibility = View.GONE
        kept.visibility = View.GONE
        if (line == null) {
            text.setText(gallitoText(GallitoLine.TRANSLATING))
        } else {
            text.setText(gallitoText(line))
        }
        setButton(main, R.string.checkin_back_today, { actions.leave() })
        if (line == GallitoLine.NOTHING_TODAY_OK) {
            gallito.show(GallitoMood.WAVE)
        } else if (line == GallitoLine.WIN_THANKS) {
            gallito.show(GallitoMood.JOY_TEARS)
        } else {
            gallito.show(GallitoMood.IDLE)
        }
    }

    // A step failed or was stopped ([bar] of [state]): what happened, what is kept, and the ways on.
    private fun showProblem(state: CheckInState, bar: InputBar.Problem) {
        val step = bar.step
        val kind = bar.problem.kind
        showProblemStep(header, context, step)
        title.visibility = View.VISIBLE
        title.setText(problemTitle(kind, bar.phrasesReady))
        text.text = appText(context, problemBody(kind, bar.internetOff, bar.phrasesReady))
        showKept(keptRows, keptLines(context, state.chat, bar.phrasesReady))
        if (keptRows.childCount == 0) {
            kept.visibility = View.GONE
        } else {
            kept.visibility = View.VISIBLE
        }
        showReady(bar.problem.ready)

        // The words of the button to the setup: for a refused key, a missing setup or an unknown model (0: none).
        var setupWords = 0
        if (kind == ScreenProblemKind.KEY_REJECTED) {
            setupWords = R.string.checkin_check_key
        } else if (kind == ScreenProblemKind.NOT_READY || kind == ScreenProblemKind.NOT_FOUND) {
            setupWords = R.string.checkin_open_setup
        }

        if (bar.phrasesReady) {
            // The profile could not be saved, but the phrases are there: the learner goes on to them (kept there,
            // they reach Review; then "Start practice"), or tries saving again.
            setButton(main, R.string.checkin_see_your_phrases, { actions.seeNewPhrases() })
            setButton(quiet, R.string.checkin_try_saving, { actions.tryAgain() })
        } else if (kind == ScreenProblemKind.STOPPED) {
            setButton(main, R.string.checkin_go_on, { actions.tryAgain() })
        } else if (setupWords != 0) {
            setButton(main, setupWords, { actions.openSetup() })
            setButton(second, R.string.checkin_try_again, { actions.tryAgain() })
        } else {
            setButton(main, R.string.checkin_try_again, { actions.tryAgain() })
            if (kind == ScreenProblemKind.UNREACHABLE && bar.internetOff) {
                setButton(second, R.string.checkin_open_settings, { actions.openSettings() })
            }
            // A busy free model: the model on the phone can go on at once.
            if (bar.phoneModel) {
                setButton(second, R.string.checkin_use_phone_model, { actions.usePhoneModel() })
            }
        }

        // The quiet way back: change the words before a situation exists, else back to the nearest earlier result.
        if (!bar.phrasesReady && bar.canChange) {
            setButton(quiet, R.string.checkin_change, { actions.changeWhatISaid() })
        } else if (!bar.phrasesReady && bar.canGoBack) {
            if (step == StepId.TRANSLATE) {
                setButton(quiet, R.string.checkin_back_to_talk, { actions.back() })
            } else {
                setButton(quiet, R.string.checkin_back_to_situation, { actions.back() })
            }
        }

        // A long rate limit: "Try again" waits until the pause the free tier asked for is over, counted from when the
        // failure was first seen (the check-in gives the moment it ends).
        val pauseEndsAt = bar.pauseEndsAt
        if (kind == ScreenProblemKind.BUSY && pauseEndsAt != null) {
            countdown.start(pauseEndsAt)
        }
        // Calm for a stop (the learner's choice), a busy free model (a pause it asked for) and a model out of reach
        // (the network): none is his own trouble, so he is never sad about them. Sad, then crying after "Try again",
        // for the rest: an answer he could not use, a missing model or key, an unexpected failure.
        val calm = kind == ScreenProblemKind.STOPPED || kind == ScreenProblemKind.BUSY ||
            kind == ScreenProblemKind.UNREACHABLE
        if (calm) {
            gallito.show(GallitoMood.IDLE)
        } else if (bar.again) {
            gallito.show(GallitoMood.CRY)
        } else {
            gallito.show(GallitoMood.SAD)
        }
    }

    // While no model can write, the ready content of [content] (null: none): a joke under "While we wait" and three
    // phrases for the learner's situation under "Key phrases", each with its pronunciation and meaning. A part with nothing in it is not shown.
    private fun showReady(content: ReadyContent?) {
        if (content == null) {
            ready.visibility = View.GONE
            return
        }
        val readyJoke = content.joke
        if (readyJoke != null) {
            // The setup, and the punchline on the line under it.
            joke.text = readyJoke.setup + "\n" + readyJoke.punchline
        }
        showIf(jokeTitle, readyJoke != null)
        showIf(joke, readyJoke != null)
        // The rows of the last problem go, and the new ones come at the end of the card. One phrase per page: while the card turns pages, every phrase after the first starts a
        // page of its own (page_start), turned with the card's page keys; when everything fits, all three show.
        for (row in phraseRows) {
            ready.removeView(row)
        }
        phraseRows.clear()
        for (phrase in content.phrases) {
            val row = phraseRow(phrase)
            if (phraseRows.isNotEmpty()) {
                row.setTag(R.id.page_start, "1")
            }
            ready.addView(row)
            phraseRows.add(row)
        }
        showIf(phrasesTitle, content.phrases.isNotEmpty())
        showIf(ready, readyJoke != null || content.phrases.isNotEmpty())
    }

    // One ready phrase as a few lines: the phrase, its pronunciation, and what it means in the learner's language.
    private fun phraseRow(phrase: ReadyPhrase): View {
        val row = LinearLayout(context)
        row.orientation = LinearLayout.VERTICAL
        row.setPadding(0, context.resources.getDimensionPixelSize(R.dimen.gap_s), 0, 0)
        row.addView(line(phrase.simple, R.style.Text_Body))
        if (phrase.pronunciation.isNotEmpty()) {
            row.addView(line(phrase.pronunciation, R.style.Text_Small_Soft))
        }
        if (phrase.meaning.isNotEmpty()) {
            row.addView(line(phrase.meaning, R.style.Text_Small_Soft))
        }
        return row
    }

    // A line of [text] in the text style [style].
    private fun line(text: String, style: Int): TextView {
        val view = TextView(context)
        view.setTextAppearance(style)
        view.text = text
        return view
    }

    // Shows [view] when [shown] is true, else hides it.
    private fun showIf(view: View, shown: Boolean) {
        if (shown) {
            view.visibility = View.VISIBLE
        } else {
            view.visibility = View.GONE
        }
    }

    /** Stops counting (the page is redrawn or hidden). */
    fun stop() {
        countdown.stop()
    }

    // Shows [button] with [words] and remembers what it does ([onClick]).
    private fun setButton(button: Button, words: Int, onClick: () -> Unit) {
        button.setText(words)
        button.visibility = View.VISIBLE
        if (button === main) {
            onMain = onClick
        } else if (button === second) {
            onSecond = onClick
        } else {
            onQuiet = onClick
        }
    }
}

package com.localingo.view.place

// PlacePracticeScreen.kt
//
// What this file does: it draws the phrases for a place (Figma "Interface 2.1" and "2.3"). It shows a
// PlacePracticeState: the card "At the gym? What fits today?" with its choices and "Not today" (or the setup card while
// no model can write the phrases), the overview of a new set, then the phrases one at a time, then the end with "New
// set", "Done" and the optional rating. While a step runs it shows the check-in's thinking treatment, smaller: a title,
// the seconds and Stop, or one countdown ring while the free model is busy. A failed step shows a calm card with what
// went wrong in plain words; the choices stay under it. It decides nothing.
//
// How it fits: ScreenFactory pairs it with PlacePracticePresenter (the PlacePracticeActions it calls). The layout is
// place_practice_screen.xml; the overview, the phrase page and the problem card are drawn by PlaceOverviewPage,
// PlacePhrasePage and PlaceProblemCard, each on its part of the same layout.

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.view.LayoutInflater
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import com.localingo.view.core.ScreenHints
import com.localingo.R
import com.localingo.controller.checkin.Busy
import com.localingo.controller.place.PlaceChoice
import com.localingo.controller.place.PlacePage
import com.localingo.controller.place.PlacePracticeActions
import com.localingo.controller.place.PlacePracticeState
import com.localingo.view.core.Screen
import com.localingo.view.core.announceEvery15Seconds
import com.localingo.view.ui.AppHeader
import com.localingo.view.ui.GallitoMood
import com.localingo.view.ui.GallitoView
import com.localingo.view.ui.RatingBox
import java.time.Duration
import java.time.Instant

// The wait's seconds are counted again once a second.
private const val TICK_MS: Long = 1000L

/** The phrases for a place, drawn in [context], calling [actions]. */
class PlacePracticeScreen(context: Context, private val actions: PlacePracticeActions) :
    Screen<PlacePracticeState>(context) {

    override val root: View = View.inflate(context, R.layout.place_practice_screen, null)

    // The views of the layout.
    private val header: AppHeader = root.findViewById(R.id.place_header)
    private val gallito: GallitoView = root.findViewById(R.id.place_gallito)
    private val busyLine: View = root.findViewById(R.id.place_busy)
    private val busyTitle: TextView = root.findViewById(R.id.place_busy_title)
    private val busyText: TextView = root.findViewById(R.id.place_busy_text)
    private val countdown: View = root.findViewById(R.id.place_countdown)
    private val countdownNumber: TextView = root.findViewById(R.id.place_countdown_number)
    private val countdownUnit: TextView = root.findViewById(R.id.place_countdown_unit)
    private val choose: View = root.findViewById(R.id.place_choose)
    private val question: TextView = root.findViewById(R.id.place_question)
    private val choices: LinearLayout = root.findViewById(R.id.place_choices)
    private val phrases: View = root.findViewById(R.id.place_phrases)
    private val end: View = root.findViewById(R.id.place_end)
    private val endText: TextView = root.findViewById(R.id.place_end_text)
    private val endReview: View = root.findViewById(R.id.place_end_review)
    private val rating: RatingBox = root.findViewById(R.id.place_rating)

    // The parts drawn by their own classes.
    private val problem: PlaceProblemCard = PlaceProblemCard(root, actions)
    private val phrasePage: PlacePhrasePage = PlacePhrasePage(root, context, actions, header)
    private val overview: PlaceOverviewPage = PlaceOverviewPage(root, context, actions)

    // Purely visual memory: the step that runs (its start, for the seconds), and the ticker that counts them.
    private var busy: Busy? = null
    private val handler: Handler = Handler(Looper.getMainLooper())
    private val ticker: Runnable = Runnable { tick() }

    init {
        // The buttons. Each one only tells the presenter.
        root.findViewById<View>(R.id.place_stop).setOnClickListener({ actions.stop() })
        root.findViewById<View>(R.id.place_not_today).setOnClickListener({ actions.notToday() })
        root.findViewById<View>(R.id.place_new_set).setOnClickListener({ actions.newSet() })
        root.findViewById<View>(R.id.place_change_places).setOnClickListener({ actions.openPlaceProfile() })
        root.findViewById<View>(R.id.place_done).setOnClickListener({ actions.done() })
        rating.onRate = { answer -> actions.rate(answer) }
        rating.onSkip = { actions.skipRating() }
    }

    // Gallito's hints on this screen's main keys.
    private val hints: ScreenHints = ScreenHints(root, listOf(
            Pair(root.findViewById(R.id.place_choices), "place.choose"),
            Pair(root.findViewById(R.id.place_these), "place.overview"),
            Pair(root.findViewById(R.id.place_keep), "place.keep"),
            Pair(root.findViewById(R.id.place_done), "place.end"),
        ))

    override fun render(state: PlacePracticeState) {
        hints.refresh()
        // The place's name with a capital first letter, for the header.
        val name = state.type.replaceFirstChar({ letter -> letter.uppercase() })
        header.show(context.getString(R.string.place_practice_caption), name)
        renderBusy(state.busy)
        val running = state.busy != null

        // The pages: only the one the state is on. The question and the end hide while a step runs.
        choose.visibility = visibleIf(state.page == PlacePage.CHOOSE && !running)
        phrases.visibility = visibleIf(state.page == PlacePage.PHRASES)
        end.visibility = visibleIf(state.page == PlacePage.END && !running)
        rating.show(state.rating)
        question.text = context.getString(R.string.place_at, state.type)

        // Without a model that can write the phrases, the setup card takes the place of the choices.
        problem.render(state, choose.visibility == View.VISIBLE)
        choices.visibility = visibleIf(!state.needsSetup)
        renderChoices(state)
        overview.render(state)
        busyTitle.text = context.getString(R.string.place_busy_title, state.type)

        // Gallito: calm with a problem, at work while a step runs, happy at the end, else at rest.
        if (state.problem != null) {
            gallito.show(GallitoMood.IDLE)
        } else if (running) {
            gallito.show(GallitoMood.WORKING)
        } else if (state.page == PlacePage.END) {
            gallito.show(GallitoMood.HAPPY)
        } else {
            gallito.show(GallitoMood.IDLE)
        }

        if (state.page == PlacePage.PHRASES) {
            phrasePage.render(state, name)
        }
        if (state.page == PlacePage.END) {
            renderEnd(state, name)
        }
    }

    // The end of a visit: how many phrases were kept, and the header with a full bar.
    private fun renderEnd(state: PlacePracticeState, name: String) {
        var kept = 0
        val summary = state.summary
        if (summary != null) {
            kept = summary.kept
        }
        if (kept > 0) {
            endText.text = context.resources.getQuantityString(R.plurals.place_end_kept, kept, kept)
        } else {
            endText.text = context.getString(R.string.place_end_none)
        }
        // Where the kept phrases went.
        if (kept > 0) {
            endReview.visibility = View.VISIBLE
        } else {
            endReview.visibility = View.GONE
        }
        header.show(context.getString(R.string.place_practice_caption), name,
            context.getString(R.string.practice_done_step), state.phrases.size, state.phrases.size)
    }

    // One soft button for each thing the learner may do there, made from row_place_choice.xml.
    private fun renderChoices(state: PlacePracticeState) {
        choices.removeAllViews()
        for (choice in state.choices) {
            val button = LayoutInflater.from(context).inflate(R.layout.row_place_choice, choices, false) as Button
            if (choice is PlaceChoice.Interaction) {
                button.text = choice.text.replaceFirstChar({ letter -> letter.uppercase() })
            } else {
                button.text = context.getString(R.string.place_general)
            }
            button.setOnClickListener({ actions.choose(choice) })
            choices.addView(button)
        }
    }

    // The wait counts the seconds itself, from the moment the state gives. The screen stays on while it is shown.
    private fun renderBusy(state: Busy?) {
        busy = state
        root.keepScreenOn = state != null
        busyLine.visibility = visibleIf(state != null)
        handler.removeCallbacks(ticker)
        if (state != null) {
            showSeconds()
            handler.postDelayed(ticker, TICK_MS)
        }
    }

    // Once a second while a step runs: the seconds are shown again and the next tick is planned.
    private fun tick() {
        showSeconds()
        handler.postDelayed(ticker, TICK_MS)
    }

    // The seconds the step has taken, or, while the free tier is busy, the seconds left in the ring.
    private fun showSeconds() {
        val running = busy
        if (running == null) {
            return
        }
        // The seconds since the step started; never below 0 if the clock went back.
        var seconds = Duration.between(running.startedAt, Instant.now()).seconds.toInt()
        if (seconds < 0) {
            seconds = 0
        }
        announceEvery15Seconds(busyText, seconds)
        // While the free tier is busy the ring shows the seconds left and the seconds taken hide: one number moves.
        val retryIn = running.retryIn
        if (retryIn != null) {
            countdown.visibility = View.VISIBLE
            countdownNumber.text = retryIn.toString()
            // "second" or "seconds" as the number says.
            countdownUnit.text = context.resources.getQuantityString(R.plurals.checkin_retry_seconds, retryIn)
            busyText.visibility = View.INVISIBLE
        } else {
            countdown.visibility = View.GONE
            countdownNumber.text = null
            busyText.visibility = View.VISIBLE
        }
        busyText.text = context.getString(R.string.checkin_seconds, seconds)
    }

    // The ticker stops when the screen is hidden.
    override fun onHidden() {
        hints.stop()
        handler.removeCallbacks(ticker)
    }
}

// VISIBLE when [shown] is true, else GONE.
private fun visibleIf(shown: Boolean): Int {
    if (shown) {
        return View.VISIBLE
    }
    return View.GONE
}

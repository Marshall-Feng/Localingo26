package com.localingo.view.checkin

// ThinkingPage.kt
//
// What this file does: it draws the page while a step runs (Figma "Interface 1.3.6 Gallito thinking", with the flow's
// header kept): Gallito in his disc, a title that says what he is doing, the progress list of the three model steps
// (ProgressRows), the seconds the step has taken (counted here, once a second, from the time the state gives) and
// "Stop". While the free model is busy and the step waits to try again by itself, the page shows one countdown ring
// instead of the seconds taken, so only one number moves. While the phrases are made it says the learner may leave.
//
// How it fits: CheckInScreen makes one and shows it while the state has a busy step; the screen also keeps the phone's
// display on meanwhile. Its layout is checkin_thinking.xml.

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.TextView
import com.localingo.R
import com.localingo.ai.framework.StepId
import com.localingo.controller.checkin.Busy
import com.localingo.controller.checkin.CheckInActions
import com.localingo.controller.checkin.CheckInState
import com.localingo.view.core.announceEvery15Seconds
import com.localingo.view.ui.AppHeader
import com.localingo.view.ui.GallitoMood
import com.localingo.view.ui.GallitoView
import java.time.Duration
import java.time.Instant

/** The thinking page, with the words of [context], calling [actions]. */
class ThinkingPage(private val context: Context, actions: CheckInActions) {

    /** The page's view tree. */
    val root: View = View.inflate(context, R.layout.checkin_thinking, null)

    // 1. Find the views.
    private val header: AppHeader = root.findViewById(R.id.thinking_header)
    private val gallito: GallitoView = root.findViewById(R.id.thinking_gallito)
    private val title: TextView = root.findViewById(R.id.thinking_title)
    private val body: TextView = root.findViewById(R.id.thinking_body)
    private val countdown: View = root.findViewById(R.id.thinking_countdown)
    private val countdownNumber: TextView = root.findViewById(R.id.thinking_countdown_number)
    private val countdownUnit: TextView = root.findViewById(R.id.thinking_countdown_unit)
    private val leave: View = root.findViewById(R.id.thinking_leave)
    private val seconds: TextView = root.findViewById(R.id.thinking_seconds)
    private val rows: ProgressRows = ProgressRows(context, root)

    // Purely visual memory: the step that runs and when it started, and the ticker that counts the seconds (it runs on
    // the main thread once a second).
    private var busy: Busy? = null
    private val handler: Handler = Handler(Looper.getMainLooper())
    private val ticker: Runnable = Runnable { tick() }

    init {
        // 2. Connect the click.
        root.findViewById<View>(R.id.thinking_stop).setOnClickListener({ actions.stop() })
    }

    // One tick: the seconds are shown again, and the next tick comes in a second.
    private fun tick() {
        showSeconds()
        handler.postDelayed(ticker, 1000)
    }

    /** 3. Shows the step that runs in [state] (no busy step: nothing runs, and the ticker stops). */
    fun show(state: CheckInState) {
        val running = state.busy
        busy = running
        handler.removeCallbacks(ticker)
        if (running == null) {
            return
        }
        // Understanding belongs to the step Focus; the talk, the phrases and the profile update to Your talk. While a
        // step runs Gallito thinks (the situation) or works (the conversation, the translation, the profile update).
        val headerTitle: Int
        if (running.step == StepId.UNDERSTAND) {
            headerTitle = R.string.checkin_title_your_focus
        } else if (running.step == StepId.CONVERSATION) {
            headerTitle = R.string.checkin_title_conversation
        } else {
            headerTitle = R.string.checkin_title_translation
        }
        if (running.step == StepId.UNDERSTAND) {
            showStep(header, context, context.getString(headerTitle), FlowStep.FOCUS, null)
            gallito.show(GallitoMood.THINKING)
        } else {
            showStep(header, context, context.getString(headerTitle), FlowStep.TALK, null)
            gallito.show(GallitoMood.WORKING)
        }

        // The title says what Gallito does, or that he waits for the free model.
        val waiting = running.retryIn
        if (waiting != null) {
            title.setText(R.string.checkin_retry_title)
        } else if (running.step == StepId.UNDERSTAND) {
            title.setText(R.string.checkin_busy_llm1)
        } else if (running.step == StepId.CONVERSATION) {
            title.setText(R.string.checkin_busy_llm2)
        } else if (running.step == StepId.TRANSLATE) {
            title.setText(R.string.checkin_busy_llm3)
        } else if (running.step == StepId.PROFILE_UPDATE) {
            title.setText(R.string.checkin_busy_llm4)
        } else {
            title.setText(R.string.checkin_busy_other)
        }

        // During the wait the ring shows the seconds left, and the seconds taken are hidden (their place is kept): one
        // number moves.
        if (waiting != null) {
            body.setText(R.string.checkin_retry_body)
            countdown.visibility = View.VISIBLE
            countdownNumber.text = waiting.toString()
            // "second" or "seconds" as the number says.
            countdownUnit.text = context.resources.getQuantityString(R.plurals.checkin_retry_seconds, waiting)
            seconds.visibility = View.INVISIBLE
        } else {
            body.setText(R.string.checkin_thinking_body)
            countdown.visibility = View.GONE
            countdownNumber.text = null
            seconds.visibility = View.VISIBLE
        }
        rows.show(running, state.chat)
        // The phrases and the profile update go on by themselves: the learner may leave.
        if (running.step == StepId.TRANSLATE || running.step == StepId.PROFILE_UPDATE) {
            leave.visibility = View.VISIBLE
        } else {
            leave.visibility = View.GONE
        }
        showSeconds()
        handler.postDelayed(ticker, 1000)
    }

    // The seconds the step has taken so far (never less than 0, even if the clock went back).
    private fun showSeconds() {
        val running = busy
        if (running == null) {
            return
        }
        var taken = Duration.between(running.startedAt, Instant.now()).seconds.toInt()
        if (taken < 0) {
            taken = 0
        }
        announceEvery15Seconds(seconds, taken)
        seconds.text = context.getString(R.string.checkin_seconds, taken)
    }

    /** Stops counting (the screen is hidden). */
    fun stop() {
        handler.removeCallbacks(ticker)
    }
}

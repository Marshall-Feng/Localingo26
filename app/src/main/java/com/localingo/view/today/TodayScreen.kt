package com.localingo.view.today

// TodayScreen.kt
//
// What this file does: it draws Today, which is mostly Gallito. It shows a TodayState: the weekday and the date; the week strip (the seven days)
// and the real-use goal, both flat; Gallito, big in the middle of
// the scene above the card (StageFrame.kt), with his one line in a box at the top of the card; one main button, always
// for the check-in; and at most two small shortcuts that show only when they have something: after the check-in its new phrases
// or practice, then a place, then the phrases due. With no
// check-in today, Gallito's hint guides to the main button each time Today opens (GallitoHint). It decides nothing:
// which parts are shown and what they say come from the state; the screen only turns them into words and views.
//
// How it fits: ScreenFactory pairs it with TodayPresenter (the TodayActions it calls). The layout is today_screen.xml;
// the bubble is drawn by TodayBubble and the days by WeekStrip.

import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.widget.Button
import android.widget.ProgressBar
import android.widget.TextView
import com.localingo.R
import com.localingo.controller.core.CheckInMode
import com.localingo.controller.today.CheckInStatus
import com.localingo.controller.today.TodayActions
import com.localingo.controller.today.TodayState
import com.localingo.model.app.NameProblem
import com.localingo.view.core.GallitoHint
import com.localingo.view.core.Play
import com.localingo.view.core.PlayElement
import com.localingo.view.core.Screen
import com.localingo.view.core.unsavedOwnWords
import com.localingo.view.ui.ChipRow
import com.localingo.view.ui.Dialogs
import com.localingo.view.ui.GallitoMood
import com.localingo.view.ui.GallitoView
import com.localingo.view.ui.WeekStrip
import com.localingo.view.ui.appText
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.util.Locale

// What the main button does: it changes with the state (see mainActionOf).
private enum class MainAction { CONTINUE, SET_UP, CHECK_IN, PRACTICE, CHECK_IN_AGAIN, NONE }

// The most shortcuts Today shows under the main button.
private const val MOST_SHORTCUTS: Int = 2

/** Today, drawn in [context], calling [actions]. */
class TodayScreen(context: Context, private val actions: TodayActions) : Screen<TodayState>(context) {

    override val root: View = View.inflate(context, R.layout.today_screen, null)

    // The views of the layout.
    private val weekday: TextView = root.findViewById(R.id.today_weekday)
    private val date: TextView = root.findViewById(R.id.today_date)
    private val weekStrip: WeekStrip = root.findViewById(R.id.today_week_strip)
    private val goalProgress: TextView = root.findViewById(R.id.today_goal_progress)
    private val goalBar: ProgressBar = root.findViewById(R.id.today_goal_bar)
    private val goalHow: TextView = root.findViewById(R.id.today_goal_how)
    private val gallito: GallitoView = root.findViewById(R.id.today_gallito)
    private val main: Button = root.findViewById(R.id.today_main)
    private val shortcuts: ChipRow = root.findViewById(R.id.today_shortcuts)
    private val placeError: TextView = root.findViewById(R.id.today_place_error)

    // The state last drawn, which "Add a place" starts from (purely visual memory: the presenter owns the data).
    private var shownState: TodayState? = null

    // The bubble, drawn by its own class, and Gallito's hint (he guides from his perch to the main button).
    private val bubble: TodayBubble = TodayBubble(context, root)
    private val hint: GallitoHint = GallitoHint(main, "today", gallito, firstWaitEveryTime = true)

    // What the last state said: what the main button does, and whether the microphone is offered (the check-in then
    // starts with it, else with the box to type in).
    private var mainAction: MainAction = MainAction.NONE
    private var voiceOffered: Boolean = false

    init {
        // The buttons. Each one only tells the presenter.
        main.setOnClickListener({ mainTapped() })
    }

    override fun render(state: TodayState) {
        shownState = state
        voiceOffered = state.voiceOffered

        // The weekday over the date, in the phone's own language and form.
        weekday.text = state.date.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.getDefault())
        date.text = state.date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))

        // The week strip: flat days that show the week and open nothing.
        weekStrip.show(state.week)

        // The real-use goal: its words and its bar (never less than one part, never more than full).
        goalProgress.text = context.getString(R.string.today_goal_progress, state.weekUses, state.useGoal)
        // How the goal grows names "I used it", drawn as a mention while the keyword colors are on.
        goalHow.text = appText(context, R.string.today_goal_how)
        goalBar.max = maxOf(state.useGoal, 1)
        goalBar.progress = minOf(state.weekUses, goalBar.max)

        // Gallito at rest; happy after today's check-in, and while this week's real-use goal is reached (never sad
        // about a quiet week).
        val checkedInToday = state.checkIn == CheckInStatus.DONE_TODAY
        val goalReached = state.useGoal > 0 && state.weekUses >= state.useGoal
        if (checkedInToday || goalReached) {
            gallito.show(GallitoMood.HAPPY)
        } else {
            gallito.show(GallitoMood.IDLE)
        }
        bubble.render(state)

        // The one main button, named for what it does; hidden when there is nothing to do next. "Start check-in"
        // carries a microphone when the check-in starts by listening.
        mainAction = mainActionOf(state)
        if (mainAction == MainAction.NONE) {
            main.visibility = View.GONE
        } else {
            main.visibility = View.VISIBLE
            main.text = mainWordsOf(mainAction)
        }
        if (mainAction == MainAction.CHECK_IN && voiceOffered) {
            main.setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_mic_filled, 0, 0, 0)
            main.compoundDrawableTintList = main.textColors
            main.compoundDrawablePadding = context.resources.getDimensionPixelSize(R.dimen.gap_s)
        } else {
            main.setCompoundDrawablesRelativeWithIntrinsicBounds(0, 0, 0, 0)
        }

        showShortcuts(state)
        hint.update(state.needsCheckIn)
    }

    // What the main button does for [state]. It is always about the check-in: go on with an open check-in first, then the setup
    // while no model can run a check-in, then the day's check-in, and once checked in, "Check in again" (the new
    // phrases and practice are the first shortcut). With check-ins off, practice when there is something to practice.
    private fun mainActionOf(state: TodayState): MainAction {
        val status = state.checkIn
        val open = status == CheckInStatus.RUNNING || status == CheckInStatus.WAITING || status == CheckInStatus.READY
        if (open) {
            return MainAction.CONTINUE
        }
        if (state.needsSetup) {
            return MainAction.SET_UP
        }
        if (status == CheckInStatus.NONE) {
            return MainAction.CHECK_IN
        }
        if (status == CheckInStatus.DONE_TODAY) {
            return MainAction.CHECK_IN_AGAIN
        }
        // Check-ins are off.
        if (state.canPractice) {
            return MainAction.PRACTICE
        }
        return MainAction.NONE
    }

    // The words of the main button for [action].
    private fun mainWordsOf(action: MainAction): String {
        return when (action) {
            MainAction.CONTINUE -> context.getString(R.string.today_continue_check_in)
            MainAction.SET_UP -> context.getString(R.string.today_setup_button)
            MainAction.CHECK_IN -> context.getString(R.string.today_start_check_in)
            MainAction.PRACTICE -> context.getString(R.string.today_practice)
            MainAction.CHECK_IN_AGAIN -> context.getString(R.string.today_again)
            MainAction.NONE -> context.getString(R.string.today_continue)
        }
    }

    // A tap on the main button: the action the last state named.
    private fun mainTapped() {
        when (mainAction) {
            MainAction.CONTINUE -> startCheckIn()
            MainAction.SET_UP -> actions.openSetup()
            MainAction.CHECK_IN -> startCheckIn()
            MainAction.PRACTICE -> actions.practice()
            MainAction.CHECK_IN_AGAIN -> startCheckIn()
            MainAction.NONE -> {}
        }
    }

    // The shortcuts under the main button, at most two in all: after the day's
    // check-in, first what comes next from it, the new phrases that wait to be kept (kept, they reach Review) or else
    // its practice; then one for each place ("At the gym"),
    // then the phrases due for review (Review is also the key at the top left of Today).
    private fun showShortcuts(state: TodayState) {
        shortcuts.removeAllViews()
        if (state.checkIn == CheckInStatus.DONE_TODAY) {
            if (state.newCount > 0) {
                addShortcut(context.getString(R.string.today_new_phrases, state.newCount), R.drawable.ic_auto_awesome,
                    { actions.openNewPhrases() })
            } else if (state.canPractice) {
                addShortcut(context.getString(R.string.today_practice), R.drawable.tab_talk, { actions.practice() })
            }
        }
        for (place in state.places) {
            if (shortcuts.childCount >= MOST_SHORTCUTS) {
                break
            }
            addShortcut(context.getString(R.string.today_chip_place_named, place), R.drawable.ic_place,
                { actions.openPlace(place) })
        }
        // No place yet: the dashed chip "Add a place" takes the place's slot.
        if (state.places.isEmpty() && shortcuts.childCount < MOST_SHORTCUTS) {
            addPlaceChip()
        }
        showPlaceError(state)
        if (state.reviewDue > 0 && shortcuts.childCount < MOST_SHORTCUTS) {
            val words = context.resources.getQuantityString(R.plurals.today_review, state.reviewDue, state.reviewDue)
            addShortcut(words, R.drawable.ic_style, { actions.review() })
        }
        if (shortcuts.childCount == 0) {
            shortcuts.visibility = View.GONE
        } else {
            shortcuts.visibility = View.VISIBLE
        }
    }

    // One shortcut chip (row_icon_chip.xml) with [words] and the icon [icon]; a tap calls [onTap].
    // The dashed chip "Add a place", in the accent's words, that asks for a kind of place.
    private fun addPlaceChip() {
        val chip = LayoutInflater.from(context).inflate(R.layout.ui_chip, shortcuts, false) as TextView
        chip.setBackgroundResource(R.drawable.bg_chip_add)
        chip.setTextColor(context.getColor(R.color.accent_strong))
        chip.setText(R.string.today_add_place)
        chip.setOnClickListener({ askForPlace() })
        shortcuts.addView(chip)
    }

    // What is wrong with the place name the learner last tried, under the shortcuts (gone when nothing is).
    private fun showPlaceError(state: TodayState) {
        val problem = state.addPlaceError
        if (problem == null) {
            placeError.visibility = View.GONE
            return
        }
        placeError.visibility = View.VISIBLE
        placeError.text = when (problem) {
            NameProblem.EMPTY -> context.getString(R.string.place_add_error_missing)
            NameProblem.TOO_LONG -> context.getString(R.string.place_add_error_long)
            NameProblem.BAD_CHARACTERS -> context.getString(R.string.place_add_error_bad)
        }
    }

    // "Add a place": one small question, the kind of place ("gym"), never an address. The chips are the common kinds of
    // place in the learner's own language (a tap saves the word as shown), without the places they already have.
    private fun askForPlace() {
        var ownLanguage = ""
        var places: List<String> = emptyList()
        val state = shownState
        if (state != null) {
            ownLanguage = state.ownLanguage
            places = state.places
        }
        val choices = unsavedOwnWords(context, R.array.place_choices, ownLanguage, places)
        Dialogs.askText(context, context.getString(R.string.place_add_question_title), "",
            context.getString(R.string.place_add), context.getString(R.string.action_cancel),
            { text -> actions.addPlace(text) }, context.getString(R.string.place_add_question_line),
            context.getString(R.string.place_add_hint), choices)
    }

    private fun addShortcut(words: String, icon: Int, onTap: () -> Unit) {
        val chip = LayoutInflater.from(context).inflate(R.layout.row_icon_chip, shortcuts, false) as TextView
        chip.text = words
        chip.setCompoundDrawablesRelativeWithIntrinsicBounds(icon, 0, 0, 0)
        chip.setOnClickListener({ onTap() })
        shortcuts.addView(chip)
    }

    // The check-in starts with the microphone when the phone offers it (the Figma page is a microphone first), else
    // with the box to type in.
    private fun startCheckIn() {
        if (voiceOffered) {
            actions.checkIn(CheckInMode.VOICE)
        } else {
            actions.checkIn(CheckInMode.TYPE)
        }
    }

    // Gallito's hint goes when the screen is hidden.
    override fun onHidden() {
        hint.stop()
    }

    // Gallito may land on the main key.
    override fun playElements(): List<PlayElement> {
        return listOf(PlayElement(main, setOf(Play.STAND), R.color.key_main_bottom))
    }
}

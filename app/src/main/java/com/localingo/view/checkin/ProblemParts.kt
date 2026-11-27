package com.localingo.view.checkin

// ProblemParts.kt
//
// What this file does: it holds the parts of the check-in's problem page (design 05): the header (the flow's step when
// the failed step is known), for each kind of problem a title in plain words and a line under it, and the card "Kept"
// of what the run made so far (the learner's words, the focus, the talk, the phrases), read from the chat, so the
// learner sees that nothing is lost. They draw what the state gives and decide nothing about what the learner can do.
//
// How it fits: MessagePage draws a problem with these. The place phrases (PlaceProblemCard) use problemTitle and
// problemBody too, so a problem reads the same everywhere it is shown. Today never shows one (TodayBubble).

import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import com.localingo.R
import com.localingo.ai.framework.StepId
import com.localingo.controller.checkin.CardStatus
import com.localingo.controller.checkin.ChatItem
import com.localingo.controller.core.ScreenProblemKind
import com.localingo.view.ui.AppHeader

/**
 * The header of the problem page on [header]: with the failed [step] known, the flow's step and its title; without it
 * (null), only that it did not work.
 */
fun showProblemStep(header: AppHeader, context: Context, step: StepId?) {
    if (step == null) {
        header.show(context.getString(R.string.checkin_caption), context.getString(R.string.checkin_title_problem))
        return
    }
    // Understanding belongs to the step Focus; the talk, the phrases and the profile update to Your talk.
    val title: Int
    val flowStep: FlowStep
    if (step == StepId.UNDERSTAND) {
        title = R.string.checkin_title_your_focus
        flowStep = FlowStep.FOCUS
    } else if (step == StepId.CONVERSATION) {
        title = R.string.checkin_title_conversation
        flowStep = FlowStep.TALK
    } else {
        title = R.string.checkin_title_translation
        flowStep = FlowStep.TALK
    }
    showStep(header, context, context.getString(title), flowStep, null)
}

/** Fills the card "Kept" ([rows]) with one row with a check mark for each of [lines] (row_progress, shown done). */
fun showKept(rows: ViewGroup, lines: List<String>) {
    rows.removeAllViews()
    for (line in lines) {
        val row = LayoutInflater.from(rows.context).inflate(R.layout.row_progress, rows, false)
        row.findViewById<View>(R.id.progress_done).visibility = View.VISIBLE
        row.findViewById<View>(R.id.progress_now).visibility = View.GONE
        row.findViewById<TextView>(R.id.progress_text).text = line
        rows.addView(row)
    }
}

/**
 * The title of a problem of [kind]: what happened, in plain words. With [phrasesReady] (the profile update failed
 * after the phrases were made) it is the title for that case, whatever the kind.
 */
fun problemTitle(kind: ScreenProblemKind, phrasesReady: Boolean = false): Int {
    if (phrasesReady) {
        return R.string.checkin_problem_title_saved
    }
    return when (kind) {
        ScreenProblemKind.STOPPED -> R.string.checkin_problem_title_stopped
        ScreenProblemKind.BUSY -> R.string.checkin_problem_title_busy
        ScreenProblemKind.BAD_REPLY -> R.string.checkin_problem_title_bad_reply
        ScreenProblemKind.UNREACHABLE -> R.string.checkin_problem_title_unreachable
        ScreenProblemKind.KEY_REJECTED -> R.string.checkin_problem_title_key
        ScreenProblemKind.NOT_FOUND -> R.string.checkin_problem_title_not_found
        ScreenProblemKind.NOT_READY -> R.string.checkin_problem_title_not_ready
        ScreenProblemKind.UNEXPECTED -> R.string.checkin_problem_title_unexpected
    }
}

/**
 * The line under the title of a problem of [kind]: why it happened and what helps. [internetOff]: "Use the internet"
 * is off; [phrasesReady]: the profile update failed after the phrases were made.
 */
fun problemBody(kind: ScreenProblemKind, internetOff: Boolean = false, phrasesReady: Boolean = false): Int {
    if (phrasesReady) {
        return R.string.checkin_problem_body_saved
    }
    // An unreachable model while "Use the internet" is off: the switch is the likely reason.
    if (kind == ScreenProblemKind.UNREACHABLE && internetOff) {
        return R.string.checkin_problem_body_internet_off
    }
    return when (kind) {
        ScreenProblemKind.STOPPED -> R.string.checkin_problem_body_stopped
        ScreenProblemKind.BUSY -> R.string.checkin_problem_body_busy
        ScreenProblemKind.BAD_REPLY -> R.string.checkin_problem_body_bad_reply
        ScreenProblemKind.UNREACHABLE -> R.string.checkin_problem_body_unreachable
        ScreenProblemKind.KEY_REJECTED -> R.string.checkin_problem_body_key
        ScreenProblemKind.NOT_FOUND -> R.string.checkin_problem_body_not_found
        ScreenProblemKind.NOT_READY -> R.string.checkin_problem_body_not_ready
        ScreenProblemKind.UNEXPECTED -> R.string.checkin_problem_body_unexpected
    }
}

/**
 * What the run made so far, as lines for the card "Kept", in the words of [context]: the learner's own words while no
 * situation was approved, then the approved focus and talk from [chat], and the phrases when they are ready
 * ([phrasesReady]). Empty: the card is not shown.
 */
fun keptLines(context: Context, chat: List<ChatItem>, phrasesReady: Boolean): List<String> {
    // The newest approved situation and conversation, and the learner's first words.
    var focus: ChatItem.Situation? = null
    var talk: ChatItem.ConversationCard? = null
    var words: String? = null
    for (item in chat) {
        if (item is ChatItem.Situation && item.status == CardStatus.APPROVED) {
            focus = item
        }
        if (item is ChatItem.ConversationCard && item.status == CardStatus.APPROVED) {
            talk = item
        }
        if (item is ChatItem.Learner && words == null) {
            words = item.text
        }
    }
    val lines = ArrayList<String>()
    if (focus == null && words != null) {
        lines.add(context.getString(R.string.checkin_kept_words, words))
    }
    if (focus != null) {
        lines.add(context.getString(R.string.checkin_kept_focus, focus.result.intendedMessage))
    }
    if (talk != null) {
        lines.add(context.getString(R.string.checkin_kept_talk, talk.result.title))
    }
    if (phrasesReady) {
        lines.add(context.getString(R.string.checkin_kept_phrases))
    }
    return lines
}

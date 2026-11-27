package com.localingo.view.checkin

// GallitoText.kt
//
// What this file does: it gives the words of each line that Gallito says by himself in the check-in (the presenter
// gives an enum value, never words), and the words of the learner's bubble over his next question.
//
// How it fits: the question page (AskPage) and the message page (MessagePage) use these; the lines come from the
// presenter's chat (CheckInState.chat).

import android.content.Context
import com.localingo.R
import com.localingo.controller.checkin.ChatItem
import com.localingo.controller.checkin.GallitoLine
import com.localingo.controller.checkin.LearnerChoice

/** The string resource of Gallito's [line]. */
fun gallitoText(line: GallitoLine): Int {
    return when (line) {
        GallitoLine.ASK -> R.string.gallito_ask
        GallitoLine.NOTHING_TODAY_OK -> R.string.gallito_nothing_today_ok
        GallitoLine.WIN_ASK -> R.string.gallito_win_ask
        GallitoLine.WIN_THANKS -> R.string.gallito_win_thanks
        GallitoLine.TRANSLATING -> R.string.gallito_translating
        GallitoLine.PHRASES_READY -> R.string.gallito_phrases_ready
        GallitoLine.PROFILE_SAVED -> R.string.gallito_profile_saved
    }
}

/**
 * What the learner said or chose last in [chat] (their words, or "Nothing today" / "Something that worked", in the
 * words of [context]), shown as their bubble over Gallito's next question; null when they have said nothing yet.
 */
fun saidBefore(context: Context, chat: List<ChatItem>): String? {
    // The chat is read from the end: the newest item the learner said or chose counts.
    for (index in chat.size - 1 downTo 0) {
        val item = chat[index]
        if (item is ChatItem.Learner) {
            return item.text
        }
        if (item is ChatItem.Chose) {
            if (item.choice == LearnerChoice.NOTHING_TODAY) {
                return context.getString(R.string.checkin_chose_nothing)
            }
            return context.getString(R.string.checkin_chose_worked)
        }
    }
    return null
}

package com.localingo.today

// TodayLine.kt
//
// What this file does: it chooses Gallito's line in his bubble on Today (the old app's Today lines), from what the
// learner did in this run of the demo:
//  - after "I said it for real" (a real use of a phrase): a fun fact about him ("Roosters crow all day long.");
//  - after a check-in today: "Couldn't say something? I'll turn it into practice.";
//  - once the gym is saved and its phrases are still to practice: "Going somewhere today? Tap a place for three
//    phrases.";
//  - else: "A talk coming up? Tell me what you want to say.".
//
// How it fits: TodayPage asks todayLineOf for the line and shows it in GallitoBubble.

import com.localingo.R

/** One line of Gallito's bubble: its [title] and the [line] under it (string resources). */
class TodayLine(val title: Int, val line: Int)

/**
 * Takes what the learner did: [placeAdded] (the gym is saved), [placePracticed] (its phrases are done),
 * [checkedInToday] and [phraseUses] (real uses of a phrase); gives back Gallito's line for Today.
 */
fun todayLineOf(placeAdded: Boolean, placePracticed: Boolean, checkedInToday: Boolean, phraseUses: Int): TodayLine {
    if (phraseUses > 0) {
        return TodayLine(title = R.string.today_bubble_fun_title, line = R.string.today_bubble_fun_text)
    }
    if (checkedInToday) {
        return TodayLine(title = R.string.today_bubble_missed_title, line = R.string.today_bubble_missed_text)
    }
    if (placeAdded && !placePracticed) {
        return TodayLine(title = R.string.today_bubble_place_title, line = R.string.today_bubble_place_text)
    }
    return TodayLine(title = R.string.today_bubble_talk_title, line = R.string.today_bubble_talk_text)
}

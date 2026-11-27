package com.localingo.view.onboarding

// ProblemLine.kt
//
// What this file does: it gives the words for what is wrong with a text on the pages of the first launch. The state
// only says the kind of problem (NameProblem); this says it in the learner's words, in the line under the box.
//
// How it fits: LanguagesPage and GoalsPage call showProblem for each of their boxes.

import android.view.View
import android.widget.TextView
import com.localingo.R
import com.localingo.model.app.NameProblem

/**
 * Says what is wrong ([problem]) in the line [line], or hides the line when [problem] is null. [missingIsTarget]: an
 * empty text is the missing target language. [goal]: the problem is about a goal, whose limit is 120 characters and
 * whose forbidden marks differ.
 */
fun showProblem(line: TextView, problem: NameProblem?, missingIsTarget: Boolean = false, goal: Boolean = false) {
    if (problem == null) {
        line.visibility = View.GONE
        line.text = ""
        return
    }
    line.visibility = View.VISIBLE
    // The "when" names every kind of problem and has no "else", so a new kind does not compile until it has words.
    val words: Int
    when (problem) {
        NameProblem.EMPTY -> {
            if (missingIsTarget) {
                words = R.string.onboarding_error_target_missing
            } else {
                words = R.string.onboarding_error_missing
            }
        }
        NameProblem.TOO_LONG -> {
            if (goal) {
                words = R.string.onboarding_error_too_long_goal
            } else {
                words = R.string.onboarding_error_too_long_name
            }
        }
        NameProblem.BAD_CHARACTERS -> {
            if (goal) {
                words = R.string.onboarding_error_bad_goal
            } else {
                words = R.string.onboarding_error_bad_name
            }
        }
    }
    line.text = line.context.getString(words)
}

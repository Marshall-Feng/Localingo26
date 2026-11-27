package com.localingo.view.core

// ProblemText.kt
//
// What this file does: it gives the words for a model problem. The controller decides which kind of problem happened
// (ScreenProblem.kt) and the view says it in the learner's language. The problem's detail (the module's sentence) is
// for Developer options only and is never part of this text.
//
// How it fits: the check-in, the place phrases and the setup show these words.

import android.content.Context
import com.localingo.R
import com.localingo.controller.core.ScreenProblem
import com.localingo.controller.core.ScreenProblemKind

/** The sentence the learner reads for [problem], in the words of [context]. */
fun problemText(context: Context, problem: ScreenProblem): String {
    return when (problem.kind) {
        ScreenProblemKind.STOPPED -> context.getString(R.string.problem_stopped)
        // "Busy": with the seconds to wait when the provider said them.
        ScreenProblemKind.BUSY -> {
            val seconds = problem.retryAfterSeconds
            if (seconds != null) {
                context.getString(R.string.problem_busy_seconds, seconds)
            } else {
                context.getString(R.string.problem_busy)
            }
        }
        ScreenProblemKind.BAD_REPLY -> context.getString(R.string.problem_bad_reply)
        ScreenProblemKind.UNREACHABLE -> context.getString(R.string.problem_unreachable)
        ScreenProblemKind.KEY_REJECTED -> context.getString(R.string.problem_key_rejected)
        ScreenProblemKind.NOT_FOUND -> context.getString(R.string.problem_not_found)
        ScreenProblemKind.NOT_READY -> context.getString(R.string.problem_not_ready)
        ScreenProblemKind.UNEXPECTED -> context.getString(R.string.problem_unexpected)
    }
}

package com.localingo.ai.testkit

// Checks.kt
//
// What this file does: it holds small helpers the tests share to read what a run did: the model calls of a step, the
// steps in the order they called a model, and the last session of a profile.
//
// How it fits: the test classes call these instead of repeating the same loops. They only read; they change nothing.

import com.localingo.ai.framework.CallRecord
import com.localingo.ai.framework.JsonObject
import com.localingo.ai.framework.Profile
import com.localingo.ai.framework.Run
import com.localingo.ai.framework.asJsonObjectOrNull
import com.localingo.ai.framework.getList
import com.localingo.ai.framework.getObject

/** Read-only helpers for the tests. */
object Checks {

    /** The calls the run made to a writer (not the small model), oldest first; only those of [step] when it is given. */
    fun writerCalls(run: Run, step: String? = null): List<CallRecord> {
        val calls = ArrayList<CallRecord>()
        for (record in run.records()) {
            if (record.kind != "writer") {
                continue
            }
            if (step != null && record.step != step) {
                continue
            }
            calls.add(record)
        }
        return calls
    }

    /** The step of each record in [records], in order (for example understand, conversation, ...). */
    fun stepsOf(records: List<CallRecord>): List<String> {
        val steps = ArrayList<String>()
        for (record in records) {
            steps.add(record.step)
        }
        return steps
    }

    /** True when one of [texts] contains [part]. */
    fun anyContains(texts: List<String>, part: String): Boolean {
        for (text in texts) {
            if (text.contains(part)) {
                return true
            }
        }
        return false
    }

    /** The newest session in the history of [profile]. Throws AssertionError when the history is empty. */
    fun lastSession(profile: Profile): JsonObject {
        val sessions = profile.json.getObject("history").getList("sessions")
        if (sessions.isEmpty()) {
            throw AssertionError("the profile has no session")
        }
        val last = asJsonObjectOrNull(sessions[sessions.size - 1])
        if (last == null) {
            throw AssertionError("the last session is not an object")
        }
        return last
    }

    /** The number of sessions in the history of [profile]. */
    fun sessionCount(profile: Profile): Int {
        return profile.json.getObject("history").getList("sessions").size
    }
}

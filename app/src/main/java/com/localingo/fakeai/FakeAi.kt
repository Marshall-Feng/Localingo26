package com.localingo.fakeai

// FakeAi.kt
//
// What this file does: it stands in for the language model of the real app. It follows a fixed script: each time a
// page asks it, it waits a little while (1.5 to 3 seconds, as if Gallito were thinking) and then gives back the
// script's next answer, whatever the learner said. After the last answer it keeps giving back the last one. Nothing
// is sent anywhere and nothing is saved.
//
// How it fits: a task page makes one FakeAi with its story's answers (for example listOf(Task1Story.understanding)),
// shows Gallito thinking while it waits for reply, and then shows the answer. reply is a "suspend" function: it pauses
// without freezing the screen, so the page calls it from a coroutine (Compose's LaunchedEffect or
// rememberCoroutineScope).

import com.localingo.stories.AiReply
import kotlinx.coroutines.delay
import kotlin.random.Random

// The shortest and the longest time Gallito thinks, in milliseconds.
private const val SHORTEST_THINKING_MS: Long = 1500L
private const val LONGEST_THINKING_MS: Long = 3000L

/**
 * The scripted AI of one task. [script] is the story's answers in order; it must hold at least one. Throws
 * IllegalArgumentException when [script] is empty.
 */
class FakeAi(private val script: List<AiReply>) {

    // The place in the script of the answer the next reply gives back.
    private var nextIndex: Int = 0

    init {
        if (script.isEmpty()) {
            throw IllegalArgumentException("a FakeAi needs at least one answer in its script")
        }
    }

    /**
     * Waits 1.5 to 3 seconds, then gives back the script's next answer. [learnerSaid] is what the learner said or
     * typed; the script does not read it (the story is the same whatever the words).
     */
    suspend fun reply(learnerSaid: String): AiReply {
        // Gallito thinks for a while: a different time each turn, so it feels less like a machine.
        val thinkingMs: Long = Random.nextLong(SHORTEST_THINKING_MS, LONGEST_THINKING_MS + 1)
        delay(thinkingMs)

        // The next answer of the script; the place moves on, but never past the last answer.
        val answer: AiReply = script[nextIndex]
        if (nextIndex < script.size - 1) {
            nextIndex = nextIndex + 1
        }
        return answer
    }
}

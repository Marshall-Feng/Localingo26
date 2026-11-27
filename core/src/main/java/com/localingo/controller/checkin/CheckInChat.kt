package com.localingo.controller.checkin

// CheckInChat.kt
//
// What this file does: it builds the whole chat of a check-in from the run of the AI module. It is a pure function:
// nothing is remembered between calls, so the chat after the screen is made again is the chat before. The chat is
// Gallito's question, what the learner wrote, each situation they turned down (with its reason) and the current one,
// then the conversation the same way, the translation, and the lines of Gallito that go with where the run is. Only
// what has been reached is shown: a result that is kept after the learner went back is not in the chat until they get
// to its step again.
//
// How it fits: CheckInPresenter calls chatOf every time it builds the state (CheckInState.chat); the check-in pages
// read the chat to find the card they show.

import com.localingo.ai.framework.RunState
import com.localingo.ai.framework.RunView
import com.localingo.ai.framework.StepId
import com.localingo.ai.framework.StepResult
import com.localingo.ai.framework.Translation
import com.localingo.controller.core.ScreenProblem

/**
 * The chat of [run]. When there is no run yet (null), it is Gallito's question followed by [before], the items of what
 * the learner chose instead of typing. [problem] is the problem of the step that is
 * due, shown last (null: none).
 */
fun chatOf(run: RunView?, before: List<ChatItem>, problem: ScreenProblem?): List<ChatItem> {
    val chat = ArrayList<ChatItem>()
    chat.add(ChatItem.Gallito(GallitoLine.ASK))
    if (run == null) {
        chat.addAll(before)
        return chat
    }
    chat.add(ChatItem.Learner(run.words))

    // The steps of the workflow, in order, and the index of the step the run is at. Every step after it has not been
    // reached. A finished run is past the last step.
    val state = run.state
    val steps = ArrayList<StepId>()
    for (workflowStep in run.workflow.steps) {
        steps.add(workflowStep.step)
    }
    val here: Int
    if (state is RunState.Working) {
        here = steps.indexOf(state.step)
    } else if (state is RunState.Waiting) {
        here = steps.indexOf(state.step)
    } else if (state is RunState.Failed) {
        here = steps.indexOf(state.step)
    } else if (state is RunState.Stopped) {
        here = steps.indexOf(state.step)
    } else {
        here = steps.size
    }

    // The step whose result waits for the learner now, or null.
    var waitingAt: StepId? = null
    if (state is RunState.Waiting) {
        waitingAt = state.step
    }

    for (index in steps.indices) {
        if (index > here) {
            break
        }
        val step = steps[index]
        // The newest result of a step is the current card while it waits, else it is approved.
        val status: CardStatus
        if (waitingAt == step) {
            status = CardStatus.CURRENT
        } else {
            status = CardStatus.APPROVED
        }

        if (step == StepId.UNDERSTAND) {
            addSituations(chat, run, status)
        } else if (step == StepId.CONVERSATION) {
            addConversations(chat, run, status)
        } else if (step == StepId.TRANSLATE) {
            addTranslation(chat, run, state, waitingAt)
        }
    }
    if (state is RunState.Done) {
        chat.add(ChatItem.Gallito(GallitoLine.PROFILE_SAVED))
    }
    if (problem != null) {
        chat.add(ChatItem.ProblemLine(problem))
    }
    return chat
}

// The situations the learner turned down (oldest first, with their reasons), then the current one with [status].
private fun addSituations(chat: ArrayList<ChatItem>, run: RunView, status: CardStatus) {
    for (rejected in run.rejections(StepId.UNDERSTAND)) {
        // A rejection of the understanding step always holds a situation.
        val output = rejected.output
        if (output is StepResult.Situation) {
            chat.add(ChatItem.Situation(output.issue, CardStatus.REJECTED, rejected.reason))
        }
    }
    val situation = run.situation
    if (situation != null) {
        chat.add(ChatItem.Situation(situation, status, null))
    }
}

// The conversations the learner turned down (oldest first, with their reasons), then the current one with [status].
private fun addConversations(chat: ArrayList<ChatItem>, run: RunView, status: CardStatus) {
    for (rejected in run.rejections(StepId.CONVERSATION)) {
        // A rejection of the conversation step always holds a conversation ("Talk").
        val output = rejected.output
        if (output is StepResult.Talk) {
            chat.add(ChatItem.ConversationCard(output.conversation, CardStatus.REJECTED, rejected.reason))
        }
    }
    val conversation = run.conversation
    if (conversation != null) {
        chat.add(ChatItem.ConversationCard(conversation, status, null))
    }
}

// The translation step in the chat: Gallito's "making the phrases" while it runs, the translation card while it waits
// for the learner ([waitingAt] is the step that waits), and Gallito's "the phrases are ready" once it is done.
private fun addTranslation(chat: ArrayList<ChatItem>, run: RunView, state: RunState, waitingAt: StepId?) {
    val translation = run.translation
    if (translation == null) {
        // The conversation was approved and the phrases are being made.
        if (state is RunState.Working && state.step == StepId.TRANSLATE) {
            chat.add(ChatItem.Gallito(GallitoLine.TRANSLATING))
        }
    } else if (waitingAt == StepId.TRANSLATE) {
        chat.add(translationCard(translation))
    } else {
        chat.add(ChatItem.Gallito(GallitoLine.PHRASES_READY))
    }
}

// The card of a translation that waits for the learner.
private fun translationCard(translation: Translation): ChatItem.Translation {
    // The main message: the simple version, when it has a text.
    val simple = versionOf(translation, "simple")
    var main: String? = null
    if (simple != null && simple.target.isNotBlank()) {
        main = simple.target
    }
    // The fuller version, when it has a text.
    val fullerVersion = versionOf(translation, "fuller")
    var fuller: String? = null
    if (fullerVersion != null && fullerVersion.target.isNotBlank()) {
        fuller = fullerVersion.target
    }
    // The labels of the simple version ("" when there is none).
    var tone = ""
    var region = ""
    if (simple != null) {
        tone = simple.tone
        region = simple.region
    }
    // How many phrases were made: the main message counts once (however many versions have a text), and each key
    // phrase with a text counts once.
    var count = 0
    for (version in translation.versions) {
        if (version.target.isNotBlank()) {
            count = 1
        }
    }
    for (phrase in translation.keyPhrases) {
        if (phrase.target.isNotBlank()) {
            count = count + 1
        }
    }
    return ChatItem.Translation(main, count, translation.safetyNote, CardStatus.CURRENT, fuller, tone, region,
        keyLinesOf(translation))
}

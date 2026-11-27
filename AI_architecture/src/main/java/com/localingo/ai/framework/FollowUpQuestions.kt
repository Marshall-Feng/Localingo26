package com.localingo.ai.framework

// FollowUpQuestions.kt
//
// What this file does: it holds the data and the rules of the follow-up question of the understanding step. The understanding step always writes its best guess of the
// situation, and may add ONE short question when it cannot tell the situation or the message. The learner answers (the
// step runs again and sees the question and the answer) or skips (the guess is shown, with no second call).
//
// How it fits: at most Workflow.followUps questions are asked in a run, and none after a skip, after a safety note or
// after the learner rejected a situation. The code enforces every one of those rules, whatever the model does
// (checkedQuestion below). A question is never asked by the small model, and an answer is never put into the profile.
// UnderstandStep.kt writes the "Follow-up" section of the user message with followUpSection; the run (Run.kt) keeps the
// questions and handles answer and skip; RunSaving.kt saves a waiting question with questionToJson.

/** One [question] the understanding step asked, and the learner's [answer]. */
data class FollowUp(val question: String, val answer: String)

/**
 * What the understanding step is told about questions: the ones already [asked] and how many it may still ask
 * ([left]). A workflow without follow-up questions passes null instead (the user message then has no "Follow-up"
 * section).
 */
data class FollowUps(val asked: List<FollowUp>, val left: Int)

/** The longest question the code accepts, in characters. A longer one is dropped: a question is one short sentence. */
internal const val MAX_QUESTION_CHARS: Int = 200

/**
 * The reply of the understanding step: the situation ([issue], the model's best guess when it asks) and the
 * [followUpQuestion], which is "" when the model has enough. A reply without the key means no question.
 */
data class UnderstandReply(val issue: ContextIssue, val followUpQuestion: String) {
    /** This reply as JSON: the situation's keys, then "follow_up_question". */
    fun toJson(): JsonObject {
        val json = issue.toJson()
        json["follow_up_question"] = followUpQuestion
        return json
    }

    companion object {
        /** Reads the reply from [json]. Throws JsonException, naming the field, for a field that is missing or wrong. */
        fun fromJson(json: JsonObject): UnderstandReply {
            val issue = ContextIssue.fromJson(json)
            val question = textOrEmpty(json.getStringOrNull("follow_up_question"))
            return UnderstandReply(issue, question)
        }
    }
}

/**
 * The question to keep from [reply], or "" when there is none or the code drops it. It is dropped when no question is
 * left ([followUps] null or none left), when the result has a safety note, when it repeats an earlier question
 * (compared without capital letters and without the spaces at either end) or when it is longer than
 * MAX_QUESTION_CHARS. Each drop of a question that was there is written to [repairs]. Nothing is invented, because the
 * reply already holds the model's best guess of the situation, which is shown instead.
 */
internal fun checkedQuestion(reply: UnderstandReply, followUps: FollowUps?, repairs: MutableList<String>): String {
    val question = reply.followUpQuestion.trim()
    if (question.isEmpty()) {
        return ""
    }
    var whyDropped: String? = null
    if (followUps == null || followUps.left <= 0) {
        whyDropped = "no question was left"
    } else if (reply.issue.safetyNote.isNotBlank()) {
        whyDropped = "the result has a safety note"
    } else if (repeatsEarlierQuestion(question, followUps.asked)) {
        whyDropped = "it repeats an earlier question"
    } else if (question.length > MAX_QUESTION_CHARS) {
        whyDropped = "it is longer than $MAX_QUESTION_CHARS characters"
    }
    if (whyDropped == null) {
        return question
    }
    repairs.add("the model asked a follow-up question but $whyDropped, so its best guess is shown")
    return ""
}

// True when [question] is the same as one of the questions [asked] before, ignoring capital letters and the spaces at
// either end.
private fun repeatsEarlierQuestion(question: String, asked: List<FollowUp>): Boolean {
    for (followUp in asked) {
        if (followUp.question.trim().equals(question, ignoreCase = true)) {
            return true
        }
    }
    return false
}

/**
 * The "Follow-up" section of the user message: how many questions the step may still ask, then each question already
 * asked with the learner's answer, numbered from 1. A line break inside a question or an answer is folded onto one
 * line, so each one stays a single line.
 */
internal fun followUpSection(followUps: FollowUps): MessageSection {
    val lines = ArrayList<String>()
    lines.add("Questions left: ${followUps.left}")
    for (index in followUps.asked.indices) {
        val followUp = followUps.asked[index]
        val number = index + 1
        lines.add("Asked $number: ${foldOntoOneLine(followUp.question)}")
        lines.add("Answer $number: ${foldOntoOneLine(followUp.answer)}")
    }
    return MessageSection("Follow-up", lines.joinToString("\n"))
}

// [text] without spaces at either end, with every line break (and the spaces around it) made one space. "\R" matches
// any kind of line break.
private fun foldOntoOneLine(text: String): String {
    return text.trim().replace(Regex("\\s*\\R\\s*"), " ")
}

/**
 * A question that waits for the learner, as saved JSON: the question, its number, how many may be asked, and the draft
 * situation.
 */
internal fun questionToJson(question: StepResult.Question): JsonObject {
    val json: JsonObject = LinkedHashMap()
    json["question"] = question.question
    json["number"] = question.number.toLong()
    json["of"] = question.of.toLong()
    json["draft"] = question.draft.toJson()
    return json
}

/** The waiting question read back from saved [json]. Throws JsonException, naming the field, when one is wrong. */
internal fun questionFromJson(json: JsonObject): StepResult.Question {
    val draft = ContextIssue.fromJson(json.getObject("draft"))
    val question = json.getString("question")
    val number = json["number"]
    if (number !is Number) {
        throw JsonException("\"question.number\" must be a number")
    }
    val of = json["of"]
    if (of !is Number) {
        throw JsonException("\"question.of\" must be a number")
    }
    return StepResult.Question(draft, question, number.toInt(), of.toInt())
}

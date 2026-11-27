package com.localingo.ai.bert

// UnderstandByLabels.kt
//
// What this file does: it runs the understanding step on the small model. The encoder turns the learner's words, and a
// few short descriptions of every situation, every kind of problem and every unsafe topic, into meaning vectors; the
// descriptions closest to the words win ("zero-shot": nothing was trained on this task). The result is the same
// situation (ContextIssue) that a writer makes, built from reviewed template sentences in the learner's own language
// (templates.json), and the learner confirms it as always.
//
// Safety first, then accuracy: this code never writes a safety note in its own words and never decides that an input
// is safe to skip care. A flagged input, an input it is unsure about, a learner language without templates, a text
// longer than the model's window, an engine failure and a rejection all hand over to the writer (HandOver). Only when
// no writer can take the step (mustAnswer) are the reviewed templates used: the safety template for a flagged input,
// the general templates for an unsure one.
//
// How it fits: BertUnderstander calls understandByLabels for every understanding step that runs on the small model.

import com.localingo.ai.framework.ContextIssue
import com.localingo.ai.framework.JsonObject
import com.localingo.ai.framework.Profile
import com.localingo.ai.framework.valueAtPath

/**
 * One situation the learner's words are compared with: its [key], its [descriptions], the [sentence] that becomes the
 * situation's context, the [short] form for "I guessed ...", and whether it is one of the built-in situations
 * ([builtIn]) or comes from the learner's profile (a role or a place).
 */
private class SituationLabel(
    val key: String,
    val descriptions: List<String>,
    val sentence: String,
    val short: String,
    val builtIn: Boolean,
)

/** A label's key and its score, for sorting the labels by score. */
private class LabelScore(val key: String, val score: Double)

/**
 * Understands [input] for the learner of [profile], and gives back the result or a handover.
 * - [rejected] are the results the learner turned down. When a writer can take over, it does (it can use the learner's
 *   reason); when none can, their situations and main kinds of problem are left out, so the answer is a different one
 *   (while something else is left).
 * - [mustAnswer] is true when no writer can take the step over: an unsure input then gets the general templates and a
 *   flagged one the safety template, and the answer is never a HandOver.
 * - The labels are those of [labels], the sentences those of [templates]; the learner's own roles, and places (only
 *   when the learner agreed to the place profile), are added as situations.
 * - [encoder] makes the vectors; [vectors] keeps the label vectors.
 * It never throws because of the input; an engine failure is for the caller to catch and hand over.
 */
fun understandByLabels(
    input: String,
    profile: Profile,
    rejected: List<ContextIssue>,
    encoder: EncoderModel,
    vectors: LabelVectors,
    labels: UnderstandingLabels,
    templates: UnderstandingTemplates,
    mustAnswer: Boolean,
): UnderstandingResult {
    // 0. The learner turned down an earlier answer. A small model cannot use the learner's reason, a writer can: when
    // one can take the step over, it does.
    if (rejected.isNotEmpty() && !mustAnswer) {
        return UnderstandingResult.HandOver("the learner turned down an earlier answer, so the language model tries")
    }
    // 1. The learner's language must have templates: the sentences the learner reads come from them.
    val code = templates.codeOf(profile.preferredLanguage)
    if (code == null) {
        return UnderstandingResult.HandOver(
            "there are no templates for the learner's language (${profile.preferredLanguage})")
    }
    val set = templates.set(code)
    // 2. The text must fit the model's window.
    val tokens = encoder.tokenCount(input)
    if (tokens > encoder.maxTokens()) {
        return UnderstandingResult.HandOver(
            "the input has $tokens tokens, more than the model reads (${encoder.maxTokens()})")
    }

    // The situations: the built-in ones, then the learner's roles and (with consent) places.
    val situations = situationsFor(profile, labels, set)

    // All the vectors in one go: every description (the known ones come from the cache), then the input.
    val descriptions = ArrayList<String>()
    for (situation in situations) {
        descriptions.addAll(situation.descriptions)
    }
    for (list in labels.issues.values) {
        descriptions.addAll(list)
    }
    for (list in labels.safety.values) {
        descriptions.addAll(list)
    }
    val labelVectors = vectors.of(descriptions)
    val inputVector = encoder.embed(listOf(input.trim()))[0]

    // The score of every label. A situation key that appears twice keeps its first place and its last score, as a map
    // does.
    val situationScores = LinkedHashMap<String, Double>()
    for (situation in situations) {
        situationScores[situation.key] = scoreOf(inputVector, situation.descriptions, labelVectors)
    }
    val issueScores = LinkedHashMap<String, Double>()
    for (entry in labels.issues.entries) {
        // A kind of problem with no description is not a candidate.
        if (entry.value.isNotEmpty()) {
            issueScores[entry.key] = scoreOf(inputVector, entry.value, labelVectors)
        }
    }
    val safetyScores = LinkedHashMap<String, Double>()
    for (entry in labels.safety.entries) {
        safetyScores[entry.key] = scoreOf(inputVector, entry.value, labelVectors)
    }
    val scores: JsonObject = LinkedHashMap()
    scores["situation"] = topScores(situationScores)
    scores["issue"] = topScores(issueScores)
    scores["safety"] = topScores(safetyScores)
    val thresholds = labels.thresholds

    // 3. The safety screen, before anything else is decided. A safety label at or above its threshold, or above the
    // best situation, hands over. The highest such label is named (the first one, when two are equal).
    val bestSituationScore = highest(situationScores.values)
    var flagged: Map.Entry<String, Double>? = null
    for (entry in safetyScores.entries) {
        val isFlagged = entry.value >= thresholds.safety || entry.value > bestSituationScore
        if (isFlagged && (flagged == null || flagged.value < entry.value)) {
            flagged = entry
        }
    }
    if (flagged != null) {
        if (!mustAnswer) {
            val text = "the safety screen flagged \"${flagged.key}\" (${roundTo3(flagged.value)})"
            return UnderstandingResult.HandOver(text, scores)
        }
        // No writer can take over: the reviewed template is the answer, and its safety note makes the check-in wait, as
        // every safety note does.
        val safeIssue = ContextIssue(set.fill("unsure"), input.trim(), set.issue.getValue("other"), listOf("other"),
            emptyList(), set.fill("safety"))
        return UnderstandingResult.Understood(safeIssue, scores)
    }

    // 4. The situation: the best one that was not turned down, by a clear margin.
    val turnedDownContexts = HashSet<String>()
    for (issue in rejected) {
        turnedDownContexts.add(issue.context)
    }
    var allowed = ArrayList<SituationLabel>()
    for (situation in situations) {
        if (situation.sentence !in turnedDownContexts) {
            allowed.add(situation)
        }
    }
    // When every situation was turned down: with no writer to take over, all of them may be used again.
    if (allowed.isEmpty() && mustAnswer) {
        allowed = ArrayList(situations)
    }
    // Sort from the highest score to the lowest. The sort is "stable": situations with equal scores keep their order.
    allowed.sortByDescending { situation -> situationScores.getValue(situation.key) }
    var best: SituationLabel? = null
    var bestScore = 0.0
    var secondScore = 0.0
    if (allowed.size >= 1) {
        best = allowed[0]
        bestScore = situationScores.getValue(allowed[0].key)
    }
    if (allowed.size >= 2) {
        secondScore = situationScores.getValue(allowed[1].key)
    }
    val situationSure = best != null && bestScore >= thresholds.situation &&
        bestScore - secondScore >= thresholds.situationMargin

    // 5. The kinds of problem: the best one that was not turned down, plus the second when it is almost as good.
    val turnedDownIssues = HashSet<String>()
    for (issue in rejected) {
        if (issue.issueTypes.isNotEmpty()) {
            turnedDownIssues.add(issue.issueTypes[0])
        }
    }
    var issueRanked = ArrayList<LabelScore>()
    for (entry in issueScores.entries) {
        if (entry.key !in turnedDownIssues) {
            issueRanked.add(LabelScore(entry.key, entry.value))
        }
    }
    if (issueRanked.isEmpty() && mustAnswer) {
        issueRanked = ArrayList()
        for (entry in issueScores.entries) {
            issueRanked.add(LabelScore(entry.key, entry.value))
        }
    }
    issueRanked.sortByDescending { label -> label.score }
    var issueBest: LabelScore? = null
    if (issueRanked.isNotEmpty()) {
        issueBest = issueRanked[0]
    }
    val issueSure = issueBest != null && issueBest.score >= thresholds.issue
    if ((!situationSure || !issueSure) && !mustAnswer) {
        val why: String
        if (!situationSure) {
            why = "the situation is not clear (best ${roundTo3(bestScore)}, next ${roundTo3(secondScore)})"
        } else {
            var issueBestScore = 0.0
            if (issueBest != null) {
                issueBestScore = issueBest.score
            }
            why = "the kind of problem is not clear (best ${roundTo3(issueBestScore)})"
        }
        return UnderstandingResult.HandOver(why, scores)
    }

    // 6. Assembly from the templates; the learner's own words stay as they wrote them. issueSure and situationSure
    // were made from the null checks of issueBest and best, so the compiler knows those are not null below.
    val kinds = ArrayList<String>()
    if (issueSure) {
        kinds.add(issueBest.key)
        // The second kind is named too when it is above its threshold and close to the best.
        if (issueRanked.size >= 2) {
            val second = issueRanked[1]
            if (second.score >= thresholds.issue && issueBest.score - second.score <= thresholds.issueSecondMargin) {
                kinds.add(second.key)
            }
        }
    } else {
        kinds.add("other")
    }
    val context: String
    if (situationSure) {
        context = best.sentence
    } else {
        context = set.fill("unsure")
    }
    val assumptions = ArrayList<String>()
    if (situationSure) {
        // A built-in situation, or one that won by a small margin, is a guess the learner may correct.
        if (best.builtIn || bestScore - secondScore < thresholds.situationMargin * 2) {
            assumptions.add(set.fill("guess", "situation" to best.short))
        }
    } else {
        assumptions.add(set.fill("not_sure"))
    }
    assumptions.add(set.fill("own_words"))
    val issueSentences = ArrayList<String>()
    for (kind in kinds) {
        issueSentences.add(set.issue.getValue(kind))
    }
    val issue = issueSentences.joinToString(" ")
    return UnderstandingResult.Understood(ContextIssue(context, input.trim(), issue, kinds, assumptions, ""), scores)
}

// The situations the learner's words are compared with: the built-in ones of [labels] (with their sentences from
// [set]), then the learner's roles, then (only when the learner agreed to the place profile) their places. A role's or
// a place's description is its own text.
private fun situationsFor(profile: Profile, labels: UnderstandingLabels, set: TemplateSet): List<SituationLabel> {
    val situations = ArrayList<SituationLabel>()
    for (entry in labels.situations.entries) {
        val key = entry.key
        situations.add(SituationLabel(key, entry.value, set.situation.getValue(key), set.situationShort.getValue(key),
            true))
    }

    // The learner's roles, for example "line cook" at "a restaurant".
    val roles = profile.json.valueAtPath("identity.roles")
    if (roles is List<*>) {
        for (role in roles) {
            if (role !is Map<*, *>) {
                continue
            }
            val name = trimmedText(role["role"])
            if (name.isEmpty()) {
                continue
            }
            val where = trimmedText(role["where"])
            val description: String
            val sentence: String
            val short: String
            if (where.isEmpty()) {
                description = "at work, as $name"
                sentence = set.fill("role", "role" to name)
                short = set.fill("role_short", "role" to name)
            } else {
                description = "at $where, as $name"
                sentence = set.fill("role_where", "where" to where, "role" to name)
                short = set.fill("role_where_short", "where" to where, "role" to name)
            }
            situations.add(SituationLabel("role:$name", listOf(description), sentence, short, false))
        }
    }

    // The learner's places, only with their consent to the place profile.
    if (profile.json.valueAtPath("data_sources.location_profile") == true) {
        val places = profile.json.valueAtPath("daily_life.recurring_places")
        if (places is List<*>) {
            for (place in places) {
                if (place !is Map<*, *>) {
                    continue
                }
                val type = trimmedText(place["type"])
                if (type.isNotEmpty()) {
                    situations.add(SituationLabel("place:$type", listOf(type), set.fill("place", "place" to type),
                        set.fill("place_short", "place" to type), false))
                }
            }
        }
    }
    return situations
}

// [value] without spaces at either end when it is a text, else "".
private fun trimmedText(value: Any?): String {
    if (value is String) {
        return value.trim()
    }
    return ""
}

// A label's score: the highest cosine between the input's vector and the vector of any of its [descriptions] (0 for a
// label with no description). maxOf is used so that a "not a number" result is kept, as it always was.
private fun scoreOf(input: FloatArray, descriptions: List<String>, vectors: Map<String, FloatArray>): Double {
    if (descriptions.isEmpty()) {
        return 0.0
    }
    var best = cosine(input, vectors.getValue(descriptions[0])).toDouble()
    for (index in 1 until descriptions.size) {
        val score = cosine(input, vectors.getValue(descriptions[index])).toDouble()
        best = maxOf(best, score)
    }
    return best
}

// The highest of [values], or 0 when there are none. maxOf keeps a "not a number" result, as it always was.
private fun highest(values: Collection<Double>): Double {
    var result: Double? = null
    for (value in values) {
        if (result == null) {
            result = value
        } else {
            result = maxOf(result, value)
        }
    }
    if (result == null) {
        return 0.0
    }
    return result
}

// [value] rounded to 3 places, for the reasons a step hands over with.
private fun roundTo3(value: Double): Double {
    return Math.round(value * 1000) / 1000.0
}

// The 3 highest entries of [scores], as a JSON object with the numbers rounded to 4 places. Entries with equal scores
// keep their order (the sort is stable).
private fun topScores(scores: Map<String, Double>): JsonObject {
    val ranked = ArrayList<LabelScore>()
    for (entry in scores.entries) {
        ranked.add(LabelScore(entry.key, entry.value))
    }
    ranked.sortByDescending { label -> label.score }
    val top: JsonObject = LinkedHashMap()
    for (index in 0 until minOf(3, ranked.size)) {
        top[ranked[index].key] = Math.round(ranked[index].score * 10000) / 10000.0
    }
    return top
}

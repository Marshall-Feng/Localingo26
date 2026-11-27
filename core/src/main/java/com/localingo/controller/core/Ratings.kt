package com.localingo.controller.core

// Ratings.kt
//
// What this file does: it holds the one question of the study, "How well does this fit your life?": the prompt the
// screens show, and the rules they share. A learner may rate a conversation (a check-in's practice conversation) and a
// phrase set (the set of a place practice) from 1 ("Not at all") to 4 ("Very well"), or skip. It is always optional:
// it never blocks anything, a skip saves nothing and hides the question for the visit, an answer stays chosen until
// the learner leaves the page, a new answer replaces the old one of the same thing, and a second tap on the chosen
// answer takes the rating back.
//
// How it fits: the presenters of the new phrases, the practice and the place phrases make a RatingPrompt and save the
// answer here; the saved data keeps the RatingRecord (model/app/RatingRecord.kt). The words are in strings_rating.xml.

import com.localingo.model.app.AppStore
import com.localingo.model.app.RATING_MAX
import com.localingo.model.app.RATING_MIN
import com.localingo.model.app.RatingKind
import com.localingo.model.app.RatingRecord

/**
 * The question for one thing that can be rated: what it is ([kind], [sourceId]), the [label] My data shows ("the
 * conversation's title", "gym"), and the rating given so far ([current], null when none): a screen that asks again
 * shows it chosen.
 */
data class RatingPrompt(val kind: RatingKind, val sourceId: String, val label: String, val current: Int?)

/**
 * The rating of the answer drawn at [index] (0 is the first, "Not at all"): the screens draw the four answers in order
 * and never count themselves.
 */
fun ratingOfAnswer(index: Int): Int {
    return RATING_MIN + index
}

/** The index of the answer to draw as chosen for the rating given so far ([current]), or null when none is chosen. */
fun answerOfRating(current: Int?): Int? {
    if (current == null) {
        return null
    }
    return current - RATING_MIN
}

/** The prompt for [kind] and [sourceId], with the rating [store] holds for it. [label] is what My data shows. */
fun ratingPromptFor(store: AppStore, kind: RatingKind, sourceId: String, label: String): RatingPrompt {
    var current: Int? = null
    val saved = store.ratingOf(kind, sourceId)
    if (saved != null) {
        current = saved.rating
    }
    return RatingPrompt(kind, sourceId, label, current)
}

/**
 * Saves the answer [rating] to [prompt], in [language], dated by the clock of [services]. A number outside RATING_MIN
 * to RATING_MAX is refused: nothing is saved and false is given back. The rating of the same thing, if there is one, is
 * replaced.
 */
fun saveRating(services: AppServices, prompt: RatingPrompt, language: String, rating: Int): Boolean {
    if (rating < RATING_MIN || rating > RATING_MAX) {
        return false
    }
    val record = RatingRecord(prompt.kind, prompt.sourceId, prompt.label, language, services.today(), rating)
    services.store.putRating(record)
    return true
}

/**
 * True when the answer [rating] is the one already given to [prompt]: a second tap on the chosen answer takes the rating
 * back (review: "can only select, but not deselect"). Then the rating of [prompt] is removed
 * from the store of [services], and nothing else is saved.
 */
fun takeBackRating(services: AppServices, prompt: RatingPrompt, rating: Int): Boolean {
    if (prompt.current == null || prompt.current != rating) {
        return false
    }
    services.store.removeRating(prompt.kind, prompt.sourceId)
    return true
}

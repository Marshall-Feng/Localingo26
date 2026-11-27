package com.localingo.model.app

// Review.kt
//
// What this file does: it holds the rules of the spaced review, as pure functions of phrases and a day (no clock, no
// file, no screen). Every kept phrase is a card. A card is in a Leitner box from 1 to 5 and comes back after 1, 2, 4, 7
// or 14 days; "Got it" moves it up one box and "Again" back to box 1. A phrase that was never reviewed is in box 1 and
// due on the day it was kept.
//
// How it fits: the mark lives on the phrase (PhraseItem.review, PhraseItem.kt); the review round that asks the cards is
// in the controller (the review presenters); Today shows when the next review is; the export counts the boxes.

import java.time.LocalDate

/** The days until a card comes back, for the boxes 1 to 5 (the card of box 3 comes back after 4 days). The one place to change the spacing. */
val REVIEW_DAYS: List<Int> = listOf(1, 2, 4, 7, 14)

/** The most cards of one round: a learner who comes back after two weeks is not handed forty cards at once. */
const val ROUND_SIZE: Int = 10

/** The box [phrase] is in: its mark's, or box 1 for a phrase that was never reviewed. */
fun reviewBoxOf(phrase: PhraseItem): Int {
    val mark = phrase.review
    if (mark == null) {
        return 1
    }
    return mark.box
}

/**
 * The day [phrase] is due: its mark's, or (when it was never reviewed) the day it was kept, which for a phrase kept
 * before that was saved is the day it was drafted.
 */
fun reviewDueOf(phrase: PhraseItem): LocalDate {
    val mark = phrase.review
    if (mark == null) {
        return phrase.keptOrAddedAt.toLocalDate()
    }
    return mark.due
}

/**
 * [phrase] after the learner answered it on [today]. "Got it" ([gotIt] true) moves it up one box (box 5 stays in 5),
 * and it is due after the days of its new box; "Again" moves it to box 1, due tomorrow. A phrase that was never reviewed
 * counts as box 1.
 */
fun answeredPhrase(phrase: PhraseItem, gotIt: Boolean, today: LocalDate): PhraseItem {
    var box = 1
    if (gotIt) {
        box = minOf(reviewBoxOf(phrase) + 1, REVIEW_BOXES)
    }
    // The days of box number "box" are at position box - 1 of REVIEW_DAYS.
    val due = today.plusDays(REVIEW_DAYS[box - 1].toLong())
    return phrase.copy(review = ReviewMark(box, due))
}

/**
 * The cards due on [today] or before, in the order of a round: the oldest due day first, then the day the phrase was
 * kept, then its id (so the order never depends on the order of the file). Only kept phrases are cards. The list is
 * not cut: a round takes the first ROUND_SIZE.
 */
fun dueCards(phrases: List<PhraseItem>, today: LocalDate): List<PhraseItem> {
    val cards = ArrayList<PhraseItem>()
    for (phrase in phrases) {
        if (phrase.status == PhraseStatus.KEPT && !reviewDueOf(phrase).isAfter(today)) {
            cards.add(phrase)
        }
    }
    cards.sortWith(Comparator { first, second ->
        val byDue = reviewDueOf(first).compareTo(reviewDueOf(second))
        if (byDue != 0) {
            byDue
        } else {
            val byKept = first.keptOrAddedAt.compareTo(second.keptOrAddedAt)
            if (byKept != 0) {
                byKept
            } else {
                first.id.compareTo(second.id)
            }
        }
    })
    return cards
}

/**
 * The earliest day after [today] on which a kept phrase is due, or null when no kept phrase is due later (none is kept,
 * or all are due now).
 */
fun nextReviewDay(phrases: List<PhraseItem>, today: LocalDate): LocalDate? {
    var earliest: LocalDate? = null
    for (phrase in phrases) {
        if (phrase.status != PhraseStatus.KEPT) {
            continue
        }
        val due = reviewDueOf(phrase)
        if (due.isAfter(today) && (earliest == null || due < earliest)) {
            earliest = due
        }
    }
    return earliest
}

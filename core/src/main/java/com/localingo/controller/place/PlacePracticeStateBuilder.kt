package com.localingo.controller.place

// PlacePracticeStateBuilder.kt
//
// What this file does: it builds the PlacePracticeState of a visit to a place: the things the learner may do there
// (from the place's saved interactions), the phrases and the position, what "Hear it" can do, and whether the setup or
// Settings can help. These are pure functions of the app services and of what the presenter keeps; they change
// nothing.
//
// How it fits: PlacePracticePresenter calls placePracticeStateOf every time something changes, and starts with
// emptyPlacePracticeState before the visit is loaded.

import com.localingo.ai.framework.StepId
import com.localingo.controller.checkin.Busy
import com.localingo.controller.core.AppServices
import com.localingo.controller.core.RatingPrompt
import com.localingo.controller.core.ScreenProblem
import com.localingo.controller.core.ScreenProblemKind
import com.localingo.controller.core.VoiceStatus
import com.localingo.model.app.PhraseItem
import com.localingo.model.app.highlightsForActiveLanguage

/**
 * Everything the presenter keeps about a visit, which the state is built from. [page] to [rating] are explained on
 * PlacePracticeState; [voiceTag] is the language tag of the shown phrase (or of the active language when none is
 * shown).
 */
internal class VisitFacts(
    val type: String,
    val page: PlacePage,
    val busy: Busy?,
    val problem: ScreenProblem?,
    val phrases: List<PhraseItem>,
    val index: Int,
    val open: Boolean,
    val note: String,
    val rehearsal: Rehearsal?,
    val summary: PlaceSummary?,
    val voiceTag: String?,
    val rating: RatingPrompt?,
)

/** The state of the visit described by [facts], with what the app [services] know now. */
internal fun placePracticeStateOf(services: AppServices, facts: VisitFacts): PlacePracticeState {
    // "Hear it": shown only with a language tag; the phone says whether it can speak it and whether it is starting.
    val tag = facts.voiceTag
    var voiceAvailable = false
    var voiceStarting = false
    if (tag != null) {
        voiceAvailable = services.speaker.available(tag)
        voiceStarting = services.speaker.status(tag) == VoiceStatus.STARTING
    }

    // No model can write the phrases: the question card offers the setup before a choice. Only the first page says
    // it, and only while nothing runs or failed: a visit that is under way has a model.
    val needsSetup = facts.page == PlacePage.CHOOSE && facts.busy == null && facts.problem == null &&
        !services.models.canRun(StepId.PHRASE_SET)

    // A refused key and an unknown or missing model are mended in the setup.
    var setupHelps = false
    val problem = facts.problem
    if (problem != null) {
        val kind = problem.kind
        setupHelps = kind == ScreenProblemKind.KEY_REJECTED || kind == ScreenProblemKind.NOT_FOUND ||
            kind == ScreenProblemKind.NOT_READY
    }

    return PlacePracticeState(
        type = facts.type,
        page = facts.page,
        choices = choicesOf(services, facts.type),
        busy = facts.busy,
        problem = facts.problem,
        phrases = facts.phrases,
        index = facts.index,
        open = facts.open,
        note = facts.note,
        rehearsal = facts.rehearsal,
        summary = facts.summary,
        voiceTag = tag,
        voiceAvailable = voiceAvailable,
        voiceStarting = voiceStarting,
        rating = facts.rating,
        needsSetup = needsSetup,
        setupHelps = setupHelps,
        // The switch "Use the internet" is off: an unreachable model offers Settings, as the check-in does.
        internetOff = !services.store.settings.internetAllowed,
        // The keyword colors: the learner's kept phrases inside a phrase of the place, the learned words in its meaning.
        highlights = highlightsForActiveLanguage(services.store),
    )
}

/** The state before the visit to the kind of place [type] is loaded: the first page, with nothing on it. */
internal fun emptyPlacePracticeState(type: String): PlacePracticeState {
    return PlacePracticeState(
        type = type,
        page = PlacePage.CHOOSE,
        choices = emptyList(),
        busy = null,
        problem = null,
        phrases = emptyList(),
        index = 0,
        open = false,
        note = "",
        rehearsal = null,
        summary = null,
        voiceTag = null,
        voiceAvailable = false,
        voiceStarting = false,
        rating = null,
        needsSetup = false,
        setupHelps = false,
        internetOff = false,
    )
}

// The choices of "What fits today?" for the kind of place [type]: one for each thing the learner does there, or the
// general one when the place lists none. No choice at all when there is no profile or the place is not in it.
private fun choicesOf(services: AppServices, type: String): List<PlaceChoice> {
    val choices = ArrayList<PlaceChoice>()
    val profile = services.store.profile
    if (profile == null) {
        return choices
    }
    val entry = placeEntry(profile, type)
    if (entry == null) {
        return choices
    }
    for (text in interactionsOf(entry)) {
        choices.add(PlaceChoice.Interaction(text))
    }
    if (choices.isEmpty()) {
        choices.add(PlaceChoice.General)
    }
    return choices
}

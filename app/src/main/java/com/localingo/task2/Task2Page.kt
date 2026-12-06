package com.localingo.task2

// Task2Page.kt
//
// What this file does: it is the page of Task 2, phrases at a place (Storyboard 2: Sam at the gym). It shows the
// visit to the gym one step at a time, with the step change between steps:
//  1. "At the gym? What fits today?" (ChooseStep.kt);
//  2. Gallito writes three phrases (WritingStep.kt), with the scripted AI;
//  3. the set, "Practice these" or "Different ones" (OverviewStep.kt);
//  4. the phrases one at a time, "Keep it" or "Skip" (PhraseStep.kt);
//  5. what was kept, and "Done" (DoneStep.kt).
// "Not today" on the first step ends the visit early. What the visit remembers and what each tap does
// are in PlaceVisit.kt; this file connects them to the steps.
//
// How it fits: MainActivity opens it once the gym is saved (Settings > Place profile > Where you are): from Today's
// gym chip or from the notification "1 new card". Back goes one step back inside the visit (PageBackHandler), else to
// Today; "Not today" runs onNotToday and "Done" runs onLeave (both straight to Today; after "Not today" the
// notification waits there again). The page is one stage card (ui/StageCard.kt) with the window's Gallito standing in
// the middle of its top edge, as on the old app's place pages; each step writes his mood and marks the key his hint
// points at. A step that is leaving writes his mood into a holder nobody reads and marks its key on a stage nobody
// draws, so only the shown step moves him.

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.localingo.PageBack
import com.localingo.PageBackHandler
import com.localingo.R
import com.localingo.animation.StepChange
import com.localingo.gallito.GallitoMood
import com.localingo.gallito.GallitoStage
import com.localingo.gallito.rememberGallitoStage
import com.localingo.stories.Phrase
import com.localingo.stories.Task2Story
import com.localingo.ui.PERCH_MIDDLE
import com.localingo.ui.StageCard

/**
 * The Task 2 page: a visit to the gym. [gallito] is the window's Gallito stage and [gallitoMood] his mood holder. The
 * header's back key runs [onBack] (as the back gesture: one step back inside
 * the visit through [pageBack], else to Today); "Not today", the early end, runs [onNotToday], and "Done", the key that
 * finishes the task, runs [onLeave] (both straight to Today). Gives back nothing.
 */
@Composable
fun Task2Page(
    gallito: GallitoStage,
    gallitoMood: MutableState<GallitoMood>,
    pageBack: PageBack,
    onBack: () -> Unit,
    onNotToday: () -> Unit,
    onLeave: () -> Unit,
) {
    // The visit, made once while the page is shown; the screen it shows now.
    val visit: PlaceVisit = remember { PlaceVisit() }
    val screen: VisitScreen = visit.screen.value

    // The demo's place in the phone's language ("gym", "gimnasio").
    val placeName: String = stringResource(R.string.place_gym)

    // Back steps back inside the visit while there is a step to go back to; on the question and on the end it goes to
    // Today.
    PageBackHandler(pageBack = pageBack, enabled = visit.canStepBack()) {
        visit.stepBack()
    }

    // While Gallito writes: ask the scripted AI for a set, then show it. Leaving the step (Back) stops the asking.
    if (screen.step == VisitStep.WRITING) {
        LaunchedEffect(screen) {
            visit.writeSet()
        }
    }

    // A step that is leaving writes Gallito's mood into a holder nobody reads and marks its key on a stage nobody
    // draws, so only the shown step moves him.
    val unusedMood: MutableState<GallitoMood> = remember { mutableStateOf(GallitoMood.IDLE) }
    val unusedStage: GallitoStage = rememberGallitoStage()

    // The page's card on the living stage, with Gallito in the middle of its top edge (the old app's task perch); he
    // hops in place at every new screen of the visit (each phrase too).
    StageCard(gallito = gallito, perchAlong = PERCH_MIDDLE, step = screen) {
        // The step shown now, moved in with the step change. Each step gets what it shows and what its taps do.
        StepChange(
            step = screen,
            back = visit.movedBack.value,
            modifier = Modifier.fillMaxSize(),
        ) { shown: VisitScreen ->
            // The shown step writes Gallito's mood and marks his hint's key; a leaving step uses the unused ones.
            var stepMood: MutableState<GallitoMood> = unusedMood
            var stepStage: GallitoStage = unusedStage
            if (shown == screen) {
                stepMood = gallitoMood
                stepStage = gallito
            }
            when (shown.step) {
                VisitStep.CHOOSE -> ChooseStep(
                    gallito = stepStage,
                    gallitoMood = stepMood,
                    laterVisit = shown.laterVisit,
                    placeName = placeName,
                    choices = Task2Story.choices,
                    onChoose = { chosen: String -> visit.choose(shown, chosen) },
                    onNotToday = onNotToday,
                    onBack = onBack,
                )
                VisitStep.WRITING -> WritingStep(
                    gallitoMood = stepMood,
                    placeName = placeName,
                    onBack = onBack,
                    choice = visit.chosen(),
                )
                VisitStep.OVERVIEW -> OverviewStep(
                    gallito = stepStage,
                    gallitoMood = stepMood,
                    laterVisit = shown.laterVisit,
                    placeName = placeName,
                    phrases = visit.phrases(),
                    hasAnotherSet = visit.hasAnotherSet(),
                    onPracticeThese = { visit.practiceThese(shown) },
                    onDifferentOnes = { visit.differentOnes(shown) },
                    onBack = onBack,
                )
                VisitStep.PHRASE -> {
                    val phrases: List<Phrase> = visit.phrases()
                    // The phrase of this screen (there is always one: the PHRASE step opens only on a set).
                    if (shown.phraseIndex < phrases.size) {
                        PhraseStep(
                            gallito = stepStage,
                            gallitoMood = stepMood,
                            laterVisit = shown.laterVisit,
                            placeName = placeName,
                            phrase = phrases[shown.phraseIndex],
                            position = shown.phraseIndex,
                            count = phrases.size,
                            onKeep = { visit.keep(shown) },
                            onSkip = { visit.skip(shown) },
                            onBack = onBack,
                        )
                    }
                }
                VisitStep.DONE -> DoneStep(
                    gallito = stepStage,
                    gallitoMood = stepMood,
                    placeName = placeName,
                    count = visit.phrases().size,
                    kept = visit.keptPhrases(),
                    onDone = onLeave,
                    onBack = onBack,
                )
            }
        }
    }
}

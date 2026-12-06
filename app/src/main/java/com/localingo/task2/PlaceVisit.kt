package com.localingo.task2

// PlaceVisit.kt
//
// What this file does: it keeps what one visit to the gym remembers and decides what each tap does. A visit goes
// through five steps:
//  1. CHOOSE: "What fits today?" Sam picks "Chat with friends" or "Ask about machines".
//  2. WRITING: Gallito thinks while the scripted AI writes a set of three phrases for that choice.
//  3. OVERVIEW: the set waits for Sam's yes: "Practice these", or "Different ones" for another set.
//  4. PHRASE: the phrases one at a time, "Keep it" or "Skip" for each.
//  5. DONE: what was kept.
// Back goes one step back (see stepBack). Each tap names the screen it was made on ([from]): a tap on a screen that is
// already leaving (during the step change) does nothing, so a quick second tap never answers the next phrase too.
// Each screen also says whether the visit has shown its step before, so Gallito knows how long to wait before his hint
// (VisitMood.kt). Nothing is saved: the visit is forgotten when the page closes.
//
// How it fits: Task2Page makes one PlaceVisit, draws the step that is current, gives each tap to a function here, and
// asks writeSet while the step is WRITING. The sets come from stories/Task2Story.kt through FakeAi.

import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.snapshots.SnapshotStateList
import com.localingo.fakeai.FakeAi
import com.localingo.stories.AiReply
import com.localingo.stories.Phrase
import com.localingo.stories.PhraseSet
import com.localingo.stories.Task2Story

/** The steps of a visit, in order (see the top of this file). */
enum class VisitStep {
    CHOOSE,
    WRITING,
    OVERVIEW,
    PHRASE,
    DONE,
}

/**
 * One screen of the visit: its [step] and, on the PHRASE step, which phrase it shows ([phraseIndex], 0 for the first;
 * 0 on the other steps). [laterVisit] is true when the visit has shown this step before (on the PHRASE step: this
 * phrase of the set; Gallito's hint then waits longer). The step change moves to a new screen whenever this value
 * changes.
 */
data class VisitScreen(
    val step: VisitStep,
    val phraseIndex: Int,
    val laterVisit: Boolean,
)

/** What one visit to the gym remembers, and what each tap does. Made once by Task2Page. */
class PlaceVisit {

    /** The screen shown now. The visit starts with the question "What fits today?", shown for the first time. */
    val screen: MutableState<VisitScreen> = mutableStateOf(
        VisitScreen(step = VisitStep.CHOOSE, phraseIndex = 0, laterVisit = false),
    )

    /** Whether the last change of screen was a step back (the step change then slides the other way). */
    val movedBack: MutableState<Boolean> = mutableStateOf(false)

    /** The set of phrases shown now, or null before Gallito wrote the first one. */
    val phraseSet: MutableState<PhraseSet?> = mutableStateOf(null)

    /** For each phrase answered so far, in order: true for "Keep it", false for "Skip". */
    val keptAnswers: SnapshotStateList<Boolean> = mutableStateListOf()

    // What Sam picked on the question ("Chat with friends" or "Ask about machines"); "" before.
    private var choice: String = ""

    // The story's sets for that choice, and the scripted AI that gives them one after another.
    private var storySets: List<AiReply> = emptyList()
    private var fakeAi: FakeAi? = null

    // How many sets Gallito has written in this visit.
    private var setsWritten: Int = 0

    // The steps the visit has shown so far (it starts on the question), so a later visit of a step is known. The
    // phrase pages count one by one: each phrase of the set shown is its own first visit (the phrases' places in the
    // set, from 0; a new set starts with none).
    private val shownSteps: HashSet<VisitStep> = hashSetOf(VisitStep.CHOOSE)
    private val shownPhrases: HashSet<Int> = hashSetOf()

    /**
     * The question's choice [chosen] was tapped on the screen [from]: the scripted AI of that choice starts, and
     * Gallito writes.
     */
    fun choose(from: VisitScreen, chosen: String) {
        if (!isShown(from)) {
            return
        }
        // The story of the chosen kind of talk; a new AI, so the visit starts with that story's first set.
        choice = chosen
        if (chosen == Task2Story.chatWithFriends.title) {
            storySets = Task2Story.chatReplies
        } else {
            storySets = Task2Story.machineReplies
        }
        fakeAi = FakeAi(storySets)
        setsWritten = 0
        phraseSet.value = null
        keptAnswers.clear()
        goTo(VisitStep.WRITING, 0)
    }

    /**
     * Asks the scripted AI for the next set and shows it on the overview. It waits 1.5 to 3 seconds (Gallito thinks);
     * the page calls it while the step is WRITING, and leaving the step stops it. Takes nothing; gives back nothing.
     */
    suspend fun writeSet() {
        val ai: FakeAi? = fakeAi
        if (ai == null) {
            return
        }
        // The AI answers whatever Sam said; Sam's words are the choice.
        val answer: AiReply = ai.reply(learnerSaid = choice)
        if (answer is PhraseSet) {
            phraseSet.value = answer
        }
        setsWritten = setsWritten + 1
        keptAnswers.clear()
        // The new set's phrases have not been shown yet.
        shownPhrases.clear()
        goTo(VisitStep.OVERVIEW, 0)
    }

    /** Takes nothing; gives back what Sam picked on the question ("Chat with friends"), or "" before. */
    fun chosen(): String {
        return choice
    }

    /** Takes nothing; gives back true while the story has another set for "Different ones". */
    fun hasAnotherSet(): Boolean {
        return setsWritten < storySets.size
    }

    /** "Different ones" on the overview [from]: Gallito writes another set. */
    fun differentOnes(from: VisitScreen) {
        if (!isShown(from)) {
            return
        }
        goTo(VisitStep.WRITING, 0)
    }

    /** "Practice these" on the overview [from]: the set's first phrase opens. */
    fun practiceThese(from: VisitScreen) {
        if (!isShown(from)) {
            return
        }
        keptAnswers.clear()
        goTo(VisitStep.PHRASE, 0)
    }

    /** "Keep it" on the phrase [from]: it is kept, and the next phrase (or the end) opens. */
    fun keep(from: VisitScreen) {
        if (!isShown(from)) {
            return
        }
        answer(kept = true)
    }

    /** "Skip" on the phrase [from]: it is left out, and the next phrase (or the end) opens. */
    fun skip(from: VisitScreen) {
        if (!isShown(from)) {
            return
        }
        answer(kept = false)
    }

    /** Takes nothing; gives back the phrases of the set, or an empty list before the first set. */
    fun phrases(): List<Phrase> {
        val set: PhraseSet? = phraseSet.value
        if (set == null) {
            return emptyList()
        }
        return set.phrases
    }

    /** Takes nothing; gives back the phrases Sam kept, in the set's order. */
    fun keptPhrases(): List<Phrase> {
        val all: List<Phrase> = phrases()
        val kept: ArrayList<Phrase> = ArrayList()
        for (index in keptAnswers.indices) {
            if (keptAnswers[index] && index < all.size) {
                kept.add(all[index])
            }
        }
        return kept
    }

    /**
     * Takes nothing; gives back true when Back steps back inside the visit: on WRITING, OVERVIEW and PHRASE. On the
     * question and on the end, Back leaves the visit (MainActivity goes to Today).
     */
    fun canStepBack(): Boolean {
        val step: VisitStep = screen.value.step
        return step == VisitStep.WRITING || step == VisitStep.OVERVIEW || step == VisitStep.PHRASE
    }

    /**
     * Back inside the visit:
     *  - WRITING: Gallito stops writing; back to the set he wrote before, or to the question when there is none;
     *  - OVERVIEW: back to the question;
     *  - PHRASE: back to the phrase before (its answer is taken back), or to the overview from the first phrase.
     */
    fun stepBack() {
        val shown: VisitScreen = screen.value
        when (shown.step) {
            VisitStep.WRITING -> {
                if (phraseSet.value != null) {
                    goBackTo(VisitStep.OVERVIEW, 0)
                } else {
                    goBackTo(VisitStep.CHOOSE, 0)
                }
            }
            VisitStep.OVERVIEW -> {
                goBackTo(VisitStep.CHOOSE, 0)
            }
            VisitStep.PHRASE -> {
                // The answer of the phrase before is taken back, so it can be given again.
                if (keptAnswers.isNotEmpty()) {
                    keptAnswers.removeAt(keptAnswers.size - 1)
                }
                if (shown.phraseIndex > 0) {
                    goBackTo(VisitStep.PHRASE, shown.phraseIndex - 1)
                } else {
                    goBackTo(VisitStep.OVERVIEW, 0)
                }
            }
            VisitStep.CHOOSE, VisitStep.DONE -> {
                // Nothing to step back to: Back leaves the visit (canStepBack is false here).
            }
        }
    }

    // Records the answer of the shown phrase ([kept]: "Keep it" or "Skip"), then opens the next phrase, or the end
    // after the last one.
    private fun answer(kept: Boolean) {
        keptAnswers.add(kept)
        val nextIndex: Int = screen.value.phraseIndex + 1
        if (nextIndex < phrases().size) {
            goTo(VisitStep.PHRASE, nextIndex)
        } else {
            goTo(VisitStep.DONE, 0)
        }
    }

    // Takes the screen a tap was made on; gives back true when it is still the screen shown (not one that is leaving).
    private fun isShown(from: VisitScreen): Boolean {
        return screen.value == from
    }

    // Shows the [step] (on the PHRASE step, the phrase at [phraseIndex]), coming from the end side.
    private fun goTo(step: VisitStep, phraseIndex: Int) {
        movedBack.value = false
        screen.value = screenOf(step, phraseIndex)
    }

    // Shows the [step] again (on the PHRASE step, the phrase at [phraseIndex]), coming from the start side.
    private fun goBackTo(step: VisitStep, phraseIndex: Int) {
        movedBack.value = true
        screen.value = screenOf(step, phraseIndex)
    }

    // Takes the [step] and the [phraseIndex] of the screen about to be shown; gives back that screen, a
    // later visit when the visit has shown it before (on the PHRASE step, this phrase of the set; else the step). From
    // now on it counts as shown.
    private fun screenOf(step: VisitStep, phraseIndex: Int): VisitScreen {
        var laterVisit: Boolean = false
        if (step == VisitStep.PHRASE) {
            laterVisit = shownPhrases.contains(phraseIndex)
            shownPhrases.add(phraseIndex)
        } else {
            laterVisit = shownSteps.contains(step)
            shownSteps.add(step)
        }
        return VisitScreen(step = step, phraseIndex = phraseIndex, laterVisit = laterVisit)
    }
}

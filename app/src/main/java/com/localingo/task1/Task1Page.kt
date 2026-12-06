package com.localingo.task1

// Task1Page.kt
//
// What this file does: it is the page of Task 1, the daily check-in to get ready for a conversation (Storyboard 1:
// Sam's Sunday video call with his partner's parents). It keeps where the check-in is and what the learner chose, and
// it decides what every tap does. The steps (Task1Step.kt), in the order of Task 1's workflow in the course design
// (TA4):
//  1. Tell, the check-in's first step, which Task 3 shares: the learner taps the record key, speaks and taps it again
//     (or types) to say what is coming up. With the other chip, "Couldn't say it", the learner says a moment they
//     missed instead, and Task 3's page goes on with it (MainActivity).
//  2. Gallito thinks (FakeAi), then Focus shows what he understood. The learner confirms, or taps "Not quite", says
//     what should change, and Gallito tries again.
//  3. After the yes, Gallito writes the practice talk and its phrases; two phrase cards "For Sunday's call" follow,
//     and the learner keeps or skips each.
//  4. The practice talk: the partner's mother asks her line; the learner answers by voice, or skips.
//  5. Done: the kept phrases and "Back to Today". Today then counts the check-in.
// Back goes one step back (Back on Tell itself goes to Today), and on Done the check-in is over, so Back goes to Today.
//
// How it fits: MainActivity opens it from Today's "Start check-in" (and from Task 3's page, back to Tell) and gives it
// what it needs: a PageBack (so Back can go one step back inside the page, with PageBackHandler), which chip is chosen
// when it opens (startOnMissedMoment), what a missed moment told on Tell does (onMomentTold: the Task 3 page), what to
// run when the check-in is done (onCheckedIn), and onBack and onLeave for the header's back key and the last key. It
// also gets the window's Gallito: his stage (the page's stage card marks his perch in the middle of its top edge,
// ui/StageCard.kt, as on every task page of the old app) and his mood holder (this page writes his mood). Each step is
// drawn with its header at its top (Task1Header.kt: the header and the step bar; ui/StepWithHeader.kt) and slides in
// with it (animation/StepChange.kt), as the old app's pages did; the working steps and the practice are drawn larger,
// header and all. Tell's parts are the check-in's (checkin/TellStep.kt). Gallito's rules are in
// Task1Gallito.kt: he says each step's line, thinks while FakeAi works, comes to the front and listens while the
// record key listens, is glad when the learner keeps a phrase or answers and all through Done, and after a quiet while
// peeks out over the key that moves the check-in on; any touch on the card sends him back to his place.

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.dimensionResource
import com.localingo.PageBack
import com.localingo.PageBackHandler
import com.localingo.R
import com.localingo.animation.Motion
import com.localingo.animation.StepChange
import com.localingo.checkin.TellStep
import com.localingo.fakeai.FakeAi
import com.localingo.gallito.GallitoMood
import com.localingo.gallito.GallitoStage
import com.localingo.gallito.rememberGallitoStage
import com.localingo.stories.AiReply
import com.localingo.stories.Conversation
import com.localingo.stories.KeyPhrase
import com.localingo.stories.Task1Story
import com.localingo.stories.Task3Story
import com.localingo.stories.TranslatedLine
import com.localingo.stories.Translation
import com.localingo.stories.Understanding
import com.localingo.ui.HeardWordsOverlay
import com.localingo.ui.JOY_MS
import com.localingo.ui.PERCH_MIDDLE
import com.localingo.ui.StageCard
import com.localingo.ui.StepWithHeader
import com.localingo.ui.WORKING_PAGE_ZOOM
import com.localingo.ui.talkTimeOf
import kotlinx.coroutines.delay

// How long the writing step shows both of its rows checked before the first phrase card comes, in milliseconds.
private const val SHOW_WRITTEN_MS: Long = 700L

// Which lines of the talk in Spanish the practice uses: the partner's mother's question, and the learner's answer.
private const val PRACTICE_QUESTION_LINE: Int = 1
private const val PRACTICE_ANSWER_LINE: Int = 2

/**
 * The Task 1 page. [gallito] is the window's Gallito stage and [gallitoMood] his mood holder. [startOnMissedMoment]
 * says whether "Couldn't say it" is the chosen chip on Tell when the page opens; with it chosen, what the learner says
 * or types on Tell goes to [onMomentTold] (the words, and how many seconds they spoke). [onCheckedIn] runs when the
 * check-in is done. The header's back key runs [onBack] (Back, as the back gesture: one step back while a later step
 * named its back action in [pageBack], else to Today); "Back to Today" on the last step runs [onLeave] (straight to
 * Today). Gives back nothing. (Task 1 never counts a real use of a phrase: it only gets the learner ready for a call
 * that is still to come.)
 */
@Composable
fun Task1Page(
    gallito: GallitoStage,
    gallitoMood: MutableState<GallitoMood>,
    pageBack: PageBack,
    startOnMissedMoment: Boolean,
    onMomentTold: (words: String, seconds: Int) -> Unit,
    onCheckedIn: () -> Unit,
    onBack: () -> Unit,
    onLeave: () -> Unit,
) {
    // Where the check-in is, and whether the last move was one step back.
    val step: MutableState<Task1Step> = remember { mutableStateOf(Task1Step.TELL) }
    val movedBack: MutableState<Boolean> = remember { mutableStateOf(false) }

    // Tell: which chip is chosen (true for "Couldn't say it"), whether the learner types instead of speaking, the
    // words typed, and what the learner said or typed.
    val missedMoment: MutableState<Boolean> = remember { mutableStateOf(startOnMissedMoment) }
    val typing: MutableState<Boolean> = remember { mutableStateOf(false) }
    val typed: MutableState<String> = remember { mutableStateOf("") }
    val heard: MutableState<String> = remember { mutableStateOf("") }

    // Focus: the learner's note after "Not quite" ("" when there is none), and what Gallito understood.
    val fixNote: MutableState<String> = remember { mutableStateOf("") }
    val understanding: MutableState<Understanding?> = remember { mutableStateOf(null) }

    // Not quite: the words in the box (typed, or put there by a quick answer), for the note.
    val reasonTyped: MutableState<String> = remember { mutableStateOf("") }

    // What Gallito wrote after the learner's yes: the practice talk, and the talk in Spanish with its phrases.
    val talk: MutableState<Conversation?> = remember { mutableStateOf(null) }
    val translation: MutableState<Translation?> = remember { mutableStateOf(null) }

    // The phrase cards: whether the learner kept each one (one place for each card, in order).
    val kept: SnapshotStateList<Boolean> = remember { mutableStateListOf(false, false) }

    // The practice: whether the learner has answered.
    val answered: MutableState<Boolean> = remember { mutableStateOf(false) }

    // Whether the record key listens now (Gallito listens too): from the first tap to the second.
    val recording: MutableState<Boolean> = remember { mutableStateOf(false) }

    // Gallito: whether he is glad for a moment (the learner just kept a phrase or answered), how long the quiet while
    // before his hint is now, the steps the learner has seen (a later visit waits HINT_LATER_MS), and the touches on
    // the card.
    val cheering: MutableState<Boolean> = remember { mutableStateOf(false) }
    // The phrase card's next step while Gallito is glad about "Keep it" on the card first (null: none waits).
    val nextAfterKeep: MutableState<Task1Step?> = remember { mutableStateOf(null) }
    val quietWait: MutableState<Long> = remember { mutableStateOf(Motion.HINT_FIRST_MS) }
    val seenSteps: HashSet<Task1Step> = remember { hashSetOf(Task1Step.TELL) }
    val touches: MutableState<Int> = remember { mutableStateOf(0) }

    // The app's language now. The learner may change it while the check-in is open; Android then gives the page the
    // new language without making the window again.
    val language: String = LocalConfiguration.current.locales.get(0).toLanguageTag()

    // Gallito's scripted answers, one FakeAi for each kind of answer. A FakeAi keeps giving its last answer, so each
    // one gives the same answer every time it is asked, also when the learner goes back and asks again. Each answer's
    // words are read in the app's language when its FakeAi is made, so the four are made again when the language
    // changes: an answer that comes later is then in the new language too.
    val understandAi: FakeAi = remember(language) { FakeAi(listOf(Task1Story.understanding)) }
    val fixAi: FakeAi = remember(language) { FakeAi(listOf(Task1Story.correctedUnderstanding)) }
    val talkAi: FakeAi = remember(language) { FakeAi(listOf(Task1Story.conversation)) }
    val phrasesAi: FakeAi = remember(language) { FakeAi(listOf(Task1Story.translation)) }

    // The quiet while before Gallito's hint on [shown]: HINT_FIRST_MS the first time the learner sees the step,
    // HINT_LATER_MS later.
    fun startQuietWait(shown: Task1Step) {
        if (seenSteps.contains(shown)) {
            quietWait.value = Motion.HINT_LATER_MS
        } else {
            quietWait.value = Motion.HINT_FIRST_MS
            seenSteps.add(shown)
        }
    }

    // Moves the check-in on to [next]: the next step slides in from the end side.
    fun goTo(next: Task1Step) {
        movedBack.value = false
        recording.value = false
        startQuietWait(next)
        step.value = next
    }

    // Moves the check-in back to [previous]: that step slides in from the start side (a next card that waited after
    // "Keep it" does not come).
    fun goBackTo(previous: Task1Step) {
        movedBack.value = true
        recording.value = false
        cheering.value = false
        nextAfterKeep.value = null
        startQuietWait(previous)
        step.value = previous
    }

    // The learner keeps the phrase card [index]: Gallito jumps for joy on the card for a moment, then [next] comes
    // (the effect below). A tap while he is glad does nothing more.
    fun keep(index: Int, next: Task1Step) {
        if (nextAfterKeep.value != null) {
            return
        }
        kept[index] = true
        cheering.value = true
        nextAfterKeep.value = next
    }

    // The learner skips the phrase card [index], and [next] comes (not while he is glad about "Keep it").
    fun skip(index: Int, next: Task1Step) {
        if (nextAfterKeep.value != null) {
            return
        }
        kept[index] = false
        cheering.value = false
        goTo(next)
    }

    // A LaunchedEffect is needed here: after "Keep it", Gallito is glad on the card for JOY_MS (the old app's short
    // jump for joy), then the next step comes. Without animations it comes at once. A step back cancels it.
    LaunchedEffect(nextAfterKeep.value) {
        val next: Task1Step? = nextAfterKeep.value
        if (next != null) {
            if (Motion.animationsOn()) {
                delay(JOY_MS)
            }
            cheering.value = false
            nextAfterKeep.value = null
            goTo(next)
        }
    }

    // What the learner said (or typed) on Tell: [words], after [seconds] of speaking. With "Coming up" chosen, Gallito
    // works it out here; with "Couldn't say it" chosen, it is a missed moment, and Task 3's page goes on with it.
    fun told(words: String, seconds: Int) {
        recording.value = false
        if (missedMoment.value) {
            onMomentTold(words, seconds)
        } else {
            heard.value = words
            fixNote.value = ""
            goTo(Task1Step.UNDERSTANDING)
        }
    }

    // Back inside the page: one step back. A thinking step goes back to the step that asked Gallito (leaving it stops
    // his work); every other step goes back to the last step where the learner chose something, so Back never lands
    // on a thinking step. On Tell while typing, Back brings the record key back.
    fun stepBack() {
        when (step.value) {
            Task1Step.TELL -> typing.value = false
            Task1Step.UNDERSTANDING -> {
                if (fixNote.value.isEmpty()) {
                    goBackTo(Task1Step.TELL)
                } else {
                    goBackTo(Task1Step.NOT_QUITE)
                }
            }
            Task1Step.FOCUS -> goBackTo(Task1Step.TELL)
            Task1Step.NOT_QUITE -> goBackTo(Task1Step.FOCUS)
            Task1Step.WRITING -> goBackTo(Task1Step.FOCUS)
            Task1Step.PHRASE_ONE -> goBackTo(Task1Step.FOCUS)
            Task1Step.PHRASE_TWO -> goBackTo(Task1Step.PHRASE_ONE)
            Task1Step.PRACTICE -> {
                answered.value = false
                goBackTo(Task1Step.PHRASE_TWO)
            }
            // Nothing: on Done the check-in is over, and Back goes to Today (see canStepBack below).
            Task1Step.DONE -> {}
        }
    }

    // Back steps back inside the page on every step but the first (unless the learner types there) and the last.
    val onFirstStep: Boolean = step.value == Task1Step.TELL && !typing.value
    val canStepBack: Boolean = !onFirstStep && step.value != Task1Step.DONE
    PageBackHandler(pageBack = pageBack, enabled = canStepBack) {
        stepBack()
    }

    // The work of a step, each time the step changes. On a thinking step, Gallito asks FakeAi (it waits 1.5 to 3
    // seconds), keeps the answer and goes on; if the step changes before (Back), LaunchedEffect stops the work. On
    // Done, the check-in counts.
    LaunchedEffect(step.value) {
        if (step.value == Task1Step.UNDERSTANDING) {
            // His first try, or his second one after "Not quite".
            var ai: FakeAi = understandAi
            var learnerSaid: String = heard.value
            if (fixNote.value.isNotEmpty()) {
                ai = fixAi
                learnerSaid = fixNote.value
            }
            val answer: AiReply = ai.reply(learnerSaid)
            if (answer is Understanding) {
                understanding.value = answer
            }
            goTo(Task1Step.FOCUS)
        } else if (step.value == Task1Step.WRITING) {
            // The practice talk first, then the talk in Spanish with its phrases; each row checks as it is done.
            talk.value = null
            translation.value = null
            val talkAnswer: AiReply = talkAi.reply(heard.value)
            if (talkAnswer is Conversation) {
                talk.value = talkAnswer
            }
            val phrasesAnswer: AiReply = phrasesAi.reply(heard.value)
            if (phrasesAnswer is Translation) {
                translation.value = phrasesAnswer
            }
            // A moment with both rows checked, then the first card.
            delay(SHOW_WRITTEN_MS)
            kept[0] = false
            kept[1] = false
            goTo(Task1Step.PHRASE_ONE)
        } else if (step.value == Task1Step.DONE) {
            onCheckedIn()
        }
    }

    // A LaunchedEffect is needed here: the answers Gallito already gave were read in the language of their moment, so
    // when the app's language changes they are read again in the new one (the same answers of the script, their words
    // in the new language), and the page never mixes two languages. The first time nothing has come yet, so nothing
    // is read again.
    LaunchedEffect(language) {
        if (understanding.value != null) {
            if (fixNote.value.isEmpty()) {
                understanding.value = Task1Story.understanding
            } else {
                understanding.value = Task1Story.correctedUnderstanding
            }
        }
        if (talk.value != null) {
            talk.value = Task1Story.conversation
        }
        if (translation.value != null) {
            translation.value = Task1Story.translation
        }
    }

    // What FakeAi's answers give the later steps: the two phrase cards, the practice's two lines, and the phrases the
    // learner kept.
    val shownTranslation: Translation? = translation.value
    var phraseOne: KeyPhrase? = null
    var phraseTwo: KeyPhrase? = null
    var practiceQuestion: TranslatedLine? = null
    var practiceAnswer: TranslatedLine? = null
    val keptPhrases: ArrayList<KeyPhrase> = ArrayList()
    if (shownTranslation != null) {
        phraseOne = shownTranslation.keyPhrases[0]
        phraseTwo = shownTranslation.keyPhrases[1]
        practiceQuestion = shownTranslation.lines[PRACTICE_QUESTION_LINE]
        practiceAnswer = shownTranslation.lines[PRACTICE_ANSWER_LINE]
        for (index in 0 until PHRASE_CARDS) {
            if (kept[index]) {
                keptPhrases.add(shownTranslation.keyPhrases[index])
            }
        }
    }
    var partnerName: String = ""
    val shownTalk: Conversation? = talk.value
    if (shownTalk != null) {
        partnerName = withCapitalFirst(shownTalk.partnerRole)
    }

    // What the pretend record key hears on Tell: the story of the chosen chip (Task 3's has one word misheard).
    var tellScript: String = Task1Story.learnerSays
    if (missedMoment.value) {
        tellScript = Task3Story.heardWords
    }

    // Gallito's line on the shown step (what he says as it appears; "" for none).
    var phraseOneWords: String = ""
    var phraseTwoWords: String = ""
    var partnerLine: String = ""
    if (phraseOne != null && phraseTwo != null && practiceQuestion != null) {
        phraseOneWords = phraseOne.spanish
        phraseTwoWords = phraseTwo.spanish
        partnerLine = practiceQuestion.spanish
    }
    val line: String = gallitoLineOf(
        step = step.value,
        missedMoment = missedMoment.value,
        fixed = fixNote.value.isNotEmpty(),
        answered = answered.value,
        phraseOne = phraseOneWords,
        phraseTwo = phraseTwoWords,
        partnerLine = partnerLine,
    )

    // Whether he still says his line. It starts again (remember, with these three keys) in the same moment the step,
    // the chip or the answer changes, so the new line's mood shows from its first frame. First he is glad for a moment
    // when the learner just answered in the practice; then he says the line for about the time it takes to say it.
    // (After "Keep it" he is glad on the card he leaves, before the next one comes: see keep.)
    val saying: MutableState<Boolean> = remember(step.value, missedMoment.value, answered.value) {
        mutableStateOf(line.isNotEmpty())
    }
    LaunchedEffect(step.value, missedMoment.value, answered.value) {
        if (cheering.value) {
            delay(JOY_MS)
            cheering.value = false
        }
        if (saying.value) {
            delay(talkTimeOf(line))
            saying.value = false
        }
    }

    // His hint: on a step that waits for a key, once he is quiet, a quiet while (quietWait) before he peeks out over
    // the key. A touch on the card, a new step or a change on it ends the hint and starts the quiet while again.
    val reasonReady: Boolean = reasonTyped.value.isNotBlank()
    val waitsForKey: Boolean = hasHintKey(
        step = step.value,
        typing = typing.value,
        recording = recording.value,
        answered = answered.value,
        reasonReady = reasonReady,
    )
    val hinting: MutableState<Boolean> = remember(step.value, missedMoment.value, answered.value, touches.value) {
        mutableStateOf(false)
    }
    LaunchedEffect(
        step.value,
        missedMoment.value,
        answered.value,
        touches.value,
        waitsForKey,
        saying.value,
        cheering.value,
    ) {
        hinting.value = false
        if (waitsForKey && !saying.value && !cheering.value) {
            delay(quietWait.value)
            hinting.value = true
        }
    }

    // Gallito's mood now; the window's Gallito shows it (it is written after each drawing of the page).
    val mood: GallitoMood = moodOf(
        step = step.value,
        recording = recording.value,
        cheering = cheering.value,
        saying = saying.value,
        hinting = hinting.value && waitsForKey,
    )
    SideEffect {
        gallitoMood.value = mood
    }

    // A step that is leaving marks its keys on a stage nobody draws, so only the shown step's key gets his hint.
    val unusedStage: GallitoStage = rememberGallitoStage()

    // The page's card on the living stage, with Gallito in the middle of its top edge; he hops in place at every
    // new step.
    StageCard(gallito = gallito, perchAlong = PERCH_MIDDLE, step = step.value) {
        Box(
            modifier = Modifier
                // All of the card's content.
                .fillMaxSize()
                // Every touch on it sends Gallito back from his hint and makes the next quiet while the longer one;
                // the touch still reaches the keys.
                .pointerInput(
                    key1 = Unit,
                    block = {
                        watchTouches(
                            scope = this,
                            onTouch = {
                                touches.value = touches.value + 1
                                quietWait.value = Motion.HINT_LATER_MS
                            },
                        )
                    },
                ),
        ) {
            // The step with its header (the header and the step bar at its top, as each page of the old app had); it
            // slides when the step changes, its header with it. A short step is drawn larger, header and all.
            StepChange(
                step = step.value,
                back = movedBack.value,
                modifier = Modifier.fillMaxSize(),
            ) { shownStep: Task1Step ->
                // The shown step's keys mark Gallito's hint on the window's stage; a leaving step's on the unused one.
                var stepStage: GallitoStage = unusedStage
                if (shownStep == step.value) {
                    stepStage = gallito
                }
                StepWithHeader(
                    largest = zoomOf(shownStep),
                    header = {
                        Task1Header(
                            step = shownStep,
                            missedMoment = missedMoment.value,
                            answered = answered.value,
                            onBack = onBack,
                            onSkipPractice = { goTo(Task1Step.DONE) },
                        )
                        Spacer(modifier = Modifier.height(dimensionResource(R.dimen.gap_l)))
                    },
                ) {
                    when (shownStep) {
                        Task1Step.TELL -> TellStep(
                            gallito = stepStage,
                            missedMoment = missedMoment.value,
                            scriptWords = tellScript,
                            typing = typing.value,
                            typed = typed.value,
                            recording = recording.value,
                            onTypedChange = { newWords: String -> typed.value = newWords },
                            onComingUp = { missedMoment.value = false },
                            onMissedMoment = { missedMoment.value = true },
                            onStartTyping = { typing.value = true },
                            onStartRecording = { recording.value = true },
                            onStopRecording = { recording.value = false },
                            onSaid = { words: String, seconds: Int -> told(words, seconds) },
                        )
                        Task1Step.UNDERSTANDING -> UnderstandingStep(heard = heard.value)
                        Task1Step.FOCUS -> {
                            val shownUnderstanding: Understanding? = understanding.value
                            if (shownUnderstanding != null) {
                                FocusStep(
                                    understanding = shownUnderstanding,
                                    fixNote = fixNote.value,
                                    gallito = stepStage,
                                    onConfirm = { goTo(Task1Step.WRITING) },
                                    onNotQuite = {
                                        // A new note each time: the box starts empty, so no quick answer is chosen.
                                        reasonTyped.value = ""
                                        goTo(Task1Step.NOT_QUITE)
                                    },
                                )
                            }
                        }
                        Task1Step.NOT_QUITE -> NotQuiteStep(
                            typed = reasonTyped.value,
                            gallito = stepStage,
                            onTypedChange = { newWords: String -> reasonTyped.value = newWords },
                            onSend = { note: String ->
                                fixNote.value = note
                                goTo(Task1Step.UNDERSTANDING)
                            },
                        )
                        Task1Step.WRITING -> {
                            var talkTitle: String? = null
                            if (shownTalk != null) {
                                talkTitle = shownTalk.title
                            }
                            WritingStep(talkTitle = talkTitle, phrasesMade = shownTranslation != null)
                        }
                        Task1Step.PHRASE_ONE -> {
                            if (phraseOne != null) {
                                PhraseCardStep(
                                    phrase = phraseOne,
                                    gallito = stepStage,
                                    onKeep = { keep(index = 0, next = Task1Step.PHRASE_TWO) },
                                    onSkip = { skip(index = 0, next = Task1Step.PHRASE_TWO) },
                                )
                            }
                        }
                        Task1Step.PHRASE_TWO -> {
                            if (phraseTwo != null) {
                                PhraseCardStep(
                                    phrase = phraseTwo,
                                    gallito = stepStage,
                                    onKeep = { keep(index = 1, next = Task1Step.PRACTICE) },
                                    onSkip = { skip(index = 1, next = Task1Step.PRACTICE) },
                                )
                            }
                        }
                        Task1Step.PRACTICE -> {
                            if (practiceQuestion != null && practiceAnswer != null) {
                                PracticeStep(
                                    partnerName = partnerName,
                                    question = practiceQuestion,
                                    answer = practiceAnswer,
                                    answered = answered.value,
                                    gallito = stepStage,
                                    recording = recording.value,
                                    onStartRecording = { recording.value = true },
                                    onAnswered = {
                                        // The second tap: the key stops listening, the answer shows, and Gallito is
                                        // glad. "Go on" is a new key, so his hint comes after the short quiet while.
                                        recording.value = false
                                        answered.value = true
                                        cheering.value = true
                                        quietWait.value = Motion.HINT_FIRST_MS
                                    },
                                    onGoOn = { goTo(Task1Step.DONE) },
                                )
                            }
                        }
                        Task1Step.DONE -> DoneStep(kept = keptPhrases, onFinish = onLeave)
                    }
                }
            }

            // While the record key listens in the practice: the words Gallito hears, over the step (Tell draws its own
            // beside its record key).
            if (recording.value && step.value == Task1Step.PRACTICE && practiceAnswer != null) {
                HeardWordsOverlay(sentence = practiceAnswer.spanish)
            }
        }
    }
}

// Takes a [step]; gives back the largest size it is drawn at, its header too (null: its normal size): the working
// steps as the old app's working pages (WORKING_PAGE_ZOOM) and the practice as the old practice (PRACTICE_ZOOM). The
// other steps fill the card at their normal size.
private fun zoomOf(step: Task1Step): Float? {
    if (step == Task1Step.UNDERSTANDING || step == Task1Step.WRITING) {
        return WORKING_PAGE_ZOOM
    }
    if (step == Task1Step.PRACTICE) {
        return PRACTICE_ZOOM
    }
    return null
}

// Waits for every touch that starts in [scope] and runs [onTouch] for it, without keeping the touch: the keys under
// it still get it (the Initial pass sees a touch before them). Never ends by itself.
private suspend fun watchTouches(scope: PointerInputScope, onTouch: () -> Unit) {
    scope.awaitEachGesture({
        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        onTouch()
    })
}

// [text] with its first character in upper case: the story writes the other person's role in lower case ("your
// partner's mother"), and as a name over a line it starts with a capital ("" stays "").
private fun withCapitalFirst(text: String): String {
    if (text.isEmpty()) {
        return text
    }
    return text.substring(0, 1).uppercase() + text.substring(1)
}

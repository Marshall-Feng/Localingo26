package com.localingo.today

// TodayPage.kt
//
// What this file does: it draws Today, the home page, on the living stage: big Gallito stands on the top edge of
// Today's card (the "hero" card, lower than the other pages' cards), and the card shows, from top to bottom, his
// speech bubble (or the notification "1 new card" in its place while a card waits), the weekday and the date, this
// week's days, the real-use goal with its bar, free room where his hint peeks, the one main key ("Start check-in",
// or "Check in again" after a check-in today) and the place chip ("At the gym", or "Add a place" before the learner
// has a place). Everything fits on one screen; nothing scrolls. Nothing is saved, so in a fresh demo no day has a
// check-in yet and the goal is at 0; a check-in or a real use done in the tasks marks today (MainActivity keeps them
// while the app runs).
//
// Gallito on Today: when the page appears he says his line (he talks), then he is calm with a little life of his own,
// and after a quiet while (HINT_FIRST_MS on the first visit, HINT_LATER_MS later) he peeks out over the main key. When
// the notification comes, he announces it (he talks). After a check-in today he is first glad for a short moment
// (JOY_MS) each time Today appears, then goes on as on any day.
//
// How it fits: MainActivity shows it first, inside the window's living stage (the Settings key over the sky is the
// stage's), gives it the window's Gallito (his stage and his mood holder) and tells it what each tap does: the main
// key opens Task 1 (whose page leads to Task 3), the place chip and the notification open Task 2 (or Settings' place
// profile, where Task 2 starts). The notification is task2/NewCardNotice.kt, his bubble GallitoBubble.kt.

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import com.localingo.R
import com.localingo.animation.Motion
import com.localingo.animation.noMovement
import com.localingo.animation.slideDistance
import com.localingo.gallito.GallitoMood
import com.localingo.gallito.GallitoStage
import com.localingo.gallito.gallitoHintKey
import com.localingo.task2.NewCardNotice
import com.localingo.task2.rememberNoticeArrived
import com.localingo.ui.AddChip
import com.localingo.ui.Chip
import com.localingo.ui.ClayKey
import com.localingo.ui.JOY_MS
import com.localingo.ui.KeyKind
import com.localingo.ui.StageCard
import com.localingo.ui.talkTimeOf
import com.localingo.ui.theme.AppTextStyles
import com.localingo.ui.theme.rememberAppText
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

// How many real uses of a phrase a week the goal asks for (the old app's default).
private const val WEEKLY_USE_GOAL: Int = 3

// Where along the main key Gallito's hint peeks out: near its right end, away from its centered words.
private const val HINT_ALONG: Float = 0.85f

/**
 * Today. [gallito] is the window's Gallito stage (the card marks his perch on it, the main key his hint) and
 * [gallitoMood] his mood holder (this page writes his mood). [firstVisit] says whether Today is seen for the first
 * time since the app started (his hint comes sooner then). [placeAdded] says whether the learner has added the gym,
 * [placePracticed] whether the learner finished the gym's phrases, [checkedInToday] whether a check-in was done
 * today, [phraseUses] how many times this week the learner used a phrase for real, and [cardWaiting] whether the
 * notification "1 new card" waits. The taps: [onStartCheckIn] (the main key), [onOpenPlace] (the place chip, "Add a
 * place" or the notification) and [onDismissCard] (the notification's close key). Gives back nothing.
 */
@Composable
fun TodayPage(
    gallito: GallitoStage,
    gallitoMood: MutableState<GallitoMood>,
    firstVisit: Boolean,
    placeAdded: Boolean,
    placePracticed: Boolean,
    checkedInToday: Boolean,
    phraseUses: Int,
    cardWaiting: Boolean,
    onStartCheckIn: () -> Unit,
    onOpenPlace: () -> Unit,
    onDismissCard: () -> Unit,
) {
    val text: AppTextStyles = rememberAppText()

    // This week. Nothing is saved, so only today can hold a check-in or a real use: the ones of this run of the demo.

    var weekOffset: Int by remember { mutableIntStateOf(0) }
    val today: LocalDate = LocalDate.now()
    val checkInDays: Set<LocalDate> = if (checkedInToday) setOf(today) else emptySet()
    val useDays: Set<LocalDate> = if (phraseUses > 0) setOf(today) else emptySet()



    // Gallito's line in his bubble, and whether the notification has come (a moment after a card starts waiting).
    val bubble: TodayLine = todayLineOf(placeAdded, placePracticed, checkedInToday, phraseUses)
    val bubbleTitle: String = stringResource(bubble.title)
    val bubbleLine: String = stringResource(bubble.line)
    val noticeShown: Boolean = rememberNoticeArrived(cardWaiting)
    val noticeTitle: String = stringResource(R.string.notice_new_card)

    // What Gallito says now: the notification's title while it shows, else his bubble's title and line.
    var saidLine: String = bubbleTitle + " " + bubbleLine
    if (noticeShown) {
        saidLine = noticeTitle
    }

    // Whether he still talks, and whether it is time for his hint. Each time his line changes (the page appears, or
    // the notification comes or goes): he talks for the time the line takes, then waits a quiet while, then hints.
    val talking: MutableState<Boolean> = remember { mutableStateOf(true) }
    val hinting: MutableState<Boolean> = remember { mutableStateOf(false) }
    var hintWait: Long = Motion.HINT_LATER_MS
    if (firstVisit) {
        hintWait = Motion.HINT_FIRST_MS
    }
    LaunchedEffect(saidLine) {
        talking.value = true
        hinting.value = false
        delay(talkTimeOf(saidLine))
        talking.value = false
        delay(hintWait)
        hinting.value = true
    }

    // After a check-in today he is glad for a short moment as the page appears. A LaunchedEffect, because the moment is
    // timed: it runs once each time Today appears.
    val glad: MutableState<Boolean> = remember { mutableStateOf(checkedInToday) }
    LaunchedEffect(Unit) {
        delay(JOY_MS)
        glad.value = false
    }

    // His mood: glad for that moment after a check-in; else talking, then his hint, and calm in between.
    var mood: GallitoMood = GallitoMood.IDLE
    if (glad.value) {
        mood = GallitoMood.JOY
    } else if (talking.value) {
        mood = GallitoMood.TALKING
    } else if (hinting.value) {
        mood = GallitoMood.HINT
    }
    // The window's Gallito shows this page's mood: it is written after each drawing of the page.
    SideEffect {
        gallitoMood.value = mood
    }

    // The main key's words: "Start check-in", or "Check in again" after a check-in today.
    var mainWords: String = stringResource(R.string.today_start_check_in)
    if (checkedInToday) {
        mainWords = stringResource(R.string.today_check_in_again)
    }
    val slidePixels: Int = slideDistance()

    StageCard(gallito = gallito, hero = true) {
        // The first slot: Gallito's bubble, or the notification in its place. The bubble fades out and the
        // notification slides down into the slot; when the notification goes, the bubble comes back.
        AnimatedContent(
            targetState = noticeShown,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = dimensionResource(R.dimen.today_bubble_height)),
            transitionSpec = { slotChange(this, slidePixels) },
            contentAlignment = Alignment.TopCenter,
            label = "bubble or notice",
        ) { showingNotice: Boolean ->
            if (showingNotice) {
                NewCardNotice(atPlace = placeAdded, onOpen = onOpenPlace, onDismiss = onDismissCard)
            } else {
                GallitoBubble(title = bubbleTitle, line = bubbleLine)
            }
        }
        Spacer(modifier = Modifier.height(dimensionResource(R.dimen.gap_s)))

        // The weekday over the date, in the phone's own language and form.
        BasicText(
            text = today.dayOfWeek.getDisplayName(java.time.format.TextStyle.FULL, Locale.getDefault()),
            style = text.smallSoft,
        )
        BasicText(
            text = today.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)),
            style = text.title,
        )
        Spacer(modifier = Modifier.height(dimensionResource(R.dimen.gap_m)))

        // The seven days of this week.
        WeekStrip(
            days = weekOf(today.plusWeeks(weekOffset.toLong()), today, checkInDays, useDays),
            onPreviousWeek = { weekOffset -= 1 },
            onNextWeek = { weekOffset += 1 },
        )
        Spacer(modifier = Modifier.height(dimensionResource(R.dimen.gap_m)))

        // The real-use goal: its words, then its bar.
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            BasicText(
                text = stringResource(R.string.today_goal_title),
                style = text.bodyBold,
                modifier = Modifier.weight(1f),
            )
            BasicText(
                text = stringResource(R.string.today_goal_progress, phraseUses, WEEKLY_USE_GOAL),
                style = text.smallSoft,
            )
        }
        Spacer(modifier = Modifier.height(dimensionResource(R.dimen.gap_s)))
        GoalBar(uses = phraseUses, goal = WEEKLY_USE_GOAL)

        // The free room above the main key, where Gallito's hint peeks out (at least hint_room_today).
        Spacer(modifier = Modifier.weight(1f))
        Spacer(modifier = Modifier.height(dimensionResource(R.dimen.gap_s)))

        // The one main key of the page, with the microphone at its start; Gallito's hint peeks out over it.
        ClayKey(
            words = mainWords,
            kind = KeyKind.MAIN,
            onTap = onStartCheckIn,
            icon = R.drawable.ic_mic_filled,
            modifier = Modifier
                .fillMaxWidth()
                .gallitoHintKey(stage = gallito, along = HINT_ALONG),
        )
        Spacer(modifier = Modifier.height(dimensionResource(R.dimen.gap_s)))

        // The place: its chip with the pin once the learner has the gym, "Add a place" before. Both open Task 2.
        Box(modifier = Modifier.fillMaxWidth()) {
            if (placeAdded) {
                val gym: String = stringResource(R.string.place_gym)
                Chip(
                    words = stringResource(R.string.today_chip_place_named, gym),
                    onTap = onOpenPlace,
                    icon = R.drawable.ic_place,
                )
            } else {
                AddChip(words = stringResource(R.string.today_add_place), onTap = onOpenPlace)
            }
        }

        // Room under the place's row, so the main key and the chip sit as high as in the old app's Today,
        // where a line under the goal's bar pushed them up; that line is left out here.
        Spacer(modifier = Modifier.height(dimensionResource(R.dimen.gap_xl)))
    }
}

// The change in the first slot of the card ([scope] knows which way): the notification comes in as a step comes in,
// sliding down [slidePixels] into its place while it fades in, after the bubble has faded out; it goes the reverse way.
private fun slotChange(scope: AnimatedContentTransitionScope<Boolean>, slidePixels: Int): ContentTransform {
    if (!Motion.animationsOn()) {
        return noMovement()
    }
    val noticeComes: Boolean = scope.targetState
    // The coming part: it waits for the leaving part to fade, then fades in; the notification also slides down.
    var enter: EnterTransition = fadeIn(
        animationSpec = tween(
            durationMillis = Motion.PAGE_IN_MS,
            delayMillis = Motion.PAGE_IN_DELAY_MS,
            easing = Motion.standard,
        ),
    )
    if (noticeComes) {
        enter = enter + slideInVertically(
            animationSpec = tween(durationMillis = Motion.PAGE_CHANGE_MS, easing = Motion.emphasizedDecelerate),
            // Where the notification starts, given its height (not needed): slidePixels above its place.
            initialOffsetY = { height: Int -> -slidePixels },
        )
    }
    // The leaving part: it fades out quickly; the notification also slides back up.
    var exit: ExitTransition = fadeOut(
        animationSpec = tween(durationMillis = Motion.PAGE_OUT_MS, easing = Motion.standard),
    )
    if (!noticeComes) {
        exit = exit + slideOutVertically(
            animationSpec = tween(durationMillis = Motion.PAGE_OUT_MS, easing = Motion.standard),
            // Where the notification ends, given its height (not needed): slidePixels above its place.
            targetOffsetY = { height: Int -> -slidePixels },
        )
    }
    return ContentTransform(targetContentEnter = enter, initialContentExit = exit, sizeTransform = null)
}

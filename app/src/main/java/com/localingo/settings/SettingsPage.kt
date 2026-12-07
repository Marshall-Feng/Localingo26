package com.localingo.settings

// SettingsPage.kt
//
// What this file does: it is the Settings page, one card on the living stage. It shows one of its four steps at a
// time, with the step change between them:
//  1. MAIN (SettingsMainStep.kt): two tiles, "Look" and "Place profile";
//  2. LOOK (LookStep.kt): the five themes and "Match the phone";
//  3. PLACE_PROFILE (PlaceProfileStep.kt): the switch "Save places"; turning it on first asks "Place cards?". After
//     "Turn on", one thing after another: the question closes, the switch slides on, then step 4 comes;
//  4. WHERE_YOU_ARE (WhereYouAreStep.kt): the simulated arrival at the gym, and "Save this place".
// Steps 3 and 4 are the start of Task 2. This file keeps which step is shown and whether the question is open,
// decides what each tap of the place profile does, and says Gallito's mood: calm; on the place profile, after a
// moment, his hint at the switch while it is off; on "Where you are", he says where the learner is, then his hint at
// "Save this place". He stands at the card's tab corner, by the header (in the middle on Look). The look, the switch
// and the saved gym belong to MainActivity (the whole demo shares them), so this page only shows them and tells
// MainActivity about a change.
//
// How it fits: MainActivity opens it from Today's Settings key on the first step, or straight on the place profile
// from the notification "1 new card" and Today's "Add a place" (openOnPlaceProfile), and gives it the window's
// Gallito (his stage and his mood holder). Back steps back toward the step it opened on (PageBackHandler), then to
// Today. "Not now" ends Task 2 early (onLeave, to Today); "Save this place" runs onPlaceSaved.

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.layout.fillMaxSize
import com.localingo.PageBack
import com.localingo.PageBackHandler
import com.localingo.R
import com.localingo.animation.Motion
import com.localingo.animation.StepChange
import com.localingo.gallito.GallitoMood
import com.localingo.gallito.GallitoStage
import com.localingo.gallito.rememberGallitoStage
import com.localingo.ui.PERCH_MIDDLE
import com.localingo.ui.PERCH_TAB_CORNER
import com.localingo.ui.StageCard
import com.localingo.ui.talkTimeOf
import com.localingo.ui.theme.ThemeChoice
import kotlinx.coroutines.delay

// How long Gallito stays calm on the place profile before he shows the switch with his hint, in milliseconds.
private const val SWITCH_HINT_DELAY_MS: Long = 1200L

/** The steps of Settings (see the top of this file). */
enum class SettingsStep {
    MAIN,
    LOOK,
    PLACE_PROFILE,
    WHERE_YOU_ARE,

    NOTIFICATIONS,
}

/**
 * Settings. [gallito] is the window's Gallito stage (the card marks his perch on it) and [gallitoMood] his mood
 * holder (this page writes his mood). It opens on the place profile when [openOnPlaceProfile] is true, else on its
 * first step. [chosen] is the look; a theme tile runs [onChoose]. [placeCardsOn] says whether the place profile's
 * switch is on and [placeSaved] whether the gym is saved; a change of the switch runs [onPlaceCardsChange] with the new
 * value, and "Save this place" runs [onPlaceSaved]. The back key runs [onBack] (as the back gesture: one step back
 * through [pageBack], else to Today); "Not now" runs [onLeave] (straight to Today). Gives back nothing.
 */
@Composable
fun SettingsPage(
    gallito: GallitoStage,
    gallitoMood: MutableState<GallitoMood>,
    pageBack: PageBack,
    openOnPlaceProfile: Boolean,
    chosen: ThemeChoice,
    onChoose: (ThemeChoice) -> Unit,
    placeCardsOn: Boolean,
    placeSaved: Boolean,
    onPlaceCardsChange: (Boolean) -> Unit,
    onPlaceSaved: () -> Unit,
    notificationsOn: Boolean,
    notificationsBlocked: Boolean,
    reminderHour: Int,
    reminderMinute: Int,
    onNotificationsChange: (Boolean) -> Unit,
    onReminderTime: (Int, Int) -> Unit,
    onOpenPhoneSettings: () -> Unit,
    onBack: () -> Unit,
    onLeave: () -> Unit,
) {
    // The step Settings opened on: the place profile for Task 2, else the tiles.
    var firstStep: SettingsStep = SettingsStep.MAIN
    if (openOnPlaceProfile) {
        firstStep = SettingsStep.PLACE_PROFILE
    }

    // The step shown now, whether the last change was a step back, and whether "Place cards?" is open.
    val step: MutableState<SettingsStep> = remember { mutableStateOf(firstStep) }
    val movedBack: MutableState<Boolean> = remember { mutableStateOf(false) }
    val asking: MutableState<Boolean> = remember { mutableStateOf(false) }

    // Whether "Turn on" was just tapped and its changes are under way (see the effect below).
    val turningOn: MutableState<Boolean> = remember { mutableStateOf(false) }

    // Whether "Not now" was just tapped: the question's window closes first, then the page leaves (see the effect
    // below).
    val leavingNotNow: MutableState<Boolean> = remember { mutableStateOf(false) }

    // The demo's place in the phone's language ("gym", "gimnasio"), and Gallito's line on "Where you are".
    val placeName: String = stringResource(R.string.place_gym)
    val atPlace: String = stringResource(R.string.today_chip_place_named, placeName)

    // Shows [next], coming from the end side.
    fun goTo(next: SettingsStep) {
        movedBack.value = false
        step.value = next
    }

    // Shows [previous], coming from the start side.
    fun goBackTo(previous: SettingsStep) {
        movedBack.value = true
        step.value = previous
    }

    // Back: it closes the question when it is open, and stops "Turn on" on its way (the learner stays on the place
    // profile); else it goes one step back toward the step Settings opened on. On that step, Back goes to Today. While
    // the page leaves after "Not now", it does nothing.
    val backUsedHere: Boolean = asking.value || turningOn.value || leavingNotNow.value || step.value != firstStep
    PageBackHandler(pageBack = pageBack, enabled = backUsedHere) {
        if (leavingNotNow.value) {
            // The page is leaving already after "Not now": Back has nothing more to do.
        } else if (asking.value) {
            asking.value = false
        } else if (turningOn.value) {
            turningOn.value = false
        } else if (step.value == SettingsStep.WHERE_YOU_ARE) {
            goBackTo(SettingsStep.PLACE_PROFILE)
        } else {
            goBackTo(SettingsStep.MAIN)
        }
    }

    // A LaunchedEffect is needed here: after "Turn on", three changes come one after another, each once the one before
    // has been seen: the question's window closes, the switch slides on, then "Where you are" comes. Without
    // animations, they come at once. If Back stops it (turningOn false), the effect is cancelled where it is.
    LaunchedEffect(turningOn.value) {
        if (turningOn.value) {
            val animated: Boolean = Motion.animationsOn()
            // The question's window closes first.
            if (animated) {
                delay(Motion.DIALOG_CLOSE_MS)
            }
            // Then the switch slides on and stays in view a moment.
            onPlaceCardsChange(true)
            if (animated) {
                delay(Motion.SWITCH_SLIDE_MS.toLong() + Motion.SWITCH_SEEN_MS)
            }
            // Then the place comes next.
            turningOn.value = false
            goTo(SettingsStep.WHERE_YOU_ARE)
        }
    }

    // A LaunchedEffect is needed here: after "Not now", the question's window closes before the card lowers, so its
    // words never show over the moving card. Without animations the page leaves at once.
    LaunchedEffect(leavingNotNow.value) {
        if (leavingNotNow.value) {
            if (Motion.animationsOn()) {
                delay(Motion.DIALOG_CLOSE_MS)
            }
            onLeave()
        }
    }

    // Gallito's timing on the shown step: whether he still says his line, and whether it is time for his hint. They
    // start again each time the step changes.
    val talking: MutableState<Boolean> = remember { mutableStateOf(false) }
    val hintTime: MutableState<Boolean> = remember { mutableStateOf(false) }
    LaunchedEffect(step.value) {
        talking.value = false
        hintTime.value = false
        if (step.value == SettingsStep.WHERE_YOU_ARE) {
            // He says where the learner is, then shows "Save this place".
            talking.value = true
            delay(talkTimeOf(atPlace))
            talking.value = false
            hintTime.value = true
        } else if (step.value == SettingsStep.PLACE_PROFILE) {
            // A calm moment, then he shows the switch.
            delay(SWITCH_HINT_DELAY_MS)
            hintTime.value = true
        }
    }
    val mood: GallitoMood = settingsMood(
        step = step.value,
        talking = talking.value,
        hintTime = hintTime.value,
        cardsOn = placeCardsOn,
        // While "Turn on" is under way, he stays as calm as while the question is asked.
        asking = asking.value || turningOn.value,
    )
    // The window's Gallito shows this page's mood: it is written after each drawing of the page.
    SideEffect {
        gallitoMood.value = mood
    }

    // Where he stands on the card: in the middle on Look, else at the tab corner by the header.
    var perchAlong: Float = PERCH_TAB_CORNER
    if (step.value == SettingsStep.LOOK) {
        perchAlong = PERCH_MIDDLE
    }

    // A step that is leaving marks its keys on a stage nobody draws, so only the shown step moves Gallito.
    val unusedStage: GallitoStage = rememberGallitoStage()

    // The page's card; Gallito hops at every new step (along the edge to Look's middle and back, else in place).
    StageCard(gallito = gallito, perchAlong = perchAlong, step = step.value) {
        // The step shown now, moved in with the step change.
        StepChange(
            step = step.value,
            back = movedBack.value,
            modifier = Modifier.fillMaxSize(),
        ) { shown: SettingsStep ->
            var stepStage: GallitoStage = unusedStage
            if (shown == step.value) {
                stepStage = gallito
            }
            when (shown) {
                SettingsStep.MAIN -> SettingsMainStep(
                    chosen = chosen,
                    placeCardsOn = placeCardsOn,
                    notificationsOn = notificationsOn,
                    onOpenLook = { goTo(SettingsStep.LOOK) },
                    onOpenPlaceProfile = { goTo(SettingsStep.PLACE_PROFILE) },
                    onOpenNotifications = { goTo(SettingsStep.NOTIFICATIONS) },
                    onBack = onBack,
                )
                SettingsStep.LOOK -> LookStep(
                    gallito = stepStage,
                    chosen = chosen,
                    onChoose = onChoose,
                    onBack = onBack,
                )
                SettingsStep.PLACE_PROFILE -> PlaceProfileStep(
                    gallito = stepStage,
                    cardsOn = placeCardsOn,
                    placeSaved = placeSaved,
                    placeName = placeName,
                    asking = asking.value && shown == step.value,
                    onSwitch = { on: Boolean ->
                        // Turning on asks the question first; turning off needs no question.
                        if (on) {
                            asking.value = true
                        } else {
                            onPlaceCardsChange(false)
                        }
                    },
                    onTurnOn = {
                        // The question closes; then the switch turns on, and the place comes next (the effect above).
                        asking.value = false
                        turningOn.value = true
                    },
                    onNotNow = {
                        // The switch stays off, and Task 2 ends early: the question closes, then back to Today (the
                        // effect above).
                        asking.value = false
                        leavingNotNow.value = true
                    },
                    onAddPlace = { goTo(SettingsStep.WHERE_YOU_ARE) },
                    onBack = onBack,
                )
                SettingsStep.WHERE_YOU_ARE -> WhereYouAreStep(
                    gallito = stepStage,
                    placeName = placeName,
                    onSave = onPlaceSaved,
                    onBack = onBack,
                )
                SettingsStep.NOTIFICATIONS -> NotificationsStep(
                    on = notificationsOn,
                    blocked = notificationsBlocked,
                    hour = reminderHour,
                    minute = reminderMinute,
                    onSwitch = onNotificationsChange,
                    onPickTime = onReminderTime,
                    onOpenPhoneSettings = onOpenPhoneSettings,
                    onBack = onBack,
                )
            }
        }
    }
}

// Gallito's mood on Settings' [step]: on "Where you are", talking while he says where the learner is ([talking]),
// then his hint once it is time ([hintTime]); on the place profile, his hint once it is time while the switch is off
// ([cardsOn] false) and nothing is asked ([asking]); calm the rest of the time.
private fun settingsMood(
    step: SettingsStep,
    talking: Boolean,
    hintTime: Boolean,
    cardsOn: Boolean,
    asking: Boolean,
): GallitoMood {
    if (step == SettingsStep.WHERE_YOU_ARE) {
        if (talking) {
            return GallitoMood.TALKING
        }
        if (hintTime) {
            return GallitoMood.HINT
        }
        return GallitoMood.IDLE
    }
    if (step == SettingsStep.PLACE_PROFILE && hintTime && !cardsOn && !asking) {
        return GallitoMood.HINT
    }
    return GallitoMood.IDLE
}

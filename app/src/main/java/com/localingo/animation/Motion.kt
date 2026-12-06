package com.localingo.animation

// Motion.kt
//
// What this file does: it is the one list of the app's motion numbers: how long things move, how far, and the curves
// they follow (Material 3's names). It also answers one question every movement asks first: are animations on? When
// the phone's "Remove animations" is on, every movement of the app ends at once and nothing moves.
//
// How it fits: ScreenChange.kt, StepChange.kt, KeyPress.kt and every other part that moves (the step bar, the
// record key's pulse rings, the notification "1 new card", the switch of the place profile, the words of Gallito's
// card) take their numbers from here. The numbers are the old app's (its Motion.kt), so the new app moves the same way.

import android.animation.ValueAnimator
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.ui.unit.IntSize

/** The app's motion numbers. An "object" has one instance; a caller writes Motion.PAGE_CHANGE_MS. */
object Motion {

    // The page change (PageChange.kt) and the step change (StepChange.kt), 300 ms in all:
    //   0 -  90 ms  the old page fades out and slides PAGE_SLIDE_DP to the start side
    //  90 - 300 ms  the new page fades in
    //   0 - 300 ms  the new page slides from PAGE_SLIDE_DP on the end side to its place
    // Going back (to Today, or to an earlier step) mirrors the direction.
    const val PAGE_CHANGE_MS: Int = 300
    const val PAGE_OUT_MS: Int = 90
    const val PAGE_IN_DELAY_MS: Int = 90
    const val PAGE_IN_MS: Int = 210
    const val PAGE_SLIDE_DP: Float = 30f

    // The key press (KeyPress.kt): a key goes down onto its ledge in 70 ms and comes back up in 120 ms.
    const val KEY_DOWN_MS: Int = 70
    const val KEY_UP_MS: Int = 120

    // A switch's knob slides to its new end in twice the time a key comes back up (settings/SwitchRow.kt).
    const val SWITCH_SLIDE_MS: Int = KEY_UP_MS * 2

    // "Turn on" of "Place cards?" (settings/SettingsPage.kt), one thing after another: the question's window closes
    // (it fades out in about DIALOG_CLOSE_MS), then the switch slides on (SWITCH_SLIDE_MS) and stays in view a
    // moment (SWITCH_SEEN_MS), then the next step comes.
    const val DIALOG_CLOSE_MS: Long = 200L
    const val SWITCH_SEEN_MS: Long = 150L

    // The step bar's fill moves to its new end in the same time as a page comes in.
    const val STEP_FILL_MS: Int = 300

    // The screen change (ScreenChange.kt): a new card rises over the old one, or the shown card lowers off the bottom
    // over Today, in 420 ms; the shelf behind the cards moves to the new card's top edge in the same time.
    const val SCREEN_CHANGE_MS: Int = 420

    // One swell of the record key's pulse rings while it listens (slow and smooth, never a flash).
    const val RING_SWELL_MS: Int = 1200

    // The record key's glide to the right edge (and back) and its change of size, when it starts and stops listening.
    const val RECORD_KEY_MS: Int = 300

    // Gallito's hint: how long a step waits before he shows its key, the first time and on a later visit of the same
    // step alike. Long enough to read and think first, so he shows the key only when the learner seems stuck (and his
    // idle life has time to show).
    const val HINT_FIRST_MS: Long = 20000L
    const val HINT_LATER_MS: Long = 20000L

    // The heard words while the learner speaks: one more word every HEARD_WORD_MS; after the second tap, the words stay
    // HEARD_WORDS_STAY_MS in the field before the step goes on.
    const val HEARD_WORD_MS: Long = 350L
    const val HEARD_WORDS_STAY_MS: Long = 600L

    /** Material's emphasized decelerate curve: fast at first, then a long gentle stop. For what arrives. */
    val emphasizedDecelerate: Easing = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1.0f)

    /** Material's emphasized accelerate curve: slow at first, then fast. For what leaves (a card lowering). */
    val emphasizedAccelerate: Easing = CubicBezierEasing(0.3f, 0.0f, 0.8f, 0.15f)

    /** Material's standard curve, for small changes in place (fades). */
    val standard: Easing = CubicBezierEasing(0.2f, 0.0f, 0.0f, 1.0f)

    /**
     * Whether animations run. Gives back false when the phone's "Remove animations" (or an animator duration scale of
     * zero) is on; every movement of the app then shows its end at once.
     */
    fun animationsOn(): Boolean {
        return ValueAnimator.areAnimatorsEnabled()
    }

    /**
     * Takes nothing; gives back how a part that changes its height in place grows or shrinks (a header whose title
     * takes fewer lines): in PAGE_CHANGE_MS, or at once when animations are removed.
     */
    fun sizeChange(): FiniteAnimationSpec<IntSize> {
        if (!animationsOn()) {
            return snap()
        }
        return tween(durationMillis = PAGE_CHANGE_MS, easing = standard)
    }

    /**
     * Takes nothing; gives back how words that change in place fade from the old to the new (the words of Gallito's
     * card, Tell's question, the words of a note): a fade of PAGE_CHANGE_MS, or at once when animations are removed.
     */
    fun wordsFade(): FiniteAnimationSpec<Float> {
        if (!animationsOn()) {
            return snap()
        }
        return tween(durationMillis = PAGE_CHANGE_MS, easing = standard)
    }
}

package com.localingo.view.core

// GallitoHint.kt
//
// What this file does: it runs the hint of one step of a task: Gallito shows the learner the key that moves the task
// on (the step's main key):
// - "Peek, then lift": when the learner makes no progress, he flies off and peeks out from behind the key, then waits
// calmly (GallitoLayer.peekBehind); if there is still no progress 10 s later, he comes back and lifts the key twice
// (GallitoLayer.offerButton). Where he cannot peek he lifts at once; where he cannot lift either he stands beside the
// key as the old guide did (GallitoLayer.guide; with "Remove animations" this is a still pose beside it).
// - "4 s, then 10 s": the first time the learner meets the step he comes after 4 s without progress, afterwards after
// 10 s. Progress is a tap on something that does something, a drag, or typing (the clock waits while a text box has
// the keyboard); a tap on something that does nothing does not count (HintTouches).
// - "Hint on the 2nd tap": two taps on something that does nothing, 5 s apart at most, bring the hint at once.
// He goes home when the step's need clears, when the screen is hidden, or when the learner taps the key; after that
// tap he does not come back while the screen stays shown. Gallito is decoration and hidden from screen readers: the
// key's own words are the hint for them.
//
// How it fits: a screen makes one GallitoHint for its main key with the step's name ("checkin.focus"), calls update
// from its render with the step's need (true while the step waits for the learner), and stop when it is hidden. The
// steps the learner has met are kept by the app services (firstTimeOnStep, markStepSeen).

import android.os.SystemClock
import android.view.View
import android.widget.EditText
import com.localingo.R
import com.localingo.controller.core.AppServices
import com.localingo.view.ui.GallitoView

// The waits: 4 s without progress the first time on a step, 10 s afterwards, and 10 s more before the lift.
private const val FIRST_WAIT_MS: Long = 4_000L
private const val LATER_WAIT_MS: Long = 10_000L
private const val LIFT_AFTER_MS: Long = 10_000L

// Two taps on something that does nothing, this close, bring the hint at once.
private const val DEAD_TAPS_MS: Long = 5_000L

// How long the lift lasts (the reactions work's OfferMove, about 2.4 s), with a little room: after it, the hint's wait
// starts again, so a learner who still makes no progress is shown the way again.
private const val OFFER_MS: Long = 3_000L

// What Gallito does for the hint now.
private enum class Shown { NONE, PEEK, LIFTING, OFFER, GUIDE }

/**
 * The hint of the step named [stepKey], which shows the key [target]; [disc] is the screen's Gallito (the old guide
 * flies from it), or null. With [firstWaitEveryTime] the hint comes after the first wait (4 s) each time the screen
 * shows, not only the first time on the step.
 */
class GallitoHint(
    private val target: View,
    private val stepKey: String,
    private val disc: GallitoView? = null,
    private val firstWaitEveryTime: Boolean = false,
) {

    // The need as the last render said it, when it was first true on this showing, and what Gallito does now.
    private var need: Boolean = false
    private var armedAt: Long = 0L
    private var shown: Shown = Shown.NONE

    // Whether a wait is scheduled, whether the learner tapped the key on this showing, and the last dead tap.
    private var waiting: Boolean = false
    private var tapped: Boolean = false
    private var lastDeadTap: Long = 0L

    // When the peek began (the lift waits 10 s without progress from then).
    private var peekedAt: Long = 0L

    // The disc the old guide left (it shows him again when he is back), or null.
    private var left: GallitoView? = null

    // What runs when a wait is over, when the lift's wait is over, when the lift is over, and when a dead tap comes.
    private val go: Runnable = Runnable { waitOver() }
    private val lift: Runnable = Runnable { liftNow() }
    private val offerOver: Runnable = Runnable { afterOffer() }
    private val deadTap: () -> Unit = { deadTapped() }

    /** Called from the screen's render with its [need]. Renders often come, so a running wait is not started again. */
    fun update(need: Boolean) {
        this.need = need
        if (!need) {
            leave()
            return
        }
        // The clock starts when the step is first shown waiting; dead taps are heard from then on.
        if (armedAt == 0L) {
            armedAt = SystemClock.uptimeMillis()
        }
        val layer = layer()
        if (layer != null) {
            layer.hintTouches.listen(deadTap)
        }
        if (shown == Shown.NONE && !tapped && !waiting) {
            schedule(waitMs())
        }
    }

    /** The screen is hidden: no wait, Gallito home at once, and a fresh start when it is shown again. */
    fun stop() {
        target.removeCallbacks(go)
        target.removeCallbacks(lift)
        target.removeCallbacks(offerOver)
        waiting = false
        val layer = layer()
        if (layer != null) {
            layer.hintTouches.stopListening(deadTap)
            if (shown == Shown.GUIDE) {
                layer.clear()
            } else if (shown == Shown.OFFER) {
                layer.endOffer()
            }
        }
        // The learner met this step (a screen change itself ends a peek).
        if (armedAt != 0L) {
            markSeen()
        }
        back()
        shown = Shown.NONE
        tapped = false
        armedAt = 0L
        lastDeadTap = 0L
    }

    // The wait for this step: 4 s the first time the learner meets it (or every time, with firstWaitEveryTime), else
    // 10 s.
    private fun waitMs(): Long {
        if (firstWaitEveryTime) {
            return FIRST_WAIT_MS
        }
        val services = appServices()
        if (services != null && services.firstTimeOnStep(stepKey)) {
            return FIRST_WAIT_MS
        }
        return LATER_WAIT_MS
    }

    // Starts a wait of [ms] milliseconds.
    private fun schedule(ms: Long) {
        waiting = true
        target.removeCallbacks(go)
        target.postDelayed(go, ms)
    }

    // The wait is over: Gallito shows the way, unless the learner made progress meanwhile (the rest of the wait
    // follows) or types (the wait starts again).
    private fun waitOver() {
        waiting = false
        val layer = layer()
        if (layer == null || !need || shown != Shown.NONE || tapped) {
            return
        }
        // A key that is not on the screen now (its screen is under another one) is not shown; the wait goes on.
        if (!target.isShown) {
            schedule(LATER_WAIT_MS)
            return
        }
        val wait = waitMs()
        val quiet = SystemClock.uptimeMillis() - maxOf(layer.hintTouches.lastProgress, armedAt)
        if (quiet < wait) {
            schedule(wait - quiet)
            return
        }
        // A text box with the keyboard: the learner is typing, which is progress.
        val focused = target.rootView.findFocus()
        if (focused is EditText) {
            schedule(wait)
            return
        }
        showTheWay(layer)
    }

    // A tap on something that does nothing: the second one within 5 s brings the hint at once.
    private fun deadTapped() {
        // Only the hint of the key on the screen counts dead taps.
        if (!target.isShown) {
            return
        }
        val now = SystemClock.uptimeMillis()
        val second = lastDeadTap != 0L && now - lastDeadTap <= DEAD_TAPS_MS
        lastDeadTap = now
        if (!second || !need || shown != Shown.NONE || tapped) {
            return
        }
        val layer = layer()
        if (layer == null) {
            return
        }
        target.removeCallbacks(go)
        waiting = false
        lastDeadTap = 0L
        showTheWay(layer)
    }

    // Gallito shows the key: the peek first, else the lift, else the old guide beside it; with none of them free, the
    // wait starts again (a scroll may free a place).
    private fun showTheWay(layer: GallitoLayer) {
        markSeen()
        if (layer.peekBehind(target, { keyTapped() })) {
            shown = Shown.PEEK
            peekedAt = SystemClock.uptimeMillis()
            target.postDelayed(lift, LIFT_AFTER_MS)
            return
        }
        if (layer.offerButton(target, { keyTapped() })) {
            shown = Shown.OFFER
            target.postDelayed(offerOver, OFFER_MS)
            return
        }
        // The old guide: from the screen's Gallito when it is shown, else from beyond the window's edge.
        var from: GallitoView? = null
        if (disc != null && disc.isShown) {
            from = disc
        }
        val home = if (from != null) layer.homeOf(from) else layer.edgeSpot()
        if (layer.guide(target, home, { keyTapped() })) {
            shown = Shown.GUIDE
            if (from != null) {
                from.away = true
            }
            left = from
            return
        }
        schedule(LATER_WAIT_MS)
    }

    // 10 s after the peek: with still no progress, he comes back from behind the key and lifts it twice. Progress
    // meanwhile gives the learner another 10 s.
    private fun liftNow() {
        if (shown != Shown.PEEK || !need || tapped) {
            return
        }
        val layer = layer()
        if (layer == null) {
            return
        }
        val progress = layer.hintTouches.lastProgress
        if (progress > peekedAt) {
            peekedAt = progress
            target.postDelayed(lift, LIFT_AFTER_MS - (SystemClock.uptimeMillis() - progress))
            return
        }
        shown = Shown.LIFTING
        layer.endPeek({ offerAfterPeek() })
    }

    // He is home from the peek: the lift, when the step still waits.
    private fun offerAfterPeek() {
        if (shown != Shown.LIFTING) {
            return
        }
        shown = Shown.NONE
        val layer = layer()
        if (layer == null || !need || tapped) {
            return
        }
        if (layer.offerButton(target, { keyTapped() })) {
            shown = Shown.OFFER
            target.postDelayed(offerOver, OFFER_MS)
        }
    }

    // The lift is over and he is home: the wait starts again from now (the learner may still need the way).
    private fun afterOffer() {
        if (shown != Shown.OFFER) {
            return
        }
        shown = Shown.NONE
        armedAt = SystemClock.uptimeMillis()
        if (need && !tapped) {
            schedule(LATER_WAIT_MS)
        }
    }

    // The learner tapped the key: the hint is done for this showing of the screen.
    private fun keyTapped() {
        tapped = true
        markSeen()
        leave()
    }

    // He goes home (the need cleared, or the key was tapped).
    private fun leave() {
        target.removeCallbacks(go)
        target.removeCallbacks(lift)
        target.removeCallbacks(offerOver)
        waiting = false
        val layer = layer()
        if (layer == null) {
            back()
            shown = Shown.NONE
            return
        }
        if (shown == Shown.PEEK || shown == Shown.LIFTING) {
            layer.endPeek({})
        } else if (shown == Shown.OFFER) {
            layer.endOffer()
        } else if (shown == Shown.GUIDE) {
            layer.home({ back() })
        }
        shown = Shown.NONE
    }

    // The old guide's Gallito is back in his place: the screen's Gallito shows him again.
    private fun back() {
        val disc = left
        if (disc != null) {
            disc.away = false
        }
        left = null
    }

    // The learner met this step: its hint comes after 10 s from now on.
    private fun markSeen() {
        val services = appServices()
        if (services != null) {
            services.markStepSeen(stepKey)
        }
    }

    // The window's layer, found from the target's window (null while the target is not in a window).
    private fun layer(): GallitoLayer? {
        return target.rootView.findViewById(R.id.gallito_layer)
    }

    // The app's services (null before the app made them).
    private fun appServices(): AppServices? {
        val app = target.context.applicationContext
        if (app is App) {
            return app.services
        }
        return null
    }
}

/**
 * The hints of one screen, made from [keys]: each a main key and the name of its step ("place.keep"). A step waits for
 * the learner while its key is shown: the key and every parent up to [top] (the screen's root) are visible. The screen
 * calls refresh from its render (the hints are updated just after the render, when the views show the new state) and
 * stop when it is hidden.
 */
class ScreenHints(private val top: View, keys: List<Pair<View, String>>) {

    // Each key with its hint.
    private val hints: List<Pair<View, GallitoHint>>

    // What runs after a render.
    private val check: Runnable = Runnable { updateNow() }

    init {
        val made = ArrayList<Pair<View, GallitoHint>>()
        for (entry in keys) {
            made.add(Pair(entry.first, GallitoHint(entry.first, entry.second)))
        }
        hints = made
    }

    /** Updates the hints once the render that calls it is drawn. */
    fun refresh() {
        top.removeCallbacks(check)
        top.post(check)
    }

    /** The screen is hidden: every hint stops. */
    fun stop() {
        top.removeCallbacks(check)
        for (entry in hints) {
            entry.second.stop()
        }
    }

    // Each hint's need: the screen is on the window and its key is shown on it.
    private fun updateNow() {
        val onWindow = top.isShown
        for (entry in hints) {
            entry.second.update(onWindow && shownUpTo(entry.first, top))
        }
    }
}

/** True when [view] and every parent up to [top] are visible (none GONE or INVISIBLE), and [top] holds [view]. */
fun shownUpTo(view: View, top: View): Boolean {
    var current: View? = view
    while (current != null) {
        if (current.visibility != View.VISIBLE) {
            return false
        }
        if (current === top) {
            return true
        }
        val parent = current.parent
        if (parent is View) {
            current = parent
        } else {
            current = null
        }
    }
    return false
}

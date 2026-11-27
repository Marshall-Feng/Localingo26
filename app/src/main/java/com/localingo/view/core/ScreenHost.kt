package com.localingo.view.core

// ScreenHost.kt
//
// What this file does: it shows the screen of the route the learner is on, in the window's screen container. It connects the screen to its presenter when shown
// and disconnects it when hidden, so the presenter, which lives as long as the app's process, never draws on a screen
// that is gone. Since the living stage (the chosen design) every screen is a card floating over one scene: the card leaves the
// sky above it free for Gallito (a tall one on Today, for his big self, the full stage elsewhere). The change of
// screen moves the cards: a pushed screen (or one that takes another's place) rises as a new card, and Back lowers it
// again. The scene behind them moves with them: the Clay shelf's top edge follows the shown card's top edge
// (StageScene). With the phone's "Remove animations" every change is at once.
// Gallito stands on the top edge of each card (StageFrame), so he goes along with it.
//
// How it fits: MainActivity makes one ScreenHost and calls show whenever the navigator changes; the screens come from
// ScreenFactory; the Review key's tap goes to the navigator; the scene behind the cards is StageScene (main_activity.xml),
// and the measures are in StageGeometry. Each screen sits in a StageFrame, which MainActivity has refreshed after every
// state the screen draws (refreshStage). When the window is made again (a new theme or app language, a rotation), the
// host passes what is purely visual on the shown screen from the old window to the new one (saveVisual, restoreVisual).
// The same goes for a screen that another one is pushed over: its page (a group of Settings or of Developer options)
// is kept, and Back shows it again where the learner left it, one level back.
// The host also shows the keys of the sky: the settings key at the top right ("Settings should
// be on top right if exists"), hidden on Settings' pages, the first launch and the setup (settingsKeyShownOn), and the
// terminate key at the top left of a task's screens (terminateKeyShownOn), which ends the whole task; the card's own
// back key goes one stage back. The keys fade out and in with the cards.

import android.animation.ValueAnimator
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import com.localingo.R
import com.localingo.controller.core.AppServices
import com.localingo.controller.core.Route
import com.localingo.controller.quick.settingsKeyShownOn
import com.localingo.controller.quick.terminateKeyShownOn
import com.localingo.view.ui.Motion

// The names under which the window's saved state keeps the route of the shown screen and what that screen saved.
private const val SAVED_ROUTE: String = "shown_route"
private const val SAVED_SCREEN: String = "shown_screen"

/**
 * Shows the screens of [services]' navigator, made by [factory], as cards in [container] over the [scene], with the
 * keys of the window over the sky: [reviewKey] (Today), [settingsKey] and [terminateKey].
 */
class ScreenHost(
    private val services: AppServices,
    private val factory: ScreenFactory,
    private val container: ViewGroup,
    private val reviewKey: View,
    private val scene: StageScene,
    private val settingsKey: View,
    private val terminateKey: View,
) {
    // The screen shown now, or null, and the frame that holds its card and Gallito.
    private var shown: ShownScreen? = null
    private var shownCard: StageFrame? = null

    // The route of the screen that is shown, to tell a change of screen from the same screen shown again (a link that
    // arrives while it is open) and from a window that is made again (a rotation: this host is new, so nothing is shown
    // yet).
    private var shownRoute: Route? = null

    // How deep the back stack was when the last screen was shown, to tell a pushed screen (deeper) from a screen that
    // was left (less deep) and from one that takes another's place (the same depth).
    private var shownDepth: Int = 0

    // What the screens under the shown one left open (Screen.saveVisual), by their place in the back stack (0: the
    // bottom), with the key of their route, so Back shows each one as it was. Going back to Today forgets them all.
    private val keptVisual: MutableMap<Int, Bundle> = HashMap()
    private val keptRoute: MutableMap<Int, String> = HashMap()

    // The screen that is fading out, which stays in the container until its animation ends, or null.
    private var leaving: View? = null

    // True until the first screen of the window is shown (it does not animate).
    private var firstScreen: Boolean = true

    // A view that takes the touches while a screen fades out (at most 300 ms), so a second tap on the back arrow of the
    // screen that is leaving does not go back twice.
    private val blocker: View = View(container.context)

    /**
     * Told once per change of screen, after the new screen is shown and its card has Gallito: the frame that is left
     * (null for the window's first screen), the new frame, the kind of change and how long the cards move (0 when they
     * do not). For Gallito's layer, which moves him from one perch to the next in step with the cards. Null: nobody
     * listens.
     */
    var onScreenChange: ((from: StageFrame?, to: StageFrame, change: ScreenChange, durationMs: Long) -> Unit)? = null

    init {
        blocker.isClickable = true
        // The Review key at the top left of Today opens Review over Today; Review's back key returns.
        reviewKey.setOnClickListener({ services.navigator.go(Route.Review) })
        settingsKey.setOnClickListener({ services.quickSheet.keyTapped() })
        terminateKey.setOnClickListener({ services.terminate.keyTapped() })
    }

    /** Shows the screen of the navigator's current route in place of the one that was shown. */
    fun show() {
        val navigator = services.navigator
        val old = shown
        // The old screen left the back stack (Back, the terminate key): the learner left it on purpose. A screen
        // pushed over it (Settings, a step of the task) is not leaving it: Back shows it again at the same step.
        val leftRoute = shownRoute
        var leftForGood = false
        if (leftRoute != null && leftRoute != navigator.current) {
            leftForGood = !navigator.stack.contains(leftRoute)
        }
        if (old != null && leftForGood) {
            old.left()
        }
        val changed = shownRoute != navigator.current
        val depthNow = navigator.stack.size
        val routeBefore = shownRoute
        // A screen is pushed over the shown one: what the shown one has open is kept for Back.
        if (old != null && routeBefore != null && changed && depthNow > shownDepth) {
            val kept = Bundle()
            old.saveVisual(kept)
            keptVisual[shownDepth - 1] = kept
            keptRoute[shownDepth - 1] = routeBefore.key
        }
        if (old != null) {
            old.detach()
        }
        // The quick sheet belongs to the screen it was opened over: another screen closes it. A window made again (this
        // host has shown nothing yet) shows the same screen, so the sheet stays open.
        if (changed && shownRoute != null) {
            services.quickSheet.screenChanged()
        }
        val depth = navigator.stack.size
        val previous: StageFrame? = shownCard
        val next = factory.create(navigator.current)
        val nextCard = cardFor(next.root, navigator.current)
        // Gallito's plays ask the card, which asks the screen, for the parts he may play on.
        nextCard.screenPlayElements = { next.playElements() }
        // A screen that was still moving out from the last change goes at once.
        leaving = null
        container.removeAllViews()
        // The first screen of the window, a link that shows the same screen again and a window made again (a rotation)
        // do not animate. When it animates there is a previous card (the compiler knows it from this line).
        val animate = changed && !firstScreen && previous != null
        if (animate && depth < shownDepth) {
            // Back: the card under comes first, the one that is left goes down out of sight above it.
            addFull(nextCard)
            addFull(previous)
            leaving = previous
            addFull(blocker)
            val going: View = previous
            lower(going, { endLeaving(going) })
        } else if (animate) {
            // Pushed (or a screen that takes another's place): the new card rises over the one under it, which then
            // leaves.
            addFull(previous)
            addFull(nextCard)
            leaving = previous
            val under: View = previous
            raise(nextCard, { endLeaving(under) })
        } else {
            addFull(nextCard)
        }
        // The shelf goes to the new card's top edge, in step with the cards (at once when nothing animates). There are
        // no tabs, so the scene never slides sideways (its tab index stays 0).
        val cardTop = StageGeometry.cardTopFor(navigator.current, container.resources)
        scene.moveTo(cardTop.toFloat(), 0, animate)
        next.attach()
        shown = next
        shownCard = nextCard
        if (changed) {
            showKeptVisual(next, navigator.current, depth)
        }
        // Gallito steps onto the new card's perch (the screen has drawn its first state).
        nextCard.refresh(next.root)
        // The listener (Gallito's layer) hears what kind of change this is.
        val listener = onScreenChange
        if (listener != null) {
            var change = ScreenChange.AT_ONCE
            var durationMs = 0L
            if (animate) {
                durationMs = StageGeometry.CHANGE_MS
                if (depth < shownDepth) {
                    change = ScreenChange.BACK
                } else {
                    change = ScreenChange.PUSH
                }
            }
            listener(previous, nextCard, change, durationMs)
        }
        shownRoute = navigator.current
        shownDepth = depth
        firstScreen = false
        placeSkyKey(reviewKey, navigator.current == Route.Today, animate)
        placeSkyKey(settingsKey, settingsKeyShownOn(navigator.current), animate)
        placeSkyKey(terminateKey, terminateKeyShownOn(navigator.current), animate)
    }

    // The screen [next] of [route] is shown at the back stack's depth [depth]: when Back brought the learner to it, it
    // shows what it had open when another screen was pushed over it. What was kept for screens above it is dropped, and
    // going back to Today (the stack starts again) drops everything.
    private fun showKeptVisual(next: ShownScreen, route: Route, depth: Int) {
        val index = depth - 1
        val kept = keptVisual[index]
        if (kept != null && keptRoute[index] == route.key) {
            next.restoreVisual(kept)
        }
        val places = ArrayList(keptVisual.keys)
        for (place in places) {
            if (place >= index) {
                keptVisual.remove(place)
                keptRoute.remove(place)
            }
        }
    }

    // Shows the key [key] of the sky (the settings key at the top right, the terminate key at the top left) when
    // [shownNow], else hides it. When the cards move ([animate]) and the key comes or goes, it fades with them; with
    // "Remove animations" it changes at once.
    private fun placeSkyKey(key: View, shownNow: Boolean, animate: Boolean) {
        val shownBefore = key.visibility == View.VISIBLE
        key.animate().cancel()
        // Nothing changes, or nothing may move: the key is shown or hidden at once.
        if (shownBefore == shownNow || !animate || !ValueAnimator.areAnimatorsEnabled()) {
            key.alpha = 1f
            showSkyKey(key, shownNow)
            return
        }
        // Half the change to fade out (it goes) or, after half the change, to fade in (it comes).
        val half = StageGeometry.CHANGE_MS / 2
        if (shownBefore) {
            val fadeOut = key.animate()
            fadeOut.alpha(0f)
            fadeOut.setDuration(half)
            fadeOut.withEndAction({
                showSkyKey(key, false)
                key.alpha = 1f
            })
            fadeOut.start()
        } else {
            showSkyKey(key, true)
            key.alpha = 0f
            val fadeIn = key.animate()
            fadeIn.alpha(1f)
            fadeIn.setStartDelay(half)
            fadeIn.setDuration(half)
            fadeIn.start()
        }
    }

    // The key [key] is shown when [shown], else hidden.
    private fun showSkyKey(key: View, shown: Boolean) {
        if (shown) {
            key.visibility = View.VISIBLE
        } else {
            key.visibility = View.GONE
        }
    }

    // The frame for the screen [root] of [route]: its card (the style work's StageCard: the cream page as a tile on a
    // sand ledge, with a soft shadow over the scene), the sky of the stage above it and a small margin at the sides and
    // the bottom (the screen fills the card); and Gallito on the route's perch.
    private fun cardFor(root: View, route: Route): StageFrame {
        val context = container.context
        val margin = StageGeometry.cardMargin(context.resources)
        // The card makes the screen as large as fits (CardZoom); the screen is cut to its rounded corners.
        val card = CardZoom(context)
        card.clipToOutline = true
        // A screen shown again may still sit in its last card: it moves to the new one.
        val oldParent = root.parent
        if (oldParent is ViewGroup) {
            oldParent.removeView(root)
        }
        card.addView(root, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT))
        val params = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        params.setMargins(margin, StageGeometry.cardTopFor(route, context.resources), margin, margin)
        card.layoutParams = params
        return StageFrame(context, card, StageGeometry.perchFor(route, context.resources))
    }

    /**
     * The shown screen drew a state, which may show another page with its own Gallito: the frame puts the right one on
     * the stage.
     */
    fun refreshStage() {
        val current = shown
        val frame = shownCard
        if (current != null && frame != null) {
            frame.refresh(current.root)
        }
    }

    // A pushed screen's [card] rises from below the window to its place; [onEnd] runs when it is there.
    private fun raise(card: View, onEnd: () -> Unit) {
        card.translationY = container.height.toFloat()
        val animator = card.animate()
        animator.translationY(0f)
        animator.setDuration(StageGeometry.CHANGE_MS)
        animator.setInterpolator(Motion.EMPHASIZED_DECELERATE)
        animator.withEndAction({ onEnd() })
        animator.start()
    }

    // The [card] that is left goes down below the window; [onEnd] runs when it is gone.
    private fun lower(card: View, onEnd: () -> Unit) {
        val animator = card.animate()
        animator.translationY(container.height.toFloat())
        animator.setDuration(StageGeometry.CHANGE_MS)
        animator.setInterpolator(Motion.EMPHASIZED_ACCELERATE)
        animator.withEndAction({ onEnd() })
        animator.start()
    }

    // Adds [view] to the container at its full size (a card keeps the margins it was given).
    private fun addFull(view: View) {
        if (view.layoutParams != null) {
            container.addView(view)
            return
        }
        container.addView(view, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT))
    }

    // The old screen [view] has faded out: it and the touch blocker leave the container (unless another change already
    // cleared them).
    private fun endLeaving(view: View) {
        container.removeView(view)
        if (leaving === view) {
            container.removeView(blocker)
            leaving = null
        }
    }

    /**
     * True when the back gesture would do something in the app: a screen is pushed, or the shown screen has a page of
     * its own open. Else the system's own "back to home" applies.
     */
    fun canGoBack(): Boolean {
        if (services.navigator.stack.size > 1) {
            return true
        }
        val current = shown
        return current != null && current.canGoBack()
    }

    /**
     * The back gesture: the screen may use it for a page of its own, else the app goes back one screen. Gives back
     * false at Today (the root), and the caller then closes the app.
     */
    fun back(): Boolean {
        val current = shown
        if (current != null && current.onBack()) {
            return true
        }
        return services.navigator.back()
    }

    /**
     * The window is about to be made again: the shown screen writes what is purely visual (Screen.saveVisual) into
     * [saved], the window's saved state, with the key of its route.
     */
    fun saveVisual(saved: Bundle) {
        val current = shown
        val route = shownRoute
        if (current == null || route == null) {
            return
        }
        val screenState = Bundle()
        current.saveVisual(screenState)
        saved.putString(SAVED_ROUTE, route.key)
        saved.putBundle(SAVED_SCREEN, screenState)
    }

    /**
     * The window was made again and has shown its first screen: when it is the screen that wrote [saved] (the same
     * route), the screen shows itself as it was (Screen.restoreVisual). Another route (the app's process was started
     * again, on Today) leaves the screen as it is.
     */
    fun restoreVisual(saved: Bundle) {
        val current = shown
        val route = shownRoute
        if (current == null || route == null) {
            return
        }
        if (saved.getString(SAVED_ROUTE) != route.key) {
            return
        }
        val screenState = saved.getBundle(SAVED_SCREEN)
        if (screenState == null) {
            return
        }
        current.restoreVisual(screenState)
    }

    /** Disconnects the screen from its presenter, for good (the window is being destroyed). */
    fun detach() {
        val current = shown
        if (current != null) {
            current.detach()
        }
        shown = null
        shownCard = null
        leaving = null
        container.removeAllViews()
    }
}

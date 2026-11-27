package com.localingo.view.ui

// GallitoView.kt
//
// What this file does: it shows Gallito in a mood by playing its parts (GallitoMood, GallitoPlayer): the start part
// once, the loop part again and again, the end part when the mood changes; a one-shot plays (after its start) once and
// shows its follow-up. Nothing moves while the view is hidden, with "Remove animations" on, or in a still pose. The
// view draws his disc (bg_disc, tinted when Developer options chose other colors for him, GallitoColorFiles.kt; an
// avatar file draws the same disc over it, cropped by DiscCrop.kt); while he is out guiding (away) it shows empty. A
// screen reader skips him: he is decoration.
//
// On the living stage (onStage) the view draws no disc: it is the whole avatar canvas, and he stands on the top edge of
// the screen's card (StageFrame puts him there).
//
// How it fits: screens put a GallitoView in their layouts and call show (and pulse); GallitoHint sets away while he is
// out on the GallitoLayer. ScreenHost lifts the one a layout marks for the stage onto the screen's StageFrame.

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Matrix
import android.util.AttributeSet
import android.widget.ImageView
import com.localingo.R

/**
 * Gallito in his disc. "@JvmOverloads" makes the two constructors Android uses (with and without [attrs], the
 * attributes of a layout).
 */
class GallitoView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : ImageView(context, attrs) {

    private val player: GallitoPlayer = GallitoPlayer(context)
    private val crop: Matrix = Matrix()

    // The mood shown, and whether it moves.
    private var mood: GallitoMood? = null
    private var moving: Boolean = true

    // The mood whose layout (disc or room around him) is applied, and whether the mood waits to be shown (it was asked
    // for while the view was hidden).
    private var look: GallitoMood? = null
    private var waiting: Boolean = false

    // The pending end of a pulse, or null.
    private var pulseEnd: Runnable? = null

    init {
        contentDescription = null
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        setImageDrawable(player.drawable)
        showDisc()
    }

    /**
     * True on the living stage: no disc, the whole avatar canvas, the files played without their disc (DiscCrop.kt,
     * placeOnStage). The mood shown starts again in the new look.
     */
    var onStage: Boolean = false
        set(value) {
            if (field == value) {
                return
            }
            field = value
            player.onStage = value
            if (value) {
                background = null
            } else {
                showDisc()
            }
            look = null
            val current = mood
            if (current != null) {
                begin(current)
            }
        }

    // Draws his disc behind him (bg_disc), tinted when Developer options chose other colors for him
    // (GallitoColorFiles.kt; no tint in his own colors).
    private fun showDisc() {
        setBackgroundResource(R.drawable.bg_disc)
        backgroundTintList = GallitoColorFiles.discTint(context)
    }

    /** The diameter of his disc in pixels (on the stage, the disc he would have: half the view's width). */
    val discDiameter: Float
        get() {
            if (onStage) {
                return width / STAGE_WIDTH
            }
            return height.toFloat()
        }

    /** How far the middle of his disc is from the view's top, in pixels. */
    val discMiddle: Float
        get() {
            if (onStage) {
                return discDiameter * STAGE_MIDDLE
            }
            return height / 2f
        }

    /** True while he is out guiding (GallitoHint): the disc shows empty, and his mood starts again when he is back. */
    var away: Boolean = false
        set(value) {
            field = value
            showOrHide()
            val current = mood
            if (current != null) {
                begin(current)
            }
        }

    /**
     * True on the living stage, where the stage's one Gallito (view/core/StageGallito.kt) draws him: this view draws
     * nothing and only says which mood the screen shows (shownMood) and where his perch is (its place). It keeps
     * playing its moods unseen, so a one-shot still settles into its follow-up mood in time.
     */
    var held: Boolean = false
        set(value) {
            field = value
            // Held, nobody sees this view's drawing: its moods keep their time but it is not drawn again each frame.
            player.drawn = !value
            showOrHide()
        }

    /** The mood the screen shows now, or null before the first; and whether it moves. */
    val shownMood: GallitoMood?
        get() {
            return mood
        }
    val shownMoving: Boolean
        get() {
            return moving
        }

    /** Called after every mood the screen shows, while [held] (the stage's Gallito draws it then). */
    var onShown: (() -> Unit)? = null

    // He is seen in this view unless he is out guiding or held by the stage.
    private fun showOrHide() {
        if (away || held) {
            imageAlpha = 0
        } else {
            imageAlpha = 255
        }
    }

    // True when he may move now: the mood moves, he is home, and the phone's animations are on.
    private fun animated(): Boolean {
        return moving && !away && ValueAnimator.areAnimatorsEnabled()
    }

    /**
     * Shows the mood [next] (nothing when it is shown already); [animate] false shows its still pose, for an old chat
     * line.
     */
    fun show(next: GallitoMood, animate: Boolean = true) {
        if (next == mood && animate == moving) {
            return
        }
        cancelPulse()
        val previous = mood
        mood = next
        moving = animate
        // The mood that leaves plays its end part first, when it has one and he may move; then the new mood begins
        // (unless another mood was asked for meanwhile).
        var leaving: Int? = null
        if (previous != null) {
            leaving = previous.end
        }
        if (previous != null && leaving != null && animate && isShown && animated()) {
            layoutFor(previous)
            player.play(leaving, false, {
                if (mood === next) {
                    begin(next)
                }
            })
        } else {
            begin(next)
        }
        val shown = onShown
        if (held && shown != null) {
            shown()
        }
    }

    /**
     * Shows [mood] for [millis] milliseconds and then [then]: one beat of a longer screen (the answer of a review
     * card).
     */
    fun pulse(mood: GallitoMood, then: GallitoMood, millis: Long = 1000) {
        show(mood)
        val end = Runnable { show(then) }
        pulseEnd = end
        postDelayed(end, millis)
    }

    // Drops the pending end of a pulse, if there is one.
    private fun cancelPulse() {
        val end = pulseEnd
        if (end != null) {
            removeCallbacks(end)
            pulseEnd = null
        }
    }

    // Starts the chain of the mood [shown], or shows its still pose when it must not move or the view is hidden.
    private fun begin(shown: GallitoMood) {
        waiting = animated() && !isShown
        if (!animated() || !isShown) {
            // A one-shot's still pose is the mood it settles into.
            var still = shown
            if (shown.oneShot) {
                val after = shown.then
                if (after != null) {
                    still = after
                }
            }
            layoutFor(still)
            player.still(still.loop)
            fit(still)
            return
        }
        layoutFor(shown)
        // A start part, when the mood has one, plays once before the loop (also for a one-shot: WELCOME drops into the
        // disc, then waves).
        val start = shown.start
        if (start != null) {
            player.play(start, false, {
                if (mood === shown) {
                    playLoop(shown)
                }
            })
        } else {
            playLoop(shown)
        }
        fit(shown)
    }

    // The loop part of [shown]: again and again, or once for a one-shot, which then shows its follow-up mood (unless
    // another mood was asked for meanwhile).
    private fun playLoop(shown: GallitoMood) {
        player.play(shown.loop, !shown.oneShot, {
            val after = shown.then
            if (mood === shown && after != null) {
                show(after)
            }
        })
    }

    // Lays the mood [shown] out in the disc: an avatar file fills it (cropped by its matrix, DiscCrop.kt), the other
    // files get room around Gallito. Nothing changes when the last mood laid out had the same kind of file.
    private fun layoutFor(shown: GallitoMood) {
        val previous = look
        val changed = previous == null || previous.inDisc != shown.inDisc
        look = shown
        if (!changed) {
            return
        }
        // On the stage both kinds of file are placed by a matrix, with no room around (placeOnStage).
        if (onStage) {
            setPadding(0, 0, 0, 0)
            scaleType = ScaleType.MATRIX
            return
        }
        var space = looseSpace(width)
        if (shown.inDisc) {
            space = 0
        }
        setPadding(space, space, space, space)
        if (shown.inDisc) {
            scaleType = ScaleType.MATRIX
        } else {
            scaleType = ScaleType.FIT_CENTER
        }
    }

    // On the stage, places either kind of file (placeOnStage). Else crops an avatar canvas to the disc (DiscCrop.kt);
    // nothing to do for the other files. Nothing either before the view or the file has a size.
    private fun fit(shown: GallitoMood) {
        if (onStage && width > 0 && drawable.intrinsicWidth > 0) {
            placeOnStage(crop, width, drawable.intrinsicWidth, shown.inDisc)
            imageMatrix = crop
            return
        }
        if (!shown.inDisc || width == 0 || drawable.intrinsicWidth <= 0) {
            return
        }
        cropToDisc(crop, width, drawable.intrinsicWidth)
        imageMatrix = crop
    }

    // A new size: the layout and the crop are made again for it.
    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        val laidOut = look
        if (laidOut != null) {
            look = null
            layoutFor(laidOut)
            fit(laidOut)
        }
    }

    // A hidden view stops moving (the battery); it moves again when it is shown (a mood asked for while hidden begins
    // then).
    override fun onVisibilityAggregated(isVisible: Boolean) {
        super.onVisibilityAggregated(isVisible)
        if (!isVisible) {
            player.pause()
        } else if (waiting) {
            val current = mood
            if (current != null) {
                begin(current)
            }
        } else {
            player.resume()
        }
    }

    override fun onDetachedFromWindow() {
        cancelPulse()
        player.stop()
        super.onDetachedFromWindow()
    }
}

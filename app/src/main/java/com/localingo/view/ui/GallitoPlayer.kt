package com.localingo.view.ui

// GallitoPlayer.kt
//
// What this file does: it plays Gallito's files (res/raw/gallito_*.json, the designers' animations and the artist's)
// with the app's own rig engine. A part is one file: it plays once or again and again, and may tell its end. Time runs
// on the framework's ValueAnimator, so the phone's "Remove animations" setting applies (GallitoView then shows a still
// pose). A part that is replaced never tells its end (a generation number says which part is the current one). The
// files come from res/raw only: nothing is read from anywhere else.
//
// How it fits: GallitoView owns one GallitoPlayer and shows its drawable (a RigDrawable).

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.drawable.Drawable
import android.os.Handler
import android.os.Looper
import android.view.animation.LinearInterpolator
import com.localingo.R

/** Plays one Gallito file at a time on its drawable. [context] gives the files of res/raw. */
class GallitoPlayer(private val context: Context) {

    private val rig: RigDrawable = RigDrawable()

    init {
        // His disc takes the color of the learner's theme (gallito_disc); his own colors never change. The context is
        // the window's, so it gives the theme's value.
        rig.discColor = context.getColor(R.color.gallito_disc)
    }

    // The main thread's queue: the end of a part is told on it.
    private val main: Handler = Handler(Looper.getMainLooper())

    // The clock of the part that plays, or null.
    private var clock: ValueAnimator? = null

    // Which part is the current one (a new part takes the next number), and whether it was running when it was paused.
    private var generation: Int = 0
    private var wasPlaying: Boolean = false

    /** True on the living stage: the files are played without his disc (RigDrawable.fileOnStage). */
    var onStage: Boolean = false

    /**
     * False while nobody sees this player's drawing (the view is held by the stage, whose one Gallito draws him): its
     * parts still run on time and tell their end, but the drawable is not moved to each frame, so the screen is not
     * drawn again for a picture nobody sees. Seen again, the drawable
     * shows at once the frame the clock is at (a part that played once may have ended while unseen).
     */
    var drawn: Boolean = true
        set(value) {
            field = value
            val running = clock
            if (value && running != null) {
                rig.frame = (running.animatedValue as Float).toDouble()
            }
        }

    /** The drawable an ImageView shows; it draws the part that plays now. */
    val drawable: Drawable
        get() {
            return rig
        }

    // Makes the file [raw] the part shown (without his disc on the stage). A missing or broken file fails at once, with
    // its name.
    private fun load(raw: Int) {
        if (onStage) {
            rig.show(RigDrawable.fileOnStage(context, raw))
        } else {
            rig.show(RigDrawable.file(context, raw))
        }
    }

    // Ends the part that plays without telling its end: its listeners are taken off before it is cancelled.
    private fun release() {
        generation = generation + 1
        val running = clock
        if (running != null) {
            running.removeAllListeners()
            running.cancel()
        }
        clock = null
    }

    /**
     * Plays the file [raw] from its first frame: once, or again and again when [repeat]. [onEnd] is called on the main
     * thread when a part that plays once ends (and not when it was replaced first).
     */
    fun play(raw: Int, repeat: Boolean, onEnd: (() -> Unit)? = null) {
        release()
        val mine = generation
        load(raw)
        val file = rig.comp
        if (file == null) {
            return
        }
        rig.frame = 0.0
        // The clock runs from frame 0 to the last frame at the file's frame rate, at constant speed (a linear
        // interpolator).
        val animator = ValueAnimator.ofFloat(0f, file.frames.toFloat())
        animator.duration = (file.frames / file.frameRate * 1000).toLong()
        animator.interpolator = LinearInterpolator()
        if (repeat) {
            animator.repeatCount = ValueAnimator.INFINITE
        } else {
            animator.repeatCount = 0
        }
        // At each tick of the clock the drawable shows the frame the clock is at (only while the drawing is seen).
        animator.addUpdateListener({ updated ->
            if (drawn) {
                rig.frame = (updated.animatedValue as Float).toDouble()
            }
        })
        if (onEnd != null) {
            animator.addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    // Told on the main thread, and only while this part is still the current one.
                    main.post({
                        if (mine == generation) {
                            onEnd()
                        }
                    })
                }
            })
        }
        clock = animator
        animator.start()
    }

    /** Shows the first frame of the file [raw] and does not move (the still pose). */
    fun still(raw: Int) {
        release()
        load(raw)
        rig.frame = 0.0
        wasPlaying = false
    }

    /** Pauses what plays (the view is hidden); resume goes on only if something was playing. */
    fun pause() {
        val running = clock
        wasPlaying = running != null && running.isRunning
        if (running != null) {
            running.pause()
        }
    }

    /** Goes on with the part that was paused, if it was playing. */
    fun resume() {
        val paused = clock
        if (wasPlaying && paused != null) {
            paused.resume()
        }
        wasPlaying = false
    }

    /** Ends the part for good (the view is detached). */
    fun stop() {
        release()
    }
}

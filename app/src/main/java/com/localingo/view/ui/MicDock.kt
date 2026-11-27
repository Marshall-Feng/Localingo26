package com.localingo.view.ui

// MicDock.kt
//
// What this file does: it is the microphone of the app (Figma: the component "Mic dock"): a dark disc inside three
// rings with its words under it. A tap starts listening (onHold) and the next tap stops it (onRelease); a screen reader's double tap is the same click. While it listens the disc is
// terracotta, the rings are filled, the icon is a sound wave and the words say it is listening, so color never says it
// alone. When the listening ends by itself (an answer, an error, a refused microphone), the next tap starts again. A
// screen can ask for a round close button under the words with showClose. The dock decides nothing: it draws what it
// is told and reports the taps. Once the phone really listens (the screen says so with hearing) it also tells
// Gallito's layer, which brings Gallito close to listen
// and has the dock glide its disc and close button aside (glide), so he never covers them all; not for a screen
// reader's touch exploration, where moving the buttons would lose the learner's place. While the disc is aside, a tap
// where it rests stops the listening too: the learner taps the same place twice, to start and to stop (the final walk,
//: the second tap hit nothing and the recording went on until a silence ended it).
//
// How it fits: the check-in and the practice put one in their layouts and pass the touches to their
// presenters' VoiceCapture. Its inside is ui_mic_dock.xml. GallitoLayer (learnerSpeaking) and its close-up
// (GallitoCloseUp) move it aside.

import android.content.Context
import android.graphics.Matrix
import android.graphics.Rect
import android.util.AttributeSet
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.accessibility.AccessibilityManager
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import com.localingo.R
import com.localingo.view.core.GallitoLayer

/**
 * The mic dock. "@JvmOverloads" makes the two constructors Android uses (with and without [attrs], the attributes of
 * a layout).
 */
class MicDock @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : LinearLayout(context, attrs) {

    private val rings: View
    private val mic: ImageButton
    private val label: TextView
    private val close: ImageButton

    /** Called by the tap that starts listening. */
    var onHold: (() -> Unit)? = null

    /** Called by the tap that stops listening. */
    var onRelease: (() -> Unit)? = null

    /**
     * The view that shows the words heard so far, or null (the screen sets it). While Gallito listens close by, his
     * layer draws it again over him, so the learner can always read what the phone heard.
     */
    var heardWords: View? = null

    // Whether a tap started listening that has not ended yet, and whether Gallito was told the learner speaks.
    private var started: Boolean = false
    private var gallitoTold: Boolean = false

    // The close button's move while Gallito's close-up glides it aside.
    private val closeMove: Matrix = Matrix()

    // Whether the disc is moved aside now (glide), whether the touch under way started where it rests (it counts as a
    // touch on the disc), and the disc where it is drawn (with its move), in the dock's pixels.
    private var discMoved: Boolean = false
    private var restingTouch: Boolean = false
    private val movedDisc: Rect = Rect()

    init {
        orientation = VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        View.inflate(context, R.layout.ui_mic_dock, this)
        rings = findViewById(R.id.mic_rings)
        mic = findViewById(R.id.mic_button)
        label = findViewById(R.id.mic_label)
        close = findViewById(R.id.mic_close)
        // A tap (or a screen reader's double tap) starts or stops listening.
        mic.setOnClickListener({ clicked() })
    }

    /**
     * Draws the dock: [listening] makes the disc terracotta with the sound wave, and [label] is the words under it
     * ("Tap to talk" at rest). [enabled] false dims it. [hearing]: the phone's recognizer is ready and really listens
     * (not only getting ready); that is when Gallito is told the learner speaks, so he never comes for a start that
     * fails at once or a permission question (look-preview and this work).
     */
    fun show(listening: Boolean, label: String, enabled: Boolean = true, hearing: Boolean = false) {
        rings.isActivated = listening
        mic.isActivated = listening
        mic.isEnabled = enabled
        if (listening) {
            mic.setImageResource(R.drawable.ic_graphic_eq)
        } else {
            mic.setImageResource(R.drawable.ic_mic_filled)
        }
        this.label.text = label
        // The phone listens now, for a listening a tap started: Gallito comes close (once).
        if (listening && hearing && started) {
            tellGallito(true)
        }
        // The state says the listening ended (an answer, an error, a refused microphone): the next tap starts again,
        // and Gallito goes back.
        if (!listening && started) {
            started = false
            tellGallito(false)
        }
    }

    /** Shows a round close button under the words that calls [onClick], or hides it (null). */
    fun showClose(onClick: (() -> Unit)?) {
        if (onClick == null) {
            close.visibility = GONE
        } else {
            close.visibility = VISIBLE
        }
        close.setOnClickListener({
            if (onClick != null) {
                onClick()
            }
        })
    }

    // Tells Gallito's layer that the learner started ([speaking]) or stopped speaking into the disc, each only once;
    // not while a screen reader explores by touch (his close-up would move the buttons from under the learner).
    private fun tellGallito(speaking: Boolean) {
        if (speaking == gallitoTold) {
            return
        }
        if (speaking && touchExploring()) {
            return
        }
        gallitoTold = speaking
        val layer = rootView.findViewById<GallitoLayer>(R.id.gallito_layer)
        if (layer != null) {
            layer.learnerSpeaking(this, speaking)
        }
    }

    // True while a screen reader explores the screen by touch.
    private fun touchExploring(): Boolean {
        val accessibility = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager
        return accessibility.isTouchExplorationEnabled
    }

    /**
     * Moves the disc by ([discX], [discY]) pixels at [discScale] times its size, and the close button by ([closeX],
     * [closeY]); the words under the disc show at [wordsAlpha]. Gallito's close-up calls it at every frame while he is
     * close; (0, 0, 1, 0, 0, 1) puts everything back. The disc can still be tapped to stop while it is moved, where it
     * is drawn and where it rests (dispatchTouchEvent). The
     * disc's frame is a holder and moves by its own translation; the close button is a key, whose own translation
     * belongs to its press, so it moves by an animation matrix (cleared when it is back).
     */
    fun glide(discX: Float, discY: Float, discScale: Float, closeX: Float, closeY: Float, wordsAlpha: Float) {
        discMoved = discX != 0f || discY != 0f || discScale != 1f
        rings.translationX = discX
        rings.translationY = discY
        rings.scaleX = discScale
        rings.scaleY = discScale
        if (closeX == 0f && closeY == 0f) {
            close.animationMatrix = null
        } else {
            closeMove.setTranslate(closeX, closeY)
            close.animationMatrix = closeMove
        }
        label.alpha = wordsAlpha
    }

    /**
     * The top of the record button's rings in the window at rest (pixels): the top of the area Gallito may cover while
     * the learner speaks, so the words above it stay clear.
     */
    fun restingTop(): Float {
        val place = IntArray(2)
        getLocationInWindow(place)
        return place[1] + rings.top.toFloat()
    }

    /**
     * Where the middles of the disc ([disc]) and of the close button ([close]) are in the window at rest, as (x, y)
     * pixels: their places in the dock, which itself never moves.
     */
    fun restingMiddles(disc: FloatArray, close: FloatArray) {
        val place = IntArray(2)
        getLocationInWindow(place)
        disc[0] = place[0] + rings.left + rings.width / 2f
        disc[1] = place[1] + rings.top + rings.height / 2f
        close[0] = place[0] + this.close.left + this.close.width / 2f
        close[1] = place[1] + this.close.top + this.close.height / 2f
    }

    /**
     * Passes a touch on the dock ([event], in the dock's pixels) to the view under it, except one that starts where the
     * disc rests while the disc is moved aside (and not on the disc where it is drawn): that touch is the dock's, and
     * when it ends there it is a tap on the disc (the same click as on the disc itself). Gives back true when the touch
     * was taken.
     */
    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        val action = event.actionMasked
        // A new touch: does it start where the disc rests, while the disc is drawn somewhere else?
        if (action == MotionEvent.ACTION_DOWN) {
            restingTouch = false
            if (discMoved && onRestingDisc(event.x, event.y)) {
                rings.getHitRect(movedDisc)
                if (!movedDisc.contains(event.x.toInt(), event.y.toInt())) {
                    restingTouch = true
                }
            }
        }
        if (!restingTouch) {
            return super.dispatchTouchEvent(event)
        }
        // The touch that started where the disc rests: lifted there, it is a tap on the disc.
        if (action == MotionEvent.ACTION_UP) {
            restingTouch = false
            if (onRestingDisc(event.x, event.y)) {
                mic.performClick()
            }
        }
        if (action == MotionEvent.ACTION_CANCEL) {
            restingTouch = false
        }
        return true
    }

    // True when the point ([x], [y], the dock's pixels) is on the disc's rings where they rest (without their move).
    private fun onRestingDisc(x: Float, y: Float): Boolean {
        return x >= rings.left && x < rings.right && y >= rings.top && y < rings.bottom
    }

    // A tap: it starts listening, or stops the listening a tap started. A dimmed disc takes no tap.
    private fun clicked() {
        if (!mic.isEnabled) {
            return
        }
        if (started) {
            started = false
            tell(onRelease)
            tellGallito(false)
        } else {
            // Gallito comes once the phone really listens (show with hearing), not at the tap.
            started = true
            tell(onHold)
        }
    }

    // Calls [listener], when there is one.
    private fun tell(listener: (() -> Unit)?) {
        if (listener != null) {
            listener()
        }
    }
}

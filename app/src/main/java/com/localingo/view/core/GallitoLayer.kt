package com.localingo.view.core

// GallitoLayer.kt
//
// What this file does: it is the layer over every screen where Gallito lives on the living stage and where he guides
// the learner to an element. On the stage it draws his one Gallito (StageGallito: on the shown screen's perch, in its
// mood, with his idles, strolls, dozing and hops between screens, and the idle moves of GallitoMove), except while a
// guide is out. For a guide, Gallito leaves his place to guide the learner to an
// element. It takes no touch, so every tap reaches the app under it, and a screen reader never sees it. It plans his
// place (GuidePlanner), plays the guide (GuideMotion) and draws him in two depth groups: his parts behind the element
// are clipped out of its outline, his reaching wing is drawn over it. When the page scrolls he follows the element;
// when his place covers text or the element leaves the screen, he is placed anew or hidden until a free place exists.
// With "Remove animations" on he appears still at the place and leaves at once. Nothing moves while the layer is
// hidden.
//
// How it fits: the main window's layout (main_activity.xml) puts the layer, with the id gallito_layer, above the
// screens and the tab bar; ScreenHost calls changeScreen at every change of screen; GallitoHint finds it there and
// calls guide, home and clear; GallitoAnchor reads the scene; the done pages ask for a celebration (celebrateOnStage)
// or a big moment (bigMomentOnStage), and the pages for an expression of his face (expressOnStage). MainActivity gives
// it the keys over the sky, whose touches it never keeps (skyKeys).

import android.animation.TimeAnimator
import android.animation.ValueAnimator
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Camera
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.text.Editable
import android.text.TextWatcher
import android.util.AttributeSet
import android.view.FrameMetrics
import android.view.MotionEvent
import android.view.View
import android.view.Window
import android.view.ViewTreeObserver
import android.view.accessibility.AccessibilityManager
import android.widget.EditText
import android.widget.TextView
import com.localingo.R
import com.localingo.controller.core.BigMoment
import com.localingo.model.app.rig.Affine
import com.localingo.model.app.rig.CUT_BLEND_MS
import com.localingo.model.app.rig.DepthSplit
import com.localingo.model.app.rig.GuideFrame
import com.localingo.model.app.rig.GuideMotion
import com.localingo.model.app.rig.GuidePlan
import com.localingo.model.app.rig.GuidePlanner
import com.localingo.model.app.rig.GuideScene
import com.localingo.model.app.rig.NEAR_WING_REACH
import com.localingo.model.app.rig.Placement
import com.localingo.model.app.rig.Reach
import com.localingo.model.app.rig.RigEvaluator
import com.localingo.model.app.rig.RigOp
import com.localingo.model.app.rig.Spot
import com.localingo.model.app.rig.cutBlendAmount
import com.localingo.model.app.rig.mixPictures
import com.localingo.model.app.rig.movedPicture
import com.localingo.model.app.rig.splitDepth
import com.localingo.view.ui.GallitoExpression
import com.localingo.view.ui.GallitoView
import com.localingo.view.ui.MicDock
import com.localingo.view.ui.RigCanvas
import com.localingo.view.ui.RigDrawable
import com.localingo.view.ui.STAGE_FEET
import com.localingo.view.ui.STAGE_WIDTH
import com.localingo.view.ui.placeOnStage
import com.localingo.view.ui.readScene

// How long a debug build's playful extra waits after its link, in milliseconds (the screen is shown again first).
private const val DEBUG_EXTRA_DELAY_MS: Long = 1_000L

// His middle (the point a flight turns him about) is this many disc diameters above his feet.
private const val MIDDLE_ABOVE_FEET: Float = 0.445f

// A clip counts as cut short when it is left more than this many frames before its end: a clip that ends normally
// joins the next one without a seam (gallito3d/tools/check_seams.py), so only a cut needs a blend. The last frame drawn
// before a normal end is at most a few frames early (a slow phone draws less often).
private const val CUT_END_FRAMES: Double = 4.0

// Within one clip, a frame this far back is a restart, not the next frame.
private const val CUT_BACK_FRAMES: Double = 2.0

// Two drawings this far apart (milliseconds) are not one motion (the layer was hidden, or the guide drew him): no
// blend between them.
private const val CUT_GAP_MS: Long = 100L

// The width of the stage view used to carry a picture from one clip's canvas to another's (any width gives the same).
private const val CARRY_VIEW_WIDTH: Int = 2000

// While he stands calmly in his own clip, a picture that moved less than this (screen pixels) since the last drawing is
// not drawn again: nobody could see the difference (his breathing moves him about a fifth of a pixel a frame), and each
// drawing of the window costs the phone work and heat.
private const val STILL_PIXELS: Double = 0.5

// While he stands calmly, a picture that moved less than CALM_PIXELS (screen pixels: his breathing, not a blink or a
// glance, which move more) is drawn again at most once every CALM_GAP_MS, or CALM_GAP_SLOW_MS on a device whose frames
// take longer than SLOW_FRAME_MS to make (the window's frame metrics say so; the emulator's software graphics take
// about 100 ms a frame): there his constant breathing left no time for the learner's own taps and scrolls.
private const val CALM_PIXELS: Double = 3.0
private const val CALM_GAP_MS: Long = 33L
private const val CALM_GAP_SLOW_MS: Long = 125L
private const val SLOW_FRAME_MS: Long = 33L

// How many of the window's last frames say whether the device is slow (their middle time counts).
private const val FRAMES_MEASURED: Int = 15

// How far the close-up's perspective looks from, in the layer's widths (as the design reference: 720 pixels on its
// 412-pixel phone); Camera measures in inches of 72 pixels.
private const val LEAN_DISTANCE: Float = 1.75f
private const val CAMERA_PIXELS_PER_INCH: Float = 72f

/**
 * The layer of Gallito's guide. "@JvmOverloads" makes the two constructors Android uses (with and without [attrs], the
 * attributes of a layout).
 */
class GallitoLayer @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    // The planner, made the first time it is needed (reading the file and measuring him takes a moment). Null until
    // then.
    private var plannerMade: GuidePlanner? = null

    private val painter: RigCanvas = RigCanvas()
    private val outline: Path = Path()

    // The stage's one Gallito, and the clock of his life: it runs while he is on the stage, the layer is shown and the
    // phone's animations are on.
    private val actor: StageGallito = StageGallito(context, this)
    private val life: TimeAnimator = TimeAnimator()

    // The painter of the feathers that fall from him (drawn after him).
    private val featherPainter: FeatherPainter = FeatherPainter(context)

    // The evaluator of each of his clips (by raw file), made once; the matrix that places a clip.
    private val evaluators: MutableMap<Int, RigEvaluator> = HashMap()
    private val placing: Matrix = Matrix()

    // What drawClip drew last, for a clip cut short (a tap, a hint or a mood stops a perch show halfway): the clip, its
    // frame and length, whether it was flipped, when it was drawn (0: nothing yet) and its shapes (in its canvas pixels).
    private var lastRaw: Int = 0
    private var lastFrame: Double = 0.0
    private var lastFrames: Double = 0.0
    private var lastMirrored: Boolean = false
    private var lastDrawnAt: Long = 0L
    private var lastOps: List<RigOp> = emptyList()

    // Where drawClip drew him last: his feet and his size (layer pixels), for the check of a still picture.
    private var lastFeetX: Float = 0f
    private var lastFeetY: Float = 0f
    private var lastSizePx: Float = 0f
    private var lastRotation: Float = 0f
    private var lastFront: Set<String> = emptySet()
    private var lastHadBehind: Boolean = false

    // When drawClip last really drew him (the still check counts a skipped moment as drawn in lastDrawnAt).
    private var lastPaintedAt: Long = 0L

    // The guide's last drawing: his shapes, where they were placed and when (null before the first).
    private var lastGuideOps: List<RigOp> = emptyList()
    private var lastGuidePlace: Placement? = null
    private var lastGuidePaintedAt: Long = 0L

    // The window's last frame times (nanoseconds, a ring) and whether their middle one says the device is slow; the
    // window we listen to and our listener, while attached.
    private val frameTimes: LongArray = LongArray(FRAMES_MEASURED)
    private var frameTimesCount: Int = 0
    private var frameTimesNext: Int = 0
    private var slowDevice: Boolean = false
    private var metricsWindow: Window? = null
    private val frameMetrics: Window.OnFrameMetricsAvailableListener =
        Window.OnFrameMetricsAvailableListener { _, metrics, _ -> frameMeasured(metrics) }
    private val lastBehindBounds: RectF = RectF()
    private val stillBounds: RectF = RectF()
    private val stillPlacing: Matrix = Matrix()

    // For a jump's cap on a short phone: each clip's ground (his feet's bottom at its first frame, canvas pixels) and
    // the clip's placing.
    private val jumpGrounds: MutableMap<Int, Double> = HashMap()
    private val capPlacing: Matrix = Matrix()

    // The blend from a cut: the picture where the cut came (in the canvas pixels of [blendRaw], flipped as
    // [blendMirrored] says) and when it started; null when no blend runs.
    private var blendFrom: List<RigOp>? = null
    private var blendRaw: Int = 0
    private var blendMirrored: Boolean = false
    private var blendStartedAt: Long = 0L

    // The turn of the clip drawn now (degrees, clockwise) and the point it turns about: his middle on the stage, his
    // face in the close-up.
    private var turn: Float = 0f
    private var turnX: Float = 0f
    private var turnY: Float = 0f

    // The close-up's perspective of the clip drawn now: whether there is one, and its matrix (made with [camera]); the
    // paint of the dim behind him.
    private var leaning: Boolean = false
    private val lean: Matrix = Matrix()
    private val camera: Camera = Camera()
    private val dimPaint: Paint = Paint()
    private val wordsBacking: Paint = Paint(Paint.ANTI_ALIAS_FLAG)

    // The guide that is out: its target, its motion, the scene last read, the frame drawn now, and the functions to
    // call when he is home and when the learner taps the target. All null while he is not out.
    private var target: View? = null
    private var motion: GuideMotion? = null
    private var scene: GuideScene? = null
    private var frame: GuideFrame? = null
    private var onHome: (() -> Unit)? = null
    private var onTapped: (() -> Unit)? = null

    // The time on the guide's clock, in milliseconds.
    private var now: Double = 0.0

    /** When the learner last touched the window (uptime milliseconds, as a touch event says). */
    var lastTouch: Long = 0L
        private set

    /** The touches sorted for the hints: progress, and taps on something that does nothing (HintTouches.kt). */
    val hintTouches: HintTouches = HintTouches(this)

    // True while a reading of the scene is asked for and not done yet.
    private var dirty: Boolean = false

    // The window's tree observer the listeners were added to (a detached view would give another one).
    private var observer: ViewTreeObserver? = null

    // The guide's clock: at every frame of the screen it gives the total time since it started.
    private val clock: TimeAnimator = TimeAnimator()

    // A scroll or a layout anywhere in the window: the scene is read again once, on the next frame.
    private val changed: ViewTreeObserver.OnScrollChangedListener =
        ViewTreeObserver.OnScrollChangedListener { changedSoon() }
    private val laidOut: ViewTreeObserver.OnGlobalLayoutListener =
        ViewTreeObserver.OnGlobalLayoutListener { changedSoon() }
    private val follow: Runnable = Runnable {
        dirty = false
        followTarget()
    }

    init {
        // The idle moves of other kinds, one line each.
        actor.moves.add(PlayMove(context, this))
        // The three numbers the clock gives are the animator, the total time and the time since the last frame.
        clock.setTimeListener({ _, total, _ -> tick(total.toDouble()) })
        life.setTimeListener({ _, _, _ -> liveOn() })
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        // The idle moves of other kinds (GallitoMove): the worm snack (gallito-bug).
        actor.moves.add(BugMove(context))
        // The five distractions (gallito-critters): a butterfly, a falling leaf, a ladybug, a soap bubble, his tail.
        for (distraction in Distraction.values()) {
            actor.moves.add(CritterMove(context, distraction))
        }
        // The playful extras: peck the glass and tug a card.
        actor.moves.add(KnockMove(context))
        actor.moves.add(TugMove(context))
    }

    // The planner: the guide's rig (the designers' full-body file, whose named bones the guide's poses move; the moods'
    // files are rebuilt from the 3D model and have no such bones) at its first frame, the rest pose, reaching with the
    // near wing, which alone is drawn in front of the element.
    private fun planner(): GuidePlanner {
        val made = plannerMade
        if (made != null) {
            return made
        }
        val rig = RigEvaluator(RigDrawable.file(context, R.raw.gallito_guide_rig))
        val planner = GuidePlanner(rig, Reach(rig, NEAR_WING_REACH, "wing_L_front"), setOf("wing_L_front"))
        plannerMade = planner
        return planner
    }

    // Every touch goes to the app under the layer: the layer never takes one (it gives back false). On the way it notes
    // when the learner touched the window, and a touch on the element he guides to tells the hint (it sends him home).
    // The stage's Gallito hears of every touch too (it wakes him, or sends an idle move home); an idle move may keep a
    // touch of its own (the worm while he stalks it), then the layer takes it.
    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        // A touch on a key of the sky is always the key's, even when he passes over it.
        if (onSkyKey(event.x, event.y)) {
            hintTouches.see(event, false)
            return false
        }
        // The hints see every touch first (it keeps none).
        hintTouches.see(event, actor.takesTouch(event.x, event.y))
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            lastTouch = event.eventTime
            if (onTarget(event.x, event.y)) {
                val tapped = onTapped
                if (tapped != null) {
                    tapped()
                }
            }
            // With a screen reader's touch exploration the layer keeps no touch: every one reaches the app.
            if (!touchExploring() && actor.takesTouch(event.x, event.y)) {
                return true
            }
            actor.touched(event.x, event.y, event.eventTime)
        }
        return false
    }

    /**
     * The window's keys over the sky (the settings key, the terminate key; MainActivity gives them), whose touches the
     * layer never keeps.
     */
    var skyKeys: List<View> = emptyList()

    // True when the point ([x], [y], in this layer's pixels) is on a key of the sky that is shown.
    private fun onSkyKey(x: Float, y: Float): Boolean {
        val layerAt = IntArray(2)
        getLocationInWindow(layerAt)
        for (key in skyKeys) {
            if (key.visibility != View.VISIBLE) {
                continue
            }
            val keyAt = IntArray(2)
            key.getLocationInWindow(keyAt)
            val left = (keyAt[0] - layerAt[0]).toFloat()
            val top = (keyAt[1] - layerAt[1]).toFloat()
            if (x >= left && x < left + key.width && y >= top && y < top + key.height) {
                return true
            }
        }
        return false
    }

    // True when a screen reader explores the screen by touch (TalkBack): then Gallito never keeps a touch.
    private fun touchExploring(): Boolean {
        val manager = context.getSystemService(AccessibilityManager::class.java)
        return manager != null && manager.isTouchExplorationEnabled
    }

    // The occasion of the last confetti (confetti), so a screen drawn again throws nothing new.
    private var confettiFor: Any? = null

    /**
     * The week's real-use goal was reached ([occasion]: the presenter's count, so asking again for the same one throws
     * nothing): the stage's Gallito throws a handful of confetti. Not while a guide is out.
     */
    fun confetti(occasion: Any) {
        if (occasion == confettiFor) {
            return
        }
        confettiFor = occasion
        if (motion != null) {
            return
        }
        val length = actor.confetti(SystemClock.uptimeMillis(), animated())
        redrawAfterStillFace(length)
        startLife()
        invalidate()
    }

    /** The app came back after a while (MainActivity, core welcomeBackNow): Gallito peeks over his card and waves. */
    fun welcomeBack() {
        val length = actor.welcome(SystemClock.uptimeMillis(), animated())
        redrawAfterStillFace(length)
        startLife()
        invalidate()
    }

    /**
     * The learner types in a box ([active] true: a key came in now) or stopped typing ([active] false: the box lost
     * its focus, or the answer was sent): Gallito takes notes on a tiny pad meanwhile. Not while a guide is out.
     */
    fun learnerTyping(active: Boolean) {
        if (active && motion != null) {
            return
        }
        actor.typing(active, SystemClock.uptimeMillis(), animated())
        startLife()
        invalidate()
    }

    /**
     * Settings' Look page was shown ([open] true) or left ([open] false): Gallito carries two parts of the app on his
     * wings there, at once when [atOnce] (the window was made again on the page). Not while a guide is out.
     */
    fun lookPage(open: Boolean, atOnce: Boolean) {
        if (open && motion != null) {
            return
        }
        actor.lookPage(open, atOnce, SystemClock.uptimeMillis(), animated())
        startLife()
        invalidate()
    }

    /**
     * A hint brings the learner the button [target]: Gallito flies to it, lifts it a little toward the learner twice
     * and flies home (OfferMove); [tapped] runs when the learner touches it meanwhile (the touch reaches the app). The
     * hint's logic decides when and which button. Gives back false, and shows nothing, when he cannot now (Remove
     * animations, no perch, a guide or another move out, the button not wholly shown, or no room clear of text and
     * icons for him holding it up): the hint shows its own way then.
     */
    fun offerButton(target: View, tapped: () -> Unit): Boolean {
        if (motion != null || actor.closeUpActive) {
            return false
        }
        val started = actor.offer(target, tapped, SystemClock.uptimeMillis(), animated())
        if (started) {
            startLife()
            invalidate()
        }
        return started
    }

    /**
     * A hint's first part: Gallito flies off and peeks out from behind the key
     * [target], then waits calmly (PeekMove); [tapped] runs when the learner touches it meanwhile (the touch reaches the
     * app, and he goes home). The hint's logic decides when and which key. Gives back false, and shows nothing, when he
     * cannot now (Remove animations, no perch, a guide, a close-up or a reaction out, no room free of text above the
     * key): the hint shows its own way then.
     */
    fun peekBehind(target: View, tapped: () -> Unit): Boolean {
        if (motion != null || actor.closeUpActive) {
            return false
        }
        val started = actor.peek(target, tapped, SystemClock.uptimeMillis(), animated())
        if (started) {
            startLife()
            // With "Remove animations" no clock draws him: a scroll or a new layout draws the still peek again.
            if (!animated()) {
                watchStillPeek(true)
            }
            invalidate()
        }
        return started
    }

    // The window's tree observer the still peek's listeners were added to, or null while none are.
    private var stillObserver: ViewTreeObserver? = null

    // A scroll or a layout anywhere in the window while a still peek is shown: he is drawn again where the key is now.
    private val stillChanged: ViewTreeObserver.OnScrollChangedListener =
        ViewTreeObserver.OnScrollChangedListener { postInvalidateOnAnimation() }
    private val stillLaidOut: ViewTreeObserver.OnGlobalLayoutListener =
        ViewTreeObserver.OnGlobalLayoutListener { postInvalidateOnAnimation() }

    // Starts ([on] true) or stops listening for scrolls and layouts for a still peek.
    private fun watchStillPeek(on: Boolean) {
        val old = stillObserver
        if (old != null && old.isAlive) {
            old.removeOnScrollChangedListener(stillChanged)
            old.removeOnGlobalLayoutListener(stillLaidOut)
        }
        stillObserver = null
        if (on) {
            val windowObserver = viewTreeObserver
            windowObserver.addOnScrollChangedListener(stillChanged)
            windowObserver.addOnGlobalLayoutListener(stillLaidOut)
            stillObserver = windowObserver
        }
    }

    /**
     * The hint's peek ends (its need cleared, or the lift comes next): he ducks behind the key, rises behind his card
     * and hops onto his perch; [then] runs once he is home (soon after, when he was not peeking).
     */
    fun endPeek(then: () -> Unit) {
        actor.endPeek(then, SystemClock.uptimeMillis())
        invalidate()
    }

    /**
     * The hint's need cleared with no touch (the screen moved on): a button Gallito brings goes back at once and he
     * flies home. Nothing when he brings none (with "Remove animations" he never does).
     */
    fun endOffer() {
        actor.endOffer(SystemClock.uptimeMillis())
        invalidate()
    }

    /**
     * The learner started ([speaking] true) or stopped speaking into the record button [dock] (MicDock tells it): the
     * stage's Gallito comes close to listen and the dock's buttons glide aside, or he goes back to his perch.
     */
    fun learnerSpeaking(dock: MicDock, speaking: Boolean) {
        // A guide out (a hint) goes home at once: the learner acts, and he must come from his perch to listen, or go back
        // to it. Before, the layer did nothing while a guide was out, so a listening that ended left the record button
        // aside and him away (the final walk).
        if (motion != null) {
            endGuideNow()
        }
        actor.speaking(dock, speaking, SystemClock.uptimeMillis(), animated())
        startLife()
        invalidate()
    }

    // Ends the guide at once, with no flight (the learner speaks, or no place is free for it any more), and puts him
    // back on his perch in the screen's mood. The hint that started it finds him home when it ends.
    private fun endGuideNow() {
        clear()
        actor.backFromGuide(SystemClock.uptimeMillis())
        startLife()
    }

    // The occasion of the last expression (express), so a screen drawn again plays nothing new.
    private var expressedFor: Any? = null

    /**
     * The stage's Gallito plays the [expression] once over whatever he plays, for the [occasion] (a question's words, a
     * card's place, a tip's line): asking again for the same occasion plays nothing. Not while a guide is out.
     */
    fun express(expression: GallitoExpression, occasion: Any) {
        if (occasion == expressedFor) {
            return
        }
        expressedFor = occasion
        if (motion != null) {
            return
        }
        val length = actor.express(expression, SystemClock.uptimeMillis())
        redrawAfterStillFace(length)
        invalidate()
    }

    // A big moment asked for while he could not start it (a guide out, a close-up still on its way home), and whether
    // he is startled first: it starts as soon as he can, unless the screen changes first.
    private var waitingMoment: BigMoment? = null
    private var waitingSurprised: Boolean = false

    /**
     * The big [moment]: the stage's Gallito comes face to face, beams (startled first when [surprised]) and backs away.
     * A presenter decides when; a big moment comes once while the app runs, however often its done page is drawn
     * (bigMomentsShown). While a guide is out or he is close up already, it waits.
     */
    fun bigMoment(moment: BigMoment, surprised: Boolean) {
        if (bigMomentsShown.contains(moment)) {
            return
        }
        if (motion != null || !actor.mayStartBigMoment) {
            waitingMoment = moment
            waitingSurprised = surprised
            startLife()
            return
        }
        waitingMoment = null
        bigMomentsShown.add(moment)
        val length = actor.bigMoment(SystemClock.uptimeMillis(), animated(), surprised)
        redrawAfterStillFace(length)
        invalidate()
    }

    // With "Remove animations" his life clock does not run, so the layer is drawn again when the still expression he
    // shows has had its time ([length] milliseconds): then his face is at rest again.
    private fun redrawAfterStillFace(length: Long) {
        if (!animated() && length > 0L) {
            postInvalidateDelayed(length)
        }
    }

    /**
     * The screen changed: the stage's Gallito goes to the perch of [to] (the new screen's frame), hopping there when
     * [animate] and the phone's animations are on, else at once.
     */
    fun changeScreen(to: StageFrame, animate: Boolean) {
        // A big moment that waited belongs to the screen that is left.
        waitingMoment = null
        actor.changeScreen(to, animate && animated(), SystemClock.uptimeMillis())
        startLife()
        invalidate()
    }

    /** The shown screen's work is done: the stage's Gallito celebrates with a flight, unless a guide is out. */
    fun celebrate() {
        if (motion != null) {
            return
        }
        actor.celebrate(animated())
        startLife()
        invalidate()
    }

    // Starts the clock of his life when it may run (he is on the stage, the layer is shown, animations are on).
    private fun startLife() {
        if (actor.present && animated() && isShown && !life.isStarted) {
            life.start()
        }
    }

    // One frame of his life: he moves on (not while a guide is out: the guide draws him then), and is drawn again.
    private fun liveOn() {
        if (motion != null) {
            return
        }
        actor.tick(SystemClock.uptimeMillis(), animated())
        // A big moment that waited starts once he can.
        val waiting = waitingMoment
        if (waiting != null && actor.mayStartBigMoment) {
            bigMoment(waiting, waitingSurprised)
        }
        if (!actor.present) {
            life.end()
        }
        if (needsDrawing(SystemClock.uptimeMillis())) {
            invalidate()
        }
    }

    // True when the stage must be drawn again at [now]. Always, except when only his clip is drawn (he stands calmly
    // in his own clip on his perch, or a move that draws nothing of its own runs, like a hint's calm wait) at the place,
    // size and cut of the last drawing. Then his picture there (his face's blinks included) is drawn again when it moved
    // at least CALM_PIXELS since the last drawing (a blink, a glance: at full rate), or at least STILL_PIXELS once a
    // calm gap has passed (his breathing: at most 30 drawings a second, about 8 on a slow device); a smaller move is
    // not drawn at all. A moment not drawn is counted as drawn, so a cut right after still blends from it.
    private fun needsDrawing(now: Long): Boolean {
        if (motion != null || !animated() || blendFrom != null || lastDrawnAt == 0L) {
            return true
        }
        // What would be drawn: the clip, its frame, and where and how it is placed.
        val raw: Int
        val at: Double
        val feetX: Float
        val feetY: Float
        val size: Float
        var mirrored = false
        var rotation = 0f
        var behind: Path? = null
        var front: Set<String> = emptySet()
        val running = actor.runningMove
        if (running != null) {
            if (!actor.drawsOnlyTheMove() || !running.drawsOnlyHim(now)) {
                return true
            }
            val moveFrame = running.frame(now)
            if (moveFrame == null) {
                return true
            }
            raw = moveFrame.raw
            at = moveFrame.frame
            feetX = moveFrame.feetX
            feetY = moveFrame.feetY
            size = moveFrame.sizePx
            mirrored = moveFrame.mirrored
            rotation = moveFrame.rotation
            behind = moveFrame.behind
            front = moveFrame.front
        } else {
            if (!actor.drawsOnlyHisClip()) {
                return true
            }
            val own = actor.frame(now, true)
            if (own == null || own.dim > 0f || own.tilt != 0f || own.turnY != 0f || own.turnX != 0f) {
                return true
            }
            // Seated on a small perch, as drawStage draws him.
            val seat = actor.seat(own.raw, now, true)
            raw = own.raw
            at = own.frame
            feetX = own.feetX
            size = own.sizePx * (1f + seat * StageGeometry.SEAT_GROWTH)
            feetY = own.feetY + seat * StageGeometry.SEAT_DROP * size
        }
        if (raw != lastRaw || mirrored != lastMirrored || feetX != lastFeetX || feetY != lastFeetY ||
            size != lastSizePx || rotation != lastRotation || front != lastFront) {
            return true
        }
        // The outline he is cut out of (a hint's key): the same as at the last drawing, or none both times.
        val hasBehind = behind != null
        if (hasBehind != lastHadBehind) {
            return true
        }
        if (behind != null) {
            behind.computeBounds(stillBounds, true)
            if (stillBounds != lastBehindBounds) {
                return true
            }
        }
        // His picture now, as drawClip would make it.
        val file = RigDrawable.fileOnStage(context, raw)
        var evaluator = evaluators[raw]
        if (evaluator == null) {
            evaluator = RigEvaluator(file)
            evaluators[raw] = evaluator
        }
        var shownAt = at
        if (shownAt > file.frames - 0.001) {
            shownAt = file.frames - 0.001
        }
        if (shownAt < 0.0) {
            shownAt = 0.0
        }
        val ops = evaluator.frame(shownAt, actor.facePose(file, shownAt, now, true))
        // How far it moved since the last drawing, in screen pixels (the clip's canvas pixels times its placing scale).
        placeOnStage(stillPlacing, (STAGE_WIDTH * size).toInt(), file.width.toInt(), file.width > file.height)
        val values = FloatArray(9)
        stillPlacing.getValues(values)
        val scale = values[Matrix.MSCALE_X].toDouble()
        val moved = movedMost(lastOps, ops) * scale
        if (moved >= CALM_PIXELS) {
            return true
        }
        // A small move (his breathing) is drawn at most once a calm gap.
        var gap = CALM_GAP_MS
        if (slowDevice) {
            gap = CALM_GAP_SLOW_MS
        }
        if (moved >= STILL_PIXELS && now - lastPaintedAt >= gap) {
            return true
        }
        lastDrawnAt = now
        lastFrame = shownAt
        return false
    }

    // True when the guide's frame [next] must be drawn: at another place or size than the last drawing, or his picture
    // there moved at least CALM_PIXELS, or at least STILL_PIXELS once a calm gap has passed (as needsDrawing).
    private fun guideMoved(next: GuideFrame): Boolean {
        val place = lastGuidePlace
        if (place == null || !animated() || place.left != next.place.left || place.top != next.place.top ||
            place.scale != next.place.scale || place.mirror != next.place.mirror) {
            return true
        }
        val moved = movedMost(lastGuideOps, planner().rig.frame(0.0, next.pose)) * next.place.scale
        if (moved >= CALM_PIXELS) {
            return true
        }
        var gap = CALM_GAP_MS
        if (slowDevice) {
            gap = CALM_GAP_SLOW_MS
        }
        return moved >= STILL_PIXELS && SystemClock.uptimeMillis() - lastGuidePaintedAt >= gap
    }

    // One frame of the window was made ([metrics]): its total time joins the last FRAMES_MEASURED, whose middle one says
    // whether the device is slow.
    private fun frameMeasured(metrics: FrameMetrics) {
        frameTimes[frameTimesNext] = metrics.getMetric(FrameMetrics.TOTAL_DURATION)
        frameTimesNext = (frameTimesNext + 1) % FRAMES_MEASURED
        if (frameTimesCount < FRAMES_MEASURED) {
            frameTimesCount = frameTimesCount + 1
        }
        val sorted = LongArray(frameTimesCount)
        for (index in 0 until frameTimesCount) {
            sorted[index] = frameTimes[index]
        }
        sorted.sort()
        slowDevice = sorted[frameTimesCount / 2] > SLOW_FRAME_MS * 1_000_000L
    }

    // The window of the activity this layer is in, or null (a preview with no activity).
    private fun activityWindow(): Window? {
        var current: Context? = context
        while (current is ContextWrapper) {
            if (current is Activity) {
                return current.window
            }
            current = current.baseContext
        }
        return null
    }

    // The most any point of [after] moved from the same point of [before] (canvas pixels, along x or y); a large number
    // when the two pictures are not made of the same shapes.
    private fun movedMost(before: List<RigOp>, after: List<RigOp>): Double {
        if (before.size != after.size) {
            return Double.MAX_VALUE
        }
        var most = 0.0
        for (index in before.indices) {
            val first = before[index]
            val second = after[index]
            if (first.layer != second.layer || first.paths.size != second.paths.size ||
                Math.abs(first.alpha - second.alpha) > 0.02) {
                return Double.MAX_VALUE
            }
            for (path in first.paths.indices) {
                val start = first.paths[path].coords
                val end = second.paths[path].coords
                if (start.size != end.size) {
                    return Double.MAX_VALUE
                }
                for (number in start.indices) {
                    val moved = Math.abs(end[number] - start[number])
                    if (moved > most) {
                        most = moved
                    }
                }
            }
        }
        return most
    }

    // True when the point ([x], [y], in this layer's pixels) is on the target's view: all of it counts, the halo of a
    // round button too, since the app takes a tap there as a tap on the button.
    private fun onTarget(x: Float, y: Float): Boolean {
        val shown = target
        if (shown == null) {
            return false
        }
        val at = IntArray(2)
        shown.getLocationInWindow(at)
        val me = IntArray(2)
        getLocationInWindow(me)
        val left = at[0] - me[0]
        val top = at[1] - me[1]
        return x >= left && x <= left + shown.width && y >= top && y <= top + shown.height
    }

    /**
     * Sends Gallito from [home] (his disc: its centre and his scale, in this layer's pixels, see homeOf) to guide to
     * [target]; [tapped] runs when the learner touches the target. Gives back false, and shows nothing, when the target
     * is not wholly on the screen or no place is free.
     */
    fun guide(target: View, home: Spot, tapped: () -> Unit = {}): Boolean {
        // Not while he listens close by (the learner speaks) or comes face to face: the hint waits and tries again.
        if (actor.closeUpActive) {
            return false
        }
        clear()
        val scene = readScene(this, target)
        if (scene == null) {
            return false
        }
        val plan = planner().plan(scene, scale(), tapDepth())
        if (plan == null) {
            return false
        }
        this.target = target
        this.scene = scene
        onTapped = tapped
        val guideMotion = GuideMotion(planner(), plan, home)
        if (!animated()) {
            frame = guideMotion.still
        }
        motion = guideMotion
        actor.guideLeft()
        val windowObserver = viewTreeObserver
        windowObserver.addOnScrollChangedListener(changed)
        windowObserver.addOnGlobalLayoutListener(laidOut)
        observer = windowObserver
        if (animated()) {
            clock.start()
        } else {
            invalidate()
        }
        return true
    }

    /** Sends him home; [then] runs when he is back in his disc (at once with "Remove animations"). */
    fun home(then: () -> Unit) {
        val guideMotion = motion
        // Not out, or out with no clock ("Remove animations"): he is home at once.
        if (guideMotion == null || !clock.isStarted) {
            clear()
            then()
            return
        }
        onHome = then
        guideMotion.leave(now)
    }

    /** Takes him away at once, with no flight (his element left the window). */
    fun clear() {
        clock.end()
        val windowObserver = observer
        if (windowObserver != null && windowObserver.isAlive) {
            windowObserver.removeOnScrollChangedListener(changed)
            windowObserver.removeOnGlobalLayoutListener(laidOut)
        }
        observer = null
        removeCallbacks(follow)
        dirty = false
        target = null
        motion = null
        scene = null
        frame = null
        onHome = null
        onTapped = null
        invalidate()
    }

    /**
     * Where he starts from and returns to: the centre of the disc of [disc], at the size he has in it. On the living
     * stage the view has no disc and is wider than one; its disc measures say where his disc would be.
     */
    fun homeOf(disc: GallitoView): Spot {
        val at = IntArray(2)
        disc.getLocationInWindow(at)
        val me = IntArray(2)
        getLocationInWindow(me)
        // In his disc his height is about 0.6 of the disc's (DiscCrop.kt shows the avatar canvas that way).
        val scale = 0.6 * disc.discDiameter / planner().height
        return Spot(at[0] - me[0] + disc.width / 2.0, at[1] - me[1] + disc.discMiddle.toDouble(), scale)
    }

    /** Where he comes from with no disc of his on the screen: beyond the right edge, a third of the way down. */
    fun edgeSpot(): Spot {
        val beyond = width + resources.getDimension(R.dimen.gallito_guide_height).toDouble()
        return Spot(beyond, height / 3.0, scale())
    }

    // True when the phone's animations are on.
    private fun animated(): Boolean {
        return ValueAnimator.areAnimatorsEnabled()
    }

    // His scale on the screen: the guide's height (a dimension) over his height at rest in the file's pixels.
    private fun scale(): Double {
        return resources.getDimension(R.dimen.gallito_guide_height) / planner().height
    }

    // How deep his wing taps into the element, in screen pixels (a dimension).
    private fun tapDepth(): Double {
        return resources.getDimension(R.dimen.gallito_guide_tap).toDouble()
    }

    // One tick of the clock at [ms] milliseconds: the frame of that moment is drawn, or, when he is back home, the
    // guide ends and then the screen is told (it shows him in his disc again).
    private fun tick(ms: Double) {
        now = ms
        val guideMotion = motion
        if (guideMotion == null) {
            return
        }
        val next = guideMotion.at(ms)
        frame = next
        if (next != null) {
            // Drawn again only when he moved enough to be seen (his calm wait by the element hardly moves him).
            if (guideMoved(next)) {
                invalidate()
            }
            return
        }
        val then = onHome
        clear()
        if (then != null) {
            then()
        }
        actor.backFromGuide(SystemClock.uptimeMillis())
    }

    // Asks for one reading of the scene on the next frame (a second ask before it is done changes nothing).
    private fun changedSoon() {
        if (!dirty) {
            postOnAnimation(follow)
        }
        dirty = true
    }

    // Reads the scene again. A target that left the window ends the guide; one that moved takes him along when his
    // place is still free, else he is placed anew; with no free place he goes back to his perch at once (endGuideNow;
    // hidden, he left the sky empty). While the target is not wholly in view he is hidden (scene null). A
    // target seen whole again after a moment out of view (a card that grows: the practice's speech pack card) has him
    // placed anew too, since it may have moved meanwhile (the final walk: he stayed at his old place,
    // standing on the new card's words, while the Send key moved up).
    private fun followTarget() {
        val shown = target
        val guideMotion = motion
        if (shown == null || guideMotion == null) {
            return
        }
        if (!shown.isAttachedToWindow) {
            clear()
            return
        }
        val old = scene
        val next = readScene(this, shown)
        scene = next
        if (next != null) {
            // The same place, moved as far as the element moved, when it is still free; else a new place.
            var plan: GuidePlan? = null
            if (old != null) {
                val moved = guideMotion.plan.moved(next.element.left - old.element.left,
                    next.element.top - old.element.top)
                if (planner().free(moved, next)) {
                    plan = moved
                }
            }
            if (plan == null) {
                plan = planner().plan(next, scale(), tapDepth())
            }
            if (plan != null) {
                guideMotion.move(plan)
            } else {
                // No free place any more: he goes back to his perch at once (hidden, the sky stayed empty).
                endGuideNow()
                return
            }
        }
        if (!animated()) {
            frame = guideMotion.still
        }
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val shownFrame = frame
        val shownScene = scene
        if (motion == null) {
            drawStage(canvas)
            return
        }
        if (shownFrame == null || shownScene == null) {
            return
        }
        val planner = planner()
        val guideOps = planner.rig.frame(0.0, shownFrame.pose)
        lastGuideOps = guideOps
        lastGuidePlace = shownFrame.place
        lastGuidePaintedAt = SystemClock.uptimeMillis()
        val parts: DepthSplit = splitDepth(guideOps, planner.front)
        // The parts behind the element are drawn everywhere but inside its rounded outline.
        val element = shownScene.element
        val radius = shownScene.radius.toFloat()
        outline.reset()
        outline.addRoundRect(
            element.left.toFloat(), element.top.toFloat(), element.right.toFloat(), element.bottom.toFloat(),
            radius, radius, Path.Direction.CW,
        )
        canvas.save()
        canvas.clipOutPath(outline)
        drawPlaced(canvas, shownFrame.place, parts.behind)
        canvas.restore()
        drawPlaced(canvas, shownFrame.place, parts.front)
    }

    // Draws the stage's Gallito: an idle move's frame and its own things while one runs, else his own frame (with
    // "Remove animations", his still pose on the perch, read anew at each drawing).
    private fun drawStage(canvas: Canvas) {
        val now = SystemClock.uptimeMillis()
        if (!animated()) {
            // "Remove animations": no idle move goes on, he stands still on his perch (or still over a key in a hint).
            actor.cancelMove()
            actor.tick(now, false)
        }
        // A still peek that has ended needs no more listening.
        if (stillObserver != null && !actor.holdsStillPeek) {
            watchStillPeek(false)
        }
        // On Settings' Look page his showcase starts before his first drawing (the window is laid out by now).
        actor.showcaseBeforeDrawing(now, animated())
        val running = actor.runningMove
        if (running != null) {
            val moveFrame = running.frame(now)
            // The move's own things under him are cut off at his card's top edge (the worm rises from behind it).
            val spots = actor.stageSpots()
            canvas.save()
            if (spots != null) {
                canvas.clipRect(0f, 0f, width.toFloat(), spots.cardTop.top)
            }
            running.drawExtras(canvas, now, true)
            canvas.restore()
            if (moveFrame != null) {
                // On a small perch a move is played seated too when its clip stays on the ground (StageGallito.seat):
                // drawn bigger and lower and cut at the edge where his feet stand; he springs up for a clip that needs
                // his feet.
                val seat = actor.seat(moveFrame.raw, now, animated())
                val size = moveFrame.sizePx * (1f + seat * StageGeometry.SEAT_GROWTH)
                val drop = seat * StageGeometry.SEAT_DROP * size
                canvas.save()
                if (drop > 0f) {
                    canvas.clipRect(0f, 0f, width.toFloat(), moveFrame.feetY)
                }
                drawClip(canvas, moveFrame.raw, moveFrame.frame, moveFrame.feetX, moveFrame.feetY + drop, size,
                    moveFrame.mirrored, moveFrame.rotation, moveFrame.behind, moveFrame.front)
                canvas.restore()
            }
            running.drawExtras(canvas, now, false)
            drawLingering(canvas, now)
            featherPainter.draw(canvas, actor.feathers)
            return
        }
        // Where he stands, read again now that the window is laid out (the clock's tick may come before the layout of a
        // new window, which drew him off his perch for one frame).
        if (animated()) {
            actor.placeBeforeDrawing(now)
        }
        val own = actor.frame(now, animated())
        if (own == null) {
            return
        }
        // Close up, the screen dims a little behind him (the theme's scrim; the context gives the theme's value).
        if (own.dim > 0f) {
            dimPaint.color = context.getColor(R.color.scrim)
            dimPaint.alpha = (own.dim * 255f).toInt()
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), dimPaint)
        }
        // On a small perch he sits like a hen on a nest (StageGallito.seat): drawn a little bigger and lower, cut at the
        // card's top edge where his feet stand, so his feet and the bottom of his body are down in the edge.
        val seat = actor.seat(own.raw, now, animated())
        val size = own.sizePx * (1f + seat * StageGeometry.SEAT_GROWTH)
        val drop = seat * StageGeometry.SEAT_DROP * size
        canvas.save()
        if (drop > 0f) {
            canvas.clipRect(0f, 0f, width.toFloat(), own.feetY)
        }
        // On a short phone a jump in his clip (Today's happy cheer) is drawn a little lower at its top, so his comb stays
        // under the sky's top, out of the status bar (as the hop's clamp does).
        var jumpDrop = 0f
        if (own.tilt == 0f && own.turnY == 0f && own.turnX == 0f && own.dim == 0f) {
            jumpDrop = jumpCap(own.raw, own.frame, own.feetY + drop, size, now)
        }
        drawClip(canvas, own.raw, own.frame, own.feetX, own.feetY + drop + jumpDrop, size, false, own.tilt, null,
            emptySet(), own.turnY, own.turnX, own.faceX, own.faceY)
        canvas.restore()
        // With "Remove animations" on the Look page he carries the first pair, still.
        if (actor.showcaseStill) {
            actor.drawShowcaseStill(canvas)
        }
        drawLingering(canvas, now)
        // The humming's music notes (a perch show), over him.
        actor.drawNotes(canvas, now, animated())
        featherPainter.draw(canvas, actor.feathers)
        // Close up while the learner speaks, the words heard so far are drawn again over him.
        val words = actor.heardWordsOver
        if (words != null) {
            drawWordsOver(canvas, words)
        }
    }

    // How far lower (layer pixels) frame [at] of his own clip [raw] is drawn with his feet at [feetY] and his size
    // [sizePx], at [now]: on a short phone only (StageGeometry.isShortPhone), while his feet are off the ground in the
    // clip (a jump), by as much as his body (comb or nightcap; not the sparkles, the dust or the shadow) would rise over
    // the top of the sky, and never more than the jump, so he never sinks under his perch. 0 otherwise. Same clip and
    // timing: only the top of a jump is lower.
    private fun jumpCap(raw: Int, at: Double, feetY: Float, sizePx: Float, now: Long): Float {
        if (!StageGeometry.isShortPhone(resources)) {
            return 0f
        }
        val skyTop = actor.skyTopInLayer()
        if (skyTop < 0f) {
            return 0f
        }
        val file = RigDrawable.fileOnStage(context, raw)
        var evaluator = evaluators[raw]
        if (evaluator == null) {
            evaluator = RigEvaluator(file)
            evaluators[raw] = evaluator
        }
        var shownAt = at
        if (shownAt > file.frames - 0.001) {
            shownAt = file.frames - 0.001
        }
        if (shownAt < 0.0) {
            shownAt = 0.0
        }
        // His body's top and his feet's bottom now, in the clip's canvas pixels, and the ground he jumps from: the
        // lowest his feet go in the whole clip (worked out once per clip).
        val measured = bodyTopAndFeet(evaluator.frame(shownAt, actor.facePose(file, shownAt, now, true)))
        var ground = jumpGrounds[raw]
        if (ground == null) {
            var lowest = -1.0
            var frameAt = 0.0
            while (frameAt < file.frames) {
                val feet = bodyTopAndFeet(evaluator.frame(frameAt))[1]
                if (feet > lowest) {
                    lowest = feet
                }
                frameAt = frameAt + 2.0
            }
            ground = lowest
            jumpGrounds[raw] = lowest
        }
        val jump = ground - measured[1]
        if (measured[1] < 0.0 || ground < 0.0 || jump <= 0.0) {
            return 0f
        }
        // Into the layer's pixels, as drawClip places the clip.
        placeOnStage(capPlacing, (STAGE_WIDTH * sizePx).toInt(), file.width.toInt(), file.width > file.height)
        val values = FloatArray(9)
        capPlacing.getValues(values)
        val scale = values[Matrix.MSCALE_Y]
        val bodyTop = feetY - STAGE_FEET * sizePx + values[Matrix.MTRANS_Y] + scale * measured[0].toFloat()
        val over = skyTop - bodyTop
        if (over <= 0f) {
            return 0f
        }
        val most = (jump * scale).toFloat()
        if (over > most) {
            return most
        }
        return over
    }

    // The top of his body and the bottom of his feet in [ops] (canvas pixels), as (top, bottom); -1 for the bottom
    // when no foot is drawn. The sparkles, the dust and the shadow do not count.
    private fun bodyTopAndFeet(ops: List<RigOp>): DoubleArray {
        var top = Double.MAX_VALUE
        var feet = -1.0
        for (op in ops) {
            val name = op.layer
            if (name.startsWith("joy_") || name.startsWith("dust_") || name == "shadow" || op.alpha <= 0.0) {
                continue
            }
            for (path in op.paths) {
                var index = 1
                while (index < path.coords.size) {
                    val y = path.coords[index]
                    if (y < top) {
                        top = y
                    }
                    if (name.startsWith("foot_") && y > feet) {
                        feet = y
                    }
                    index = index + 2
                }
            }
        }
        return doubleArrayOf(top, feet)
    }

    // Draws what a finished move still draws over him at [now] (the confetti falling after the toss), if anything.
    private fun drawLingering(canvas: Canvas, now: Long) {
        val leftover = actor.lingeringMove
        if (leftover != null) {
            leftover.drawExtras(canvas, now, false)
        }
    }

    // Draws frame [at] of the clip [raw] with his feet at ([feetX], [feetY]) and the size [sizePx] (the diameter of the
    // disc he would have), placed as on the stage (DiscCrop.kt), flipped when [mirrored] and turned by [rotation]
    // degrees clockwise about his middle (about his face, [leanAtX] and [leanAtY], in the close-up). With a [behind]
    // outline his parts are cut out of it, except the parts named in [front]. In the close-up [leanY] and [leanX] turn
    // him toward the viewer about his face.
    private fun drawClip(
        canvas: Canvas,
        raw: Int,
        at: Double,
        feetX: Float,
        feetY: Float,
        sizePx: Float,
        mirrored: Boolean,
        rotation: Float,
        behind: Path?,
        front: Set<String>,
        leanY: Float = 0f,
        leanX: Float = 0f,
        leanAtX: Float = 0f,
        leanAtY: Float = 0f,
    ) {
        if (sizePx <= 0f) {
            return
        }
        setLean(leanY, leanX, leanAtX, leanAtY)
        val file = RigDrawable.fileOnStage(context, raw)
        var evaluator = evaluators[raw]
        if (evaluator == null) {
            evaluator = RigEvaluator(file)
            evaluators[raw] = evaluator
        }
        // The frame shown: a clip's very last frame is its out point, where its layers end and nothing is drawn, so the
        // frame just before it is shown (as RigDrawable does in his disc).
        var shownAt = at
        if (shownAt > file.frames - 0.001) {
            shownAt = file.frames - 0.001
        }
        if (shownAt < 0.0) {
            shownAt = 0.0
        }
        // His face layer's blinks and expression, over the clip (StageGallito, core GallitoFace).
        val drawnAt = SystemClock.uptimeMillis()
        lastPaintedAt = drawnAt
        lastFeetX = feetX
        lastFeetY = feetY
        lastSizePx = sizePx
        lastRotation = rotation
        lastFront = front
        lastHadBehind = behind != null
        if (behind != null) {
            behind.computeBounds(lastBehindBounds, true)
        }
        val facePose = actor.facePose(file, shownAt, drawnAt, animated())
        val ops = blendedAfterCut(raw, shownAt, file.frames, mirrored, evaluator.frame(shownAt, facePose), drawnAt)
        // The stage view he would stand in: 2 disc diameters wide, his feet at its middle, STAGE_FEET under its top.
        val viewWidth = STAGE_WIDTH * sizePx
        val left = feetX - viewWidth / 2f
        val top = feetY - STAGE_FEET * sizePx
        placeOnStage(placing, viewWidth.toInt(), file.width.toInt(), file.width > file.height)
        turn = rotation
        turnX = feetX
        turnY = feetY - MIDDLE_ABOVE_FEET * sizePx
        if (leanAtX != 0f || leanAtY != 0f) {
            // Close up: he turns about his face, so his face stays where the framing puts it.
            turnX = leanAtX
            turnY = leanAtY
        }
        if (behind == null) {
            drawPlacedClip(canvas, ops, mirrored, feetX, feetY, left, top)
            return
        }
        // Behind an outline: the parts behind are cut out of it, the front parts are drawn over it.
        val parts: DepthSplit = splitDepth(ops, front)
        canvas.save()
        canvas.clipOutPath(behind)
        drawPlacedClip(canvas, parts.behind, mirrored, feetX, feetY, left, top)
        canvas.restore()
        drawPlacedClip(canvas, parts.front, mirrored, feetX, feetY, left, top)
    }

    // The shapes to draw for frame [at] of the clip [raw] ([frames] long, flipped when [mirrored]), whose own shapes
    // are [ops], at [now]: [ops] themselves, or, just after a clip was cut short, a mix that goes from the picture
    // where the cut came to [ops] in CUT_BLEND_MS (core ClipBlend.kt), so he never jumps from one pose to another.
    // It remembers what it gives back, for the next cut.
    private fun blendedAfterCut(raw: Int, at: Double, frames: Double, mirrored: Boolean, ops: List<RigOp>,
        now: Long): List<RigOp> {
        // With "Remove animations" he is still: no blend, and nothing kept for one.
        if (!animated()) {
            lastDrawnAt = 0L
            blendFrom = null
            return ops
        }
        // A cut: the clip drawn just before was left well before its end, for another clip or an earlier frame.
        if (lastDrawnAt != 0L && now - lastDrawnAt <= CUT_GAP_MS) {
            val endedNormally = lastFrame >= lastFrames - CUT_END_FRAMES
            val jumped = raw != lastRaw || at < lastFrame - CUT_BACK_FRAMES
            if (jumped && !endedNormally) {
                blendFrom = movedPicture(lastOps, carryMatrix(lastRaw, lastMirrored, raw, mirrored))
                blendRaw = raw
                blendMirrored = mirrored
                blendStartedAt = now
            }
        }
        // The blend that runs, carried into this clip's canvas when the clip changed during it.
        var shown = ops
        val from = blendFrom
        if (from != null) {
            var carried = from
            if (blendRaw != raw || blendMirrored != mirrored) {
                carried = movedPicture(from, carryMatrix(blendRaw, blendMirrored, raw, mirrored))
                blendFrom = carried
                blendRaw = raw
                blendMirrored = mirrored
            }
            val elapsed = now - blendStartedAt
            if (elapsed >= CUT_BLEND_MS) {
                blendFrom = null
            } else {
                shown = mixPictures(carried, ops, cutBlendAmount(elapsed))
            }
        }
        lastRaw = raw
        lastFrame = at
        lastFrames = frames
        lastMirrored = mirrored
        lastDrawnAt = now
        lastOps = shown
        return shown
    }

    // The matrix that carries a picture of the clip [fromRaw] (flipped when [fromMirrored]) into the canvas pixels of
    // the clip [toRaw] (flipped when [toMirrored]), so that it lands where the stage would draw it: each clip is placed
    // in the stage view as placeOnStage says (a disc file and a full-body file have other canvases), and a flip turns
    // him about his feet, the middle of the view.
    private fun carryMatrix(fromRaw: Int, fromMirrored: Boolean, toRaw: Int, toMirrored: Boolean): Affine {
        val fromFile = RigDrawable.fileOnStage(context, fromRaw)
        val toFile = RigDrawable.fileOnStage(context, toRaw)
        val carry = Matrix()
        placeOnStage(carry, CARRY_VIEW_WIDTH, fromFile.width.toInt(), fromFile.width > fromFile.height)
        if (fromMirrored != toMirrored) {
            carry.postScale(-1f, 1f, CARRY_VIEW_WIDTH / 2f, 0f)
        }
        val toPlacing = Matrix()
        placeOnStage(toPlacing, CARRY_VIEW_WIDTH, toFile.width.toInt(), toFile.width > toFile.height)
        val back = Matrix()
        toPlacing.invert(back)
        carry.postConcat(back)
        val values = FloatArray(9)
        carry.getValues(values)
        return Affine(
            values[Matrix.MSCALE_X].toDouble(),
            values[Matrix.MSKEW_Y].toDouble(),
            values[Matrix.MSKEW_X].toDouble(),
            values[Matrix.MSCALE_Y].toDouble(),
            values[Matrix.MTRANS_X].toDouble(),
            values[Matrix.MTRANS_Y].toDouble(),
        )
    }

    // Draws [words] (a view of the screen under the layer: the words heard so far) again over him, at its place. Plain
    // text gets a soft backing of the screen's color around its lines, so it reads over his colors.
    private fun drawWordsOver(canvas: Canvas, words: View) {
        canvas.save()
        canvas.concat(matrixToLayer(words))
        if (words.background == null && words is TextView) {
            val lines = words.layout
            if (lines != null && lines.lineCount > 0) {
                var left = lines.getLineLeft(0)
                var right = lines.getLineRight(0)
                for (line in 1 until lines.lineCount) {
                    left = minOf(left, lines.getLineLeft(line))
                    right = maxOf(right, lines.getLineRight(line))
                }
                val pad = resources.getDimension(R.dimen.gap_s)
                val x = words.totalPaddingLeft.toFloat()
                val y = words.totalPaddingTop.toFloat()
                val radius = resources.getDimension(R.dimen.radius_box)
                // The theme's screen color, a little see-through (its alpha is in the color).
                wordsBacking.color = context.getColor(R.color.heard_words_backing)
                canvas.drawRoundRect(x + left - pad, y + lines.getLineTop(0) - pad, x + right + pad,
                    y + lines.getLineBottom(lines.lineCount - 1) + pad, radius, radius, wordsBacking)
            }
        }
        words.draw(canvas)
        canvas.restore()
    }

    // The matrix that takes the pixels of [view] (a view of the screens under the layer) to this layer's pixels, as the
    // window draws it: from the view up to the window, each view's own transform (its scale, turn and shift: a bubble
    // that pops in, a card that rises), its place in its parent and the parent's scroll; then from the window to the
    // layer.
    private fun matrixToLayer(view: View): Matrix {
        val result = Matrix()
        var current: View = view
        while (true) {
            result.postConcat(current.matrix)
            result.postTranslate(current.left.toFloat(), current.top.toFloat())
            val parent = current.parent
            if (parent !is View) {
                break
            }
            result.postTranslate(-parent.scrollX.toFloat(), -parent.scrollY.toFloat())
            current = parent
        }
        val me = IntArray(2)
        getLocationInWindow(me)
        result.postTranslate(-me[0].toFloat(), -me[1].toFloat())
        return result
    }

    // The close-up's perspective: a turn of [leanY] degrees about the vertical axis and [leanX] about the horizontal
    // one, through the point ([x], [y]) of the layer, seen from LEAN_DISTANCE layer widths away. None when both are 0.
    private fun setLean(leanY: Float, leanX: Float, x: Float, y: Float) {
        leaning = leanY != 0f || leanX != 0f
        if (!leaning) {
            return
        }
        camera.save()
        camera.setLocation(0f, 0f, -LEAN_DISTANCE * width / CAMERA_PIXELS_PER_INCH)
        // A positive turn brings the left side of his face nearer (checked on the emulator).
        camera.rotateY(leanY)
        camera.rotateX(leanX)
        camera.getMatrix(lean)
        camera.restore()
        lean.preTranslate(-x, -y)
        lean.postTranslate(x, y)
    }

    // Draws [ops] placed as drawClip places a clip (the matrix in [placing]).
    private fun drawPlacedClip(
        canvas: Canvas,
        ops: List<RigOp>,
        mirrored: Boolean,
        feetX: Float,
        feetY: Float,
        left: Float,
        top: Float,
    ) {
        canvas.save()
        if (leaning) {
            canvas.concat(lean)
        }
        if (turn != 0f) {
            canvas.rotate(turn, turnX, turnY)
        }
        if (mirrored) {
            canvas.scale(-1f, 1f, feetX, feetY)
        }
        canvas.translate(left, top)
        canvas.concat(placing)
        painter.draw(canvas, ops)
        canvas.restore()
    }

    // Draws [ops] with the canvas placed as [place] says: moved, scaled, and flipped when mirrored.
    private fun drawPlaced(canvas: Canvas, place: Placement, ops: List<RigOp>) {
        canvas.save()
        canvas.translate(place.left.toFloat(), place.top.toFloat())
        canvas.scale(place.scale.toFloat(), place.scale.toFloat())
        if (place.mirror) {
            canvas.translate(place.width.toFloat(), 0f)
            canvas.scale(-1f, 1f)
        }
        painter.draw(canvas, ops)
        canvas.restore()
    }

    /**
     * A debug build's way to try the playful extras (MainActivity's "gallito" extra; see StageGallito.debugExtra):
     * "knock", "tug", "crow", "night", "morning" or "clock". It waits a second: the link shows the screen again first,
     * which ends any move and hops him back onto his perch.
     */
    fun debugExtra(name: String) {
        postDelayed({
            actor.debugExtra(name, SystemClock.uptimeMillis())
            startLife()
            invalidate()
        }, DEBUG_EXTRA_DELAY_MS)
    }

    // A hidden layer stops its clock (the battery); it goes on where it was when shown again.
    override fun onVisibilityAggregated(isVisible: Boolean) {
        super.onVisibilityAggregated(isVisible)
        if (!isVisible) {
            clock.pause()
            life.end()
            actor.cancelMove()
        } else {
            if (clock.isPaused) {
                clock.resume()
            }
            // Back to the front: the phone's clock says whether he wears his nightcap or crows (as the scene's tint).
            actor.refreshClock(SystemClock.uptimeMillis())
            startLife()
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        // The window's frame times tell a slow device (on the main thread, where the layer reads them).
        val window = activityWindow()
        if (window != null) {
            window.addOnFrameMetricsAvailableListener(frameMetrics, Handler(Looper.getMainLooper()))
            metricsWindow = window
        }
    }

    override fun onDetachedFromWindow() {
        clear()
        life.end()
        val window = metricsWindow
        if (window != null) {
            window.removeOnFrameMetricsAvailableListener(frameMetrics)
            metricsWindow = null
        }
        super.onDetachedFromWindow()
    }
}

/**
 * Asks the Gallito of [view]'s window to celebrate (a screen's work is done: a check-in, a practice, a review round).
 * A view not yet in a window asks once it is; nothing happens in a window without his layer. He celebrates at most once
 * per showing of a screen.
 */
fun celebrateOnStage(view: View) {
    if (!view.isAttachedToWindow) {
        // A page drawn before it is in the window: a runnable posted to it runs once it is attached.
        view.post({ celebrateOnStage(view) })
        return
    }
    val layer: GallitoLayer? = view.rootView.findViewById(R.id.gallito_layer)
    if (layer != null) {
        layer.celebrate()
    }
}

/**
 * The page's Gallito [view] asks the stage's Gallito for the [expression] once for the [occasion] (a question's
 * words, a card's place, a tip's line): a screen drawn again plays nothing new. A page drawn before it is in the
 * window asks once it is attached.
 */
fun expressOnStage(view: View, expression: GallitoExpression, occasion: Any) {
    if (!view.isAttachedToWindow) {
        // A runnable posted to a view that is not in the window yet runs once it is attached.
        view.post({ expressOnStage(view, expression, occasion) })
        return
    }
    val layer: GallitoLayer? = view.rootView.findViewById(R.id.gallito_layer)
    if (layer != null) {
        layer.express(expression, occasion)
    }
}

// The big moments Gallito has celebrated while the app runs (their occasions). They are kept here, not in a layer:
// the layer is made again with the activity (a rotation) while the presenter's state still says "big moment". Used
// from the main thread only.
private val bigMomentsShown: MutableSet<BigMoment> = HashSet()

/**
 * The page's Gallito [view] asks for the big [moment] (the done page's state names it): the stage's Gallito comes
 * face to face, startled first when [surprised]. A page drawn before it is in the window asks once it is attached.
 */
fun bigMomentOnStage(view: View, moment: BigMoment, surprised: Boolean) {
    if (!view.isAttachedToWindow) {
        view.post({ bigMomentOnStage(view, moment, surprised) })
        return
    }
    val layer: GallitoLayer? = view.rootView.findViewById(R.id.gallito_layer)
    if (layer != null) {
        layer.bigMoment(moment, surprised)
    }
}

/**
 * The page's Gallito [view] asks the stage's Gallito for his confetti toss (the week's real-use goal reached), once for
 * the [occasion] (the presenter's count): a screen drawn again throws nothing new. A page drawn before it is in the
 * window asks once it is attached.
 */
fun confettiOnStage(view: View, occasion: Any) {
    if (!view.isAttachedToWindow) {
        view.post({ confettiOnStage(view, occasion) })
        return
    }
    val layer: GallitoLayer? = view.rootView.findViewById(R.id.gallito_layer)
    if (layer != null) {
        layer.confetti(occasion)
    }
}

/**
 * Gallito takes notes while the learner types in [box] (a typing screen calls this once, when it makes the box): each
 * change of its text while it has the focus is a key, and losing the focus ends the notes. A box that is no longer
 * shown (the answer sent, the page left) loses its focus, or the screen change ends them.
 */
fun typingOnStage(box: EditText) {
    box.addTextChangedListener(TypingWatcher(box))
    box.setOnFocusChangeListener({ _, focused ->
        if (!focused) {
            typingOnStageNow(box, false)
        }
    })
}

// Tells the stage's Gallito of [box]'s window that the learner types ([active]) or stopped.
private fun typingOnStageNow(box: View, active: Boolean) {
    if (!box.isAttachedToWindow) {
        return
    }
    val layer: GallitoLayer? = box.rootView.findViewById(R.id.gallito_layer)
    if (layer != null) {
        layer.learnerTyping(active)
    }
}

// Watches the text of [box]: a change while it has the focus is a key the learner typed (a text the screen puts in
// while it has no focus is not); an empty box after sending is not one either.
private class TypingWatcher(private val box: EditText) : TextWatcher {
    override fun beforeTextChanged(text: CharSequence?, start: Int, count: Int, after: Int) {
    }

    override fun onTextChanged(text: CharSequence?, start: Int, before: Int, count: Int) {
    }

    override fun afterTextChanged(text: Editable?) {
        if (box.hasFocus() && box.isShown && text != null && text.isNotEmpty()) {
            typingOnStageNow(box, true)
        }
    }
}

/**
 * Tells the stage's Gallito of [view]'s window that Settings' Look page is shown ([open] true) or left: he carries two
 * parts of the app on his open wings there (ShowcaseMove), at once when [atOnce] (the window was made again on the
 * page). Nothing when [view] is not in a window yet.
 */
fun lookOnStage(view: View, open: Boolean, atOnce: Boolean) {
    if (!view.isAttachedToWindow && view.rootView === view) {
        return
    }
    val layer: GallitoLayer? = view.rootView.findViewById(R.id.gallito_layer)
    if (layer != null) {
        layer.lookPage(open, atOnce)
    }
}

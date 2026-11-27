package com.localingo.view.core

// StageGallito.kt
//
// What this file does: it is the one Gallito of the living stage (the chosen design "C. Living stage"). He
// stands on the perch of the screen that is shown, plays the moods that screen asks for, and has a life of his own
// while it is calm: now and then he looks to one side, pecks, preens or strolls a little along his card's top edge and
// back, and once in a while does one of his perch shows (a yawn and stretch, a shake, a one-leg balance, nodding off, a
// sneeze that pops a feather loose, humming with music notes); after a long quiet time he dozes off and sleeps until a
// touch wakes him with a wave. When the screen changes he hops to the new screen's perch. On every perch but Today's he
// is small and sits like a hen on a nest (seat): his feet and the bottom of his body down in the card's top edge, to
// save room; he springs up for anything that needs his feet. Idle moves of other kinds (flights, plays, the worm snack)
// plug in through GallitoMove; the director (core GallitoDirector) says when anything starts. With "Remove animations"
// he stands still on the perch in the mood's still pose.
//
// The screens are unchanged: each still calls show on its own GallitoView, which StageFrame lifts onto the card's top
// edge. That view is "held": it draws nothing and only says which mood is shown; the frame says where his perch, his
// walk span, the sky and Today's bubble are. This file draws him, on GallitoLayer, above every screen.
//
// The time of day: late at night (22:00 to 4:59 on the phone's clock) he wears his nightcap,
// switched on over every clip he plays; on the day's first open in the morning (5:00 to 10:59) he crows once, at his
// first calm rest pose (CrowMove). Both are read when the app comes back to the front, as the scene reads its tint.
//
// His reactions to the learner are moves of the same kind that a screen or a
// touch asks for, never the director: the wing-five as a done page's celebration, the confetti toss, the notes while
// the learner types, the welcome back, the button he offers in a hint, and his giggle or dizzy spin when the learner
// taps him (only on his body above his card's edge, while he stands on his perch).
//
// His face layer (core GallitoFace) plays over every clip he plays: random blinks, the sleepy lids of the last half
// minute before he dozes off, the expressions an idle move names on its frames, and those a screen asks for (express).
// His close-up (GallitoCloseUp): while the learner holds a record button (MicDock) he comes close to listen, and the
// dock's buttons glide aside; for a big moment (bigMoment) he comes face to face.
//
// How it fits: GallitoLayer owns one StageGallito, ticks it at every frame, draws what frame gives (when no guide is
// out) in the pose facePose gives, and passes on every touch. ScreenHost tells it of each change of screen
// (changeScreen). The clips are the pipeline's (gallito3d/clips/stage.py); the walk's speed and the hop's frames are
// copied here from there; the face clips are read by GallitoFaceFiles. The perch shows' clips are named in PerchShows,
// and NotePainter draws the humming's notes.

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Canvas
import android.graphics.PointF
import android.graphics.Rect
import android.graphics.RectF
import android.os.SystemClock
import android.view.View
import com.localingo.R
import com.localingo.model.app.rig.Feathers
import com.localingo.model.app.rig.GallitoDirector
import com.localingo.model.app.rig.GallitoFace
import com.localingo.model.app.rig.IdleMoveChoice
import com.localingo.model.app.rig.Next
import com.localingo.model.app.rig.PerchShow
import com.localingo.model.app.rig.Pose
import com.localingo.model.app.rig.RigComp
import com.localingo.model.app.rig.SmallIdle
import com.localingo.model.app.rig.isLateNight
import com.localingo.model.app.rig.isMorningCrowHour
import com.localingo.view.ui.BODY_SIZE
import com.localingo.view.ui.GallitoExpression
import com.localingo.view.ui.GallitoFaceFiles
import com.localingo.view.ui.GallitoMood
import com.localingo.view.ui.GallitoView
import com.localingo.view.ui.MicDock
import com.localingo.view.ui.RigDrawable
import java.time.LocalDate
import java.util.Calendar

// The walk's speed, in canvas pixels of a full-body file per second (WALK_SPEED in gallito3d/clips/stage.py): a brisk
// trot, 5 steps a second.
private const val WALK_SPEED: Float = 148.38f

// The hop's frames: he leaves the ground at HOP_TAKEOFF and lands at HOP_LANDING (gallito3d/clips/stage.py).
private const val HOP_TAKEOFF: Double = 6.0
private const val HOP_LANDING: Double = 20.0

// How high the hop's arc rises over the higher perch, in disc diameters (less when the sky is too low for it).
private const val HOP_HEIGHT: Float = 0.3f

// How tall he is from his feet to his comb's top, in disc diameters.
private const val HEIGHT: Float = 1.07f

// How far his feet sink into the card's top edge, in dp (gallito-ui-depth's plays use the same).
private const val FEET_SINK_DP: Float = 2.5f

// How many walk loops he strolls each way, at most.
private const val STROLL_LOOPS: Int = 3

// Sitting: on every perch but Today's he sits like a hen on a nest, drawn
// StageGeometry.SEAT_DROP lower with his feet and the bottom of his body down in the card's top edge. He springs up
// (his feet rise out of the edge) as anything that needs his feet starts, in STAND_MS: before the hop leaves the ground
// (its frame 6, 100 ms), so he is never cut at the edge in the air. He settles down again after it in SIT_MS.
private const val STAND_MS: Long = 120L
private const val SIT_MS: Long = 250L

// The clips he plays seated: those whose body never leaves the ground (measured on every clip of the pipeline: his
// body's bottom rises at most 7 of the full-body canvas's 1000 pixels and he takes no step), an idle move's or a
// reaction's as well as a mood's. Every other clip needs his feet and is played standing: a jump of joy or cheer, the
// mind blown gag, the hop, a dive, a flight, the one-leg balance.
private val SEATED_CLIPS: Set<Int> = setOf(
    R.raw.gallito_avatar_idle_loop,
    R.raw.gallito_avatar_idle_long,
    R.raw.gallito_avatar_talk_start,
    R.raw.gallito_avatar_talk_loop,
    R.raw.gallito_avatar_talk_end,
    R.raw.gallito_avatar_confused_start,
    R.raw.gallito_avatar_confused_loop,
    R.raw.gallito_avatar_confused_end,
    R.raw.gallito_loading_thinking_start,
    R.raw.gallito_loading_thinking_loop,
    R.raw.gallito_loading_thinking_end,
    R.raw.gallito_emotion_happy_start,
    R.raw.gallito_emotion_happy_end,
    R.raw.gallito_emotion_clap_start,
    R.raw.gallito_emotion_clap_loop,
    R.raw.gallito_emotion_clap_end,
    R.raw.gallito_emotion_joytears_end,
    R.raw.gallito_emotion_sad_start,
    R.raw.gallito_emotion_sad_loop_light,
    R.raw.gallito_emotion_sad_loop_strong,
    R.raw.gallito_emotion_sad_end,
    R.raw.gallito_stage_look_left,
    R.raw.gallito_stage_look_right,
    R.raw.gallito_stage_peck,
    R.raw.gallito_stage_preen,
    R.raw.gallito_stage_doze_off,
    R.raw.gallito_stage_sleep,
    R.raw.gallito_stage_wake,
    R.raw.gallito_idle_yawn,
    R.raw.gallito_idle_shake,
    R.raw.gallito_idle_nod,
    R.raw.gallito_idle_sneeze,
    R.raw.gallito_idle_hum,
    R.raw.gallito_avatar_wave,
    R.raw.gallito_listen_avatar_start,
    R.raw.gallito_listen_avatar_loop,
    R.raw.gallito_listen_avatar_end,
    // The idle moves' and reactions' clips that stay on the ground: they are played seated too.
    R.raw.gallito_react_notes_start,
    R.raw.gallito_react_notes_hold,
    R.raw.gallito_react_notes_write,
    R.raw.gallito_react_notes_end,
    R.raw.gallito_react_hello,
    R.raw.gallito_react_giggle,
    R.raw.gallito_react_five_up,
    R.raw.gallito_react_five_wait,
    R.raw.gallito_dizzy,
    R.raw.gallito_dizzy_shake_off,
    R.raw.gallito_critter_ladybug,
    R.raw.gallito_critter_tail,
    R.raw.gallito_playful_knock,
    R.raw.gallito_play_stand,
    R.raw.gallito_bug_wait,
    R.raw.gallito_bug_gulp,
)

// How long an idle move's "quiet" keeps blinks away after the frame that asked for it, in milliseconds.
private const val MOVE_QUIET_MS: Long = 100L

// How long he stays face to face for a big moment before he backs away, in milliseconds.
private const val BIG_MOMENT_MS: Long = 2_300L

// How long a surprised big moment starts startled before he beams (the length of "surprise_quick"), in milliseconds.
private const val SURPRISE_FIRST_MS: Long = 400L

// How long the welcome back waits for him to be on a perch before it is dropped, in milliseconds.
private const val WELCOME_WAITS_MS: Long = 4_000L

// The humming's clip plays 60 frames a second: frames per millisecond.
private const val HUM_FRAMES_PER_MS: Double = 0.06

// The morning crow's name, and how long after the app came back it may still start (it is the day's first open: when
// the learner goes straight into a task, there is no crow that day).
private const val CROW_MOVE: String = "crow"
private const val CROW_WAIT_MS: Long = 20_000L

// Where the day of the last morning crow is kept (a decoration's own note, not the learner's data).
private const val STAGE_PREFERENCES: String = "gallito_stage"
private const val LAST_CROW_DAY: String = "last_crow_day"

// The nightcap's parts (NIGHTCAP_PARTS in gallito3d/model/nightcap.py): each is switched on through its shape group.
private val NIGHTCAP_PARTS: List<String> =
    listOf("nightcap_tip", "nightcap_pompom", "nightcap_crown", "nightcap_stars", "nightcap_cuff")

// His comb, switched off through its shape group while he wears the nightcap: it is tucked inside the cap, which is a
// cone too narrow to cover it (gallito3d/model/nightcap.py).
private const val COMB_PART: String = "comb"

/** What Gallito is doing on the stage. */
private enum class Doing {
    // On his perch, in the screen's mood (the idles and the dozing are moods of his own on top of it).
    PERCHED,

    // A small idle on his perch: a look, a peck, a preen, or a perch show.
    SMALL,

    // Strolling along his card's top edge and back.
    STROLL,

    // Falling asleep, asleep, waking.
    DOZING,
    SLEEPING,
    WAKING,

    // Hopping to the new screen's perch.
    HOP,

    // An idle move of another kind (GallitoMove).
    MOVE,

    // Close up: listening while the learner speaks, or face to face for a big moment (GallitoCloseUp).
    CLOSE_UP,
    // The shown mood's end part (back to his rest pose), before a celebration takes off.
    ENDING,

    // Not on the stage (a screen with no perch: My data).
    GONE,
}

/**
 * What GallitoLayer draws for him at one moment: the clip, its frame, his feet and his size (layer pixels); in his
 * close-up also his [tilt] (degrees, clockwise), his turns toward the viewer ([turnY], [turnX]: degrees of perspective,
 * about his face's middle at [faceX], [faceY]) and how much the screen dims behind him ([dim], 0 to 1).
 */
class ActorFrame(
    val raw: Int,
    val frame: Double,
    val feetX: Float,
    val feetY: Float,
    val sizePx: Float,
    val tilt: Float = 0f,
    val turnY: Float = 0f,
    val turnX: Float = 0f,
    val faceX: Float = 0f,
    val faceY: Float = 0f,
    val dim: Float = 0f,
)

/** The one Gallito of the stage, drawn on [layer] (GallitoLayer); [context] gives the files of res/raw. */
class StageGallito(private val context: Context, private val layer: View) {

    private val director: GallitoDirector = GallitoDirector()

    // His face layer: random blinks and expressions over every clip he plays.
    private val face: GallitoFace = GallitoFace(GallitoFaceFiles.blinks(context))

    // The expression the running idle move named last on its frames, or null.
    private var moveExpression: String? = null

    // His close-up, the record button that brought him close (it glides aside), when a big moment's startled start
    // turns into his beam (0: no startled start waits), when a big moment ends, whether the last tick was animated,
    // and the close-up's place (feet x, feet y, size) and face middle.
    private val closeUp: GallitoCloseUp = GallitoCloseUp()
    private var closeDock: MicDock? = null
    private var bigMomentBeamsAt: Long = 0L
    private var bigMomentEndsAt: Long = 0L
    private var lastAnimated: Boolean = true
    private val closePlace: FloatArray = FloatArray(3)
    private val closeFace: FloatArray = FloatArray(2)

    // The morning crow (a greeting once a day, not one of the director's idle moves), whether it waits for his next calm
    // rest pose, and until when.
    private val crow: CrowMove = CrowMove(context)
    private var crowWished: Boolean = false
    private var crowWishUntil: Long = 0L

    // The day of the last morning crow is kept here.
    private val preferences: SharedPreferences = context.getSharedPreferences(STAGE_PREFERENCES, Context.MODE_PRIVATE)

    // The nightcap's switch: its parts shown, set over every clip he plays while he wears it.
    private val capPose: Pose = nightcapShown()

    // A debug build's test hour, which replaces the phone's clock (-1: the clock).
    private var testHour: Int = -1

    /** The idle moves of other kinds: each one's file registers here with one line (flight, plays, the worm). */
    val moves: MutableList<GallitoMove> = ArrayList()

    // His reactions to the learner: moves a screen or a touch asks for (never the director).
    private val reactions: Reactions = Reactions(context, layer)

    // A reaction a screen wished for and the screen (its frame) it belongs to: it starts from a rest pose, as a
    // celebration does (the confetti). The welcome waits only for him to be on a perch. A move that is over for him but
    // still draws its own things (the confetti falling), or null.
    private var reactionWished: GallitoMove? = null
    private var reactionWishedOn: StageFrame? = null
    private var welcomeWished: Boolean = false
    private var welcomeWishedAt: Long = 0L
    private var lingering: GallitoMove? = null

    init {
        moves.add(FlightMove(context))
    }

    /** The feathers that fall from him (an idle move's frames drop them): GallitoLayer draws them after him. */
    val feathers: Feathers = Feathers(layer.resources.displayMetrics.density.toDouble())

    // When the feathers last moved on (0: not yet), and the idle move's last frame and its time (a feather starts with
    // a little of his speed; a touch is measured against where he flies).
    private var feathersMovedAt: Long = 0L
    private var lastMoveFrame: MoveFrame? = null
    private var lastMoveAt: Long = 0L

    // The screen (its frame) that has had its celebration, or null: one celebration per showing of a screen. And the
    // screen that wishes for one now, or null: the wish starts from a rest pose (tick).
    private var celebratedOn: StageFrame? = null
    private var celebrationWished: StageFrame? = null

    // The screen's held Gallito view (the voice of its moods and the place of its perch) and its frame, or null.
    private var stageFrame: StageFrame? = null

    // True while Settings' Look page is shown: he carries two parts of the app there (ShowcaseMove), or stands still
    // carrying the first pair with "Remove animations".
    private var lookOpen: Boolean = false

    // What he is doing, the clip that plays, whether it plays again and again, when it started, and what happens when
    // it ends (a clip that plays once).
    private var doing: Doing = Doing.GONE
    private var raw: Int = R.raw.gallito_avatar_idle_loop
    private var repeat: Boolean = true
    private var startedAt: Long = 0L
    private var onEnd: (() -> Unit)? = null

    // How many times a clip that plays again and again has come round since it started.
    private var loopsDone: Long = 0L

    // The screen's mood as he last played it, and whether it moved.
    private var mood: GallitoMood? = null
    private var moving: Boolean = true

    // What the director said while the idle loop played, waiting for the loop to come round to its rest pose.
    private var waitingNext: Next? = null

    // The perch show that plays (while doing is SMALL), or null; whether the sneeze has dropped its feather yet; the
    // painter of the humming's notes, when the humming started (0: no notes are out) and at which of its frames it
    // ended (no note starts after that; the notes already out finish rising).
    private var show: PerchShow? = null
    private var showFeatherDropped: Boolean = false
    private val notePainter: NotePainter = NotePainter(context)
    private var humStartedAt: Long = 0L
    private var humEndedAtFrame: Double = Double.MAX_VALUE

    // The side the humming's notes keep to: 0 for both in turn, or 1 (right) or -1 (left), away from Today's bubble.
    private var humNoteSide: Float = 0f

    // The top of the free sky (under the status bar) when the humming started: the notes fade out before it.
    private var humSkyTop: Float = 0f

    /**
     * True late at night by the phone's clock (22:00 to 4:59, read when the app comes back to the front, refreshClock):
     * he wears his nightcap and every other perch show is the yawn.
     */
    var lateNight: Boolean = false
        private set

    // His feet and his size now (layer pixels), and how far a stroll has taken him from his perch.
    private var feetX: Float = 0f
    private var feetY: Float = 0f
    private var sizePx: Float = 0f
    private var strollOffset: Float = 0f

    // The hop: where it starts and how big he is there.
    private var hopFromX: Float = 0f
    private var hopFromY: Float = 0f
    private var hopFromSize: Float = 0f

    // The stroll: which way he goes (1: right, -1: left), how many loops each way, how many are left this way, and
    // whether he is on the way back.
    private var strollDirection: Int = 1
    private var strollLoops: Int = 0
    private var loopsLeft: Int = 0
    private var strollBack: Boolean = false

    // The idle move that runs, or null.
    private var move: GallitoMove? = null

    // How far he sits (0: standing on his feet, 1: seated low on a small perch): where the last change of it started
    // ([seatFrom]), where it goes ([seatTo]), when it started, the amount last drawn, and whether the next drawing takes
    // the new amount at once (he was put on a perch without a hop).
    private var seatFrom: Float = 0f
    private var seatTo: Float = 0f
    private var seatChangedAt: Long = 0L
    private var seatTakes: Long = SIT_MS
    private var seatNow: Float = 0f
    private var seatAtOnce: Boolean = true

    // Which way the last look in place of a stroll went (on a small perch he does not stroll): the next goes the other.
    private var lookedLeftLast: Boolean = false

    // Reused for reading places from the frame.
    private val point: PointF = PointF()
    private val box: Rect = Rect()

    /** True when he is on the stage (a perch is shown). */
    val present: Boolean
        get() {
            return doing != Doing.GONE && stageFrame != null
        }

    /**
     * The screen changed to [to] (its frame, or null when it has no perch); [animated] when the cards move (else he is
     * on the new perch at once). [now] is the uptime clock in milliseconds.
     */
    fun changeScreen(to: StageFrame?, animated: Boolean, now: Long) {
        val wasHere = present
        stopMove(now)
        leaveCloseUp()
        // The face lets go: an expression of the last screen (or of its idle move) does not carry over.
        face.stop(now)
        moveExpression = null
        // The feathers stay with the card they fell on; the new screen may celebrate again; a wish of the old one goes.
        feathers.clear()
        celebratedOn = null
        celebrationWished = null
        reactionWished = null
        reactionWishedOn = null
        dropLingering()
        show = null
        humStartedAt = 0L
        lookOpen = false
        stageFrame = to
        val held = heldView()
        if (held == null) {
            doing = Doing.GONE
            return
        }
        mood = held.shownMood
        moving = held.shownMoving
        if (!animated || !wasHere) {
            // At once on the new perch, in its mood (seated at once on a small perch, with no sitting down).
            strollOffset = 0f
            seatAtOnce = true
            readPerch()
            beginMood(now)
            return
        }
        // A hop from where he is to the new perch (followed while its card moves in).
        hopFromX = feetX
        hopFromY = feetY
        hopFromSize = sizePx
        strollOffset = 0f
        doing = Doing.HOP
        play(R.raw.gallito_stage_hop, false, now, { beginMood(it) })
    }

    /** The window was touched at ([x], [y], layer pixels) at [now]: it wakes him, or sends an idle move home. */
    fun touched(x: Float, y: Float, now: Long) {
        director.touched(now)
        // A touch wakes his heavy lids too.
        if (face.playing == "sleepy") {
            face.release(now)
        }
        val running = move
        if (running != null) {
            running.interrupt(now, x, y, onHim(x, y))
            return
        }
        // A perch show ends at once: he is back in the screen's mood.
        if (doing == Doing.SMALL && show != null) {
            beginMood(now)
            return
        }
        if (doing == Doing.SLEEPING || doing == Doing.DOZING) {
            wake(now)
        }
    }

    /**
     * The shown screen's work is done (a check-in, a practice, a review round): he will celebrate with the wing-five
     * (WingFiveMove, in place of the celebration flight), once per showing of the screen, when the
     * phone's animations are on ([animated]). It is a wish: the wing goes up from a rest pose (the idle loop's next
     * round, or after the shown mood's end part), once nothing else runs. GallitoLayer asks only while no guide is out.
     */
    fun celebrate(animated: Boolean) {
        val frame = stageFrame
        if (!present || !animated || frame == null || celebratedOn === frame) {
            return
        }
        celebrationWished = frame
    }

    /**
     * A guide (a hint) takes him away from his perch. Today's bubble stays in view meanwhile, as it does in the peek and
     * the lift; the guide's planner keeps him off
     * the bubble's words. A bubble that an earlier move had faded comes back.
     */
    fun guideLeft() {
    }

    /** A guide (a hint) brought him back to his perch at [now]: he stands in the screen's mood again. */
    fun backFromGuide(now: Long) {
        if (doing == Doing.GONE) {
            return
        }
        strollOffset = 0f
        // The guide lands him on his feet: on a small perch he sits down from there.
        seatFrom = 0f
        seatTo = 0f
        seatNow = 0f
        seatChangedAt = now
        beginMood(now)
    }

    /**
     * True when a touch at ([x], [y]) belongs to him (the layer then keeps it): the move that runs wants it (the worm
     * while he stalks it, the raised wing of a wing-five, a tap during his giggle), or it is a tap on his body above his
     * card's edge while he stands calmly on his perch: then he answers it (TapMove) at once.
     */
    fun takesTouch(x: Float, y: Float): Boolean {
        val running = move
        if (running != null) {
            return running.takesTouch(x, y)
        }
        // Only on his perch, calm (no mood of a task), and with the phone's animations on.
        if (!present || !lastAnimated || (doing != Doing.PERCHED && doing != Doing.SMALL)) {
            return false
        }
        if (mood != null && mood != GallitoMood.IDLE) {
            return false
        }
        // His body where it is drawn: lower while he sits.
        val spots = stageSpots()
        if (spots == null) {
            return false
        }
        if (!tapOnBody(x, y, feetX, feetY + seatDrop(sizePx), seatedSize(sizePx), spots.cardTop.top)) {
            return false
        }
        val now = SystemClock.uptimeMillis()
        director.touched(now)
        return startReaction(reactions.taps, now, false)
    }

    /**
     * The milestone of the week (its real-use goal reached): he throws a handful of confetti (ConfettiMove). It is a wish:
     * the toss starts from a rest pose, once nothing else runs. With "Remove animations" ([animated] false) he only beams
     * on his perch. Gives back how long the face he shows plays then, in milliseconds (0: none).
     */
    fun confetti(now: Long, animated: Boolean): Long {
        if (!present) {
            return 0L
        }
        if (!animated) {
            return playFace(GallitoExpression.HAPPY.clipName, now, false)
        }
        reactionWished = reactions.toss
        reactionWishedOn = stageFrame
        return 0L
    }

    /**
     * The learner came back after a while: he peeks over his card and waves (WelcomeMove) as soon as he is on a perch.
     * With "Remove animations" ([animated] false) he only beams on his perch. Gives back how long the face he shows plays
     * then, in milliseconds (0: none).
     */
    fun welcome(now: Long, animated: Boolean): Long {
        if (!animated) {
            welcomeWished = false
            if (!present) {
                return 0L
            }
            return playFace(GallitoExpression.HAPPY.clipName, now, false)
        }
        welcomeWished = true
        // Its wait counts from when he is first on a perch (a cold start takes a while to show the screen).
        welcomeWishedAt = 0L
        return 0L
    }

    /**
     * The learner types ([active] true: a key came in at [now]) or stopped typing ([active] false): he takes notes on a
     * tiny pad while they type (NotesMove), and puts it away when they stop. Nothing with "Remove animations"
     * ([animated] false).
     */
    fun typing(active: Boolean, now: Long, animated: Boolean) {
        val notes = reactions.notes
        if (!active) {
            notes.stop(now)
            return
        }
        if (move === notes && notes.active) {
            notes.keyCameIn(now)
            return
        }
        if (!present || !animated || move != null) {
            return
        }
        if (doing != Doing.PERCHED && doing != Doing.SMALL && doing != Doing.STROLL) {
            return
        }
        if (startReaction(notes, now, false)) {
            notes.keyCameIn(now)
        }
    }

    /**
     * Settings' Look page was shown ([open] true) or left ([open] false) at [now]. Shown, he hops to the middle of his
     * card's edge and carries two parts of the app on his open wings (ShowcaseMove), there at once when [atOnce] (the
     * window was made again on the page, for a new theme: nothing jumps); left, the parts go and he hops home. With
     * "Remove animations" ([animated] false) he stands still at the middle carrying the first pair (stillFrame).
     */
    fun lookPage(open: Boolean, atOnce: Boolean, now: Long, animated: Boolean) {
        val showcase = reactions.showcase
        lookOpen = open
        if (!open) {
            if (move === showcase) {
                showcase.stop(now)
            }
            return
        }
        showcase.startAtOnce(atOnce)
        startShowcase(now, animated)
    }

    // Starts the Look page's showcase at [now] when the page is shown, the phone animates ([animated]) and he is on his
    // perch: an idle move or a perch show gives way to it; a hint, a close-up or a screen hop does not.
    private fun startShowcase(now: Long, animated: Boolean) {
        val showcase = reactions.showcase
        if (!lookOpen || !animated || !present || move === showcase) {
            return
        }
        if (doing == Doing.HOP || doing == Doing.CLOSE_UP || doing == Doing.GONE) {
            return
        }
        if (move != null && reactions.owns(move)) {
            return
        }
        // Not before his card is laid out: the middle of its edge is not known yet (a window just made again).
        val spots = stageSpots()
        if (spots == null || spots.cardTop.width() <= 0f) {
            return
        }
        cancelMove()
        startReaction(showcase, now, false)
    }

    /**
     * Called by GallitoLayer right before it draws him at [now], after the window is laid out: on the Look page the
     * showcase starts then if it has not yet, so a window made again for a new theme shows him carrying from its first
     * frame, with no jump. [animated] is false with "Remove animations".
     */
    fun showcaseBeforeDrawing(now: Long, animated: Boolean) {
        if (lookOpen && move == null && (doing == Doing.PERCHED || doing == Doing.SMALL || doing == Doing.STROLL)) {
            startShowcase(now, animated)
        }
    }

    /** True when he stands still carrying the first pair on the Look page ("Remove animations"). */
    val showcaseStill: Boolean
        get() {
            return lookOpen && present && !lastAnimated && !closeUp.active
        }

    /** Draws the first pair on his wings over his still frame (GallitoLayer calls it while showcaseStill). */
    fun drawShowcaseStill(canvas: Canvas) {
        val place = lookMiddle()
        if (place != null) {
            reactions.showcase.drawStill(canvas, place)
        }
    }

    // The middle of his card's top edge, at his size: where he carries the parts on the Look page; null with no card.
    private fun lookMiddle(): StagePlace? {
        val spots = stageSpots()
        if (spots == null) {
            return null
        }
        return StagePlace(spots.cardTop.centerX(), feetY, sizePx)
    }

    /**
     * A hint brings the learner the button [target] (OfferMove): he flies to it, lifts it a little toward the learner
     * twice and flies home; [tapped] runs when the learner touches it meanwhile. Gives back false, and does nothing, when
     * he cannot now ([animated] false, no perch, a move or a close-up running, the button not wholly shown, or no room
     * clear of text and icons for him holding it up).
     */
    fun offer(target: View, tapped: () -> Unit, now: Long, animated: Boolean): Boolean {
        if (!freeForHint(now, animated)) {
            return false
        }
        reactions.offer.aim(target, tapped)
        return startReaction(reactions.offer, now, false)
    }

    /**
     * A hint's first part: he flies off and peeks out from behind the key [target]
     * (PeekMove), then waits; [tapped] runs when the learner touches it meanwhile. With "Remove animations" ([animated]
     * false) he is shown still, peeking over the key. Gives back false, and does nothing, when he cannot now (no perch,
     * a close-up, a screen hop or a reaction running, the key not wholly shown, or no room free of text above it).
     */
    fun peek(target: View, tapped: () -> Unit, now: Long, animated: Boolean): Boolean {
        // With "Remove animations" he is shown still, peeking over the key, no flight.
        if (!animated) {
            if (!present || closeUp.active || reactions.owns(move)) {
                return false
            }
            reactions.peek.aim(target, tapped, true)
            return startReaction(reactions.peek, now, false)
        }
        if (!freeForHint(now, animated)) {
            return false
        }
        reactions.peek.aim(target, tapped, false)
        return startReaction(reactions.peek, now, false)
    }

    /**
     * The hint's peek ends at [now] (its need cleared, or the lift comes next): from behind the key he ducks and hops
     * home; [then] runs once he is on his perch (at once when he is not peeking).
     */
    fun endPeek(then: () -> Unit, now: Long) {
        if (move === reactions.peek) {
            reactions.peek.goHome(now, then)
            return
        }
        layer.post({ then() })
    }

    // True when a hint may take him now ([animated] false with "Remove animations"): he is on a perch, no close-up,
    // screen hop or reaction runs. A hint comes before an idle move, a perch show, a small idle or a stroll: an idle move
    // that runs ends at once.
    private fun freeForHint(now: Long, animated: Boolean): Boolean {
        if (!present || !animated || closeUp.active || reactions.owns(move)) {
            return false
        }
        if (doing == Doing.HOP || doing == Doing.CLOSE_UP || doing == Doing.ENDING || doing == Doing.GONE) {
            return false
        }
        if (move != null) {
            stopMove(now)
            doing = Doing.PERCHED
        }
        if (doing == Doing.DOZING || doing == Doing.SLEEPING || doing == Doing.WAKING) {
            director.wokeUp(now)
        }
        return true
    }

    /** The hint's need cleared at [now]: a button he brings goes back at once and he flies home (OfferMove). */
    fun endOffer(now: Long) {
        if (move === reactions.offer) {
            reactions.offer.goHome(now)
        }
    }

    /** True while a still peek over a key is shown (a hint with "Remove animations"). */
    val holdsStillPeek: Boolean
        get() {
            return move === reactions.peek && reactions.peek.holdsStill
        }

    /** A move that is over for him but still draws its own things (the confetti falling), or null. */
    val lingeringMove: GallitoMove?
        get() {
            return lingering
        }

    /** The idle move that runs, or null (GallitoLayer draws its frame and its own things). */
    val runningMove: GallitoMove?
        get() {
            return move
        }

    /**
     * Moves him on to [now] (the uptime clock, milliseconds): follows the screen's mood and his perch, ends the clips
     * that are over and asks the director what comes next. [animated] is false with "Remove animations".
     */
    fun tick(now: Long, animated: Boolean) {
        lastAnimated = animated
        moveFeathers(now, animated)
        val held = heldView()
        if (held == null || doing == Doing.GONE) {
            return
        }
        // His face: the heavy lids let go when he is no longer drowsy (a touch, or a wake for a screen's mood). While
        // he dozes off, sleeps or wakes, the stage's clips close and open his eyes themselves: no random blink comes.
        if (face.playing == "sleepy" && !director.drowsy(now)) {
            face.release(now)
        }
        if (doing == Doing.DOZING || doing == Doing.SLEEPING || doing == Doing.WAKING) {
            face.quiet(now, MOVE_QUIET_MS)
        }
        // The screen's mood changed: he follows it (waking first when he sleeps; from a close-up when he is back).
        val shown = held.shownMood
        if (shown !== mood || held.shownMoving != moving) {
            moodChanged(shown, held.shownMoving, now)
        }
        // His close-up: the dock glides with him; a big moment ends after a while; back home, it is forgotten.
        if (closeUp.active) {
            tickCloseUp(now, animated)
            if (doing == Doing.CLOSE_UP) {
                if (!animated) {
                    readPerch()
                    return
                }
                endClipWhenDone(now)
                place(now)
                return
            }
        }
        if (!animated) {
            // "Remove animations": he stands still; a wished celebration is dropped (it must not take off later).
            celebrationWished = null
            readPerch()
            return
        }
        // An idle move of another kind leads him while it runs; its frames say whether Today's bubble fades (a flight
        // or a play through the sky; not a move that stays by his perch).
        // What a finished move still draws (the confetti) goes on until it is done.
        val leftover = lingering
        if (leftover != null && !leftover.drawsAfter(now)) {
            lingering = null
        }
        // The welcome starts as soon as he is on his perch (asleep, he wakes into it); a welcome that could not start for
        // a few seconds since he was first on a perch (a hop, a close-up) is dropped: the moment of coming back has passed.
        if (welcomeWished && welcomeWishedAt == 0L) {
            welcomeWishedAt = now
        }
        if (welcomeWished && now - welcomeWishedAt > WELCOME_WAITS_MS) {
            welcomeWished = false
        }
        if (welcomeWished && move == null && (doing == Doing.PERCHED || doing == Doing.SMALL ||
                doing == Doing.STROLL || doing == Doing.DOZING || doing == Doing.SLEEPING)) {
            // It starts once his card has its place on the screen (not on a screen's very first frame).
            if (startReaction(reactions.welcome, now, false)) {
                welcomeWished = false
                director.wokeUp(now)
                if (face.playing == "sleepy") {
                    face.release(now)
                }
            }
        }
        // On the Look page the showcase comes back whenever it can (after another move, or animations on again).
        if (lookOpen && move == null && (doing == Doing.PERCHED || doing == Doing.SMALL || doing == Doing.STROLL)) {
            startShowcase(now, animated)
        }
        val running = move
        if (running != null) {
            val moveFrame = running.frame(now)
            if (moveFrame == null) {
                move = null
                moveExpression = null
                lastMoveFrame = null
                doing = Doing.PERCHED
                if (running.drawsAfter(now)) {
                    lingering = running
                }
                beginMood(now)
            } else {
                dropFeathers(moveFrame, now)
                faceForMove(moveFrame, now)
            }
            return
        }
        // A perch show moves his eyes in its own clip (no random blink) and the sneeze drops its feather.
        if (doing == Doing.SMALL && show != null) {
            tickShow(now)
        }
        // The clip that plays once ends: what comes next happens (and is placed on the next tick).
        if (endClipWhenDone(now)) {
            place(now)
            return
        }
        val file = file(raw)
        val elapsed = framesSince(now, file)
        // A celebration the screen wished for takes off from a rest pose.
        if (doing == Doing.PERCHED && celebrationWished != null && celebrationWished === stageFrame) {
            celebrateFromRest(elapsed, file.frames, now)
            place(now)
            return
        }
        // A reaction the screen wished for (the confetti) starts from a rest pose too.
        val wished = reactionWished
        if (doing == Doing.PERCHED && wished != null && reactionWishedOn === stageFrame) {
            atRest(elapsed, file.frames, now, {
                reactionWished = null
                reactionWishedOn = null
                doing = Doing.PERCHED
                if (!startReaction(wished, it, false)) {
                    beginMood(it)
                }
            })
            place(now)
            return
        }
        // In the idle loop he asks the director what comes next; its answer starts when the loop comes round to its
        // rest pose (one more time round since the last).
        if (doing == Doing.PERCHED && repeat && raw == R.raw.gallito_avatar_idle_loop) {
            // The last half minute before he dozes off, his lids grow heavy (until a touch or a wake).
            if (director.drowsy(now) && face.playing == null) {
                playFace("sleepy", now, true)
            }
            askDirector(now)
            // The day's morning crow goes before anything the director said, at his first calm rest pose.
            wishCrow(now)
            val rounds = (elapsed / file.frames).toLong()
            if (rounds > loopsDone) {
                loopsDone = rounds
                val waiting = waitingNext
                if (waiting != null) {
                    waitingNext = null
                    act(waiting, now)
                }
            }
        }
        place(now)
    }

    /**
     * The pose to draw the clip [file] in at its frame [frame], at [now]: his face layer's blinks and expression over
     * the clip (an empty pose when the face does nothing). [animated] is false with "Remove animations".
     */
    fun facePose(file: RigComp, frame: Double, now: Long, animated: Boolean): Pose {
        val facePose = face.poseFor(file, frame, now, animated)
        if (!lateNight) {
            return facePose
        }
        // Late at night his nightcap is switched on over the clip (every clip carries it, hidden) and his comb off.
        return facePose.combinedWith(capPose)
    }

    /**
     * The app came back to the front at [now] (or the layer was shown): reads the phone's clock, as the scene does for
     * its tint. Late at night he wears his nightcap; on the day's first open in the morning he will crow once, at his
     * first calm rest pose within a few seconds (no crow that day when the learner goes straight into a task).
     */
    fun refreshClock(now: Long) {
        var hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        if (testHour >= 0) {
            hour = testHour
        }
        lateNight = isLateNight(hour)
        if (!isMorningCrowHour(hour)) {
            crowWished = false
            return
        }
        // The day's first open in the morning: it is noted at once, crow or not.
        val today = LocalDate.now().toString()
        if (preferences.getString(LAST_CROW_DAY, "") == today) {
            return
        }
        preferences.edit().putString(LAST_CROW_DAY, today).apply()
        crowWished = true
        crowWishUntil = now + CROW_WAIT_MS
    }

    /**
     * A debug build's way to try the playful extras on the emulator (MainActivity's "gallito" extra): "knock" and "tug"
     * start that move now when he stands on his perch, "crow" crows at his next calm rest pose, "night" and "morning"
     * set a test hour (23 or 7 o'clock) and "clock" goes back to the phone's clock. [now] is the uptime clock.
     */
    fun debugExtra(name: String, now: Long) {
        if (name == "knock" || name == "tug") {
            if (doing == Doing.PERCHED) {
                waitingNext = null
                startMove(name, now, false)
            }
        } else if (name == "crow") {
            crowWished = true
            crowWishUntil = now + CROW_WAIT_MS
        } else if (name == "night") {
            testHour = 23
            refreshClock(now)
        } else if (name == "morning") {
            testHour = 7
            refreshClock(now)
        } else if (name == "clock") {
            testHour = -1
            refreshClock(now)
        }
    }

    // While the morning crow is wished and he stands calm in his idle loop, it is what he does at the loop's next rest
    // pose; the wish ends when its few seconds are over.
    private fun wishCrow(now: Long) {
        if (!crowWished) {
            return
        }
        if (now > crowWishUntil) {
            crowWished = false
            return
        }
        if (mood == GallitoMood.IDLE && moving) {
            waitingNext = Next.Move(CROW_MOVE)
        }
    }

    // The morning crow starts at [now] from his perch.
    private fun startCrow(now: Long) {
        crowWished = false
        val spots = stageSpots()
        if (spots == null || !crow.ready(spots)) {
            return
        }
        move = crow
        lastMoveFrame = null
        doing = Doing.MOVE
        crow.start(now, spots, false)
    }

    // The pose that switches the nightcap's parts on (each part's shape group fully opaque) and his comb off (its
    // shape group clear: it is tucked inside the cap).
    private fun nightcapShown(): Pose {
        val pose = Pose()
        for (part in NIGHTCAP_PARTS) {
            pose.set("$part>${part}_0.o", 100.0)
        }
        pose.set("$COMB_PART>${COMB_PART}_0.o", 0.0)
        return pose
    }

    /**
     * Plays the [expression] once from [now], over whatever he plays. With "Remove animations" its still pose shows
     * until it ends. Gives back how long it plays, in milliseconds (0 when its clip is missing).
     */
    fun express(expression: GallitoExpression, now: Long): Long {
        return playFace(expression.clipName, now, false)
    }

    // Plays the face clip [name] from [now] ([held]: it repeats its loop until released); listening and sleepy lids
    // blink slowly. Gives back how long the clip is, in milliseconds (0 when there is no such clip).
    private fun playFace(name: String, now: Long, held: Boolean): Long {
        val clip = GallitoFaceFiles.clip(context, name)
        if (clip == null) {
            return 0L
        }
        val slow = name == "sleepy" || name == "listen"
        face.play(clip, now, held, slow)
        val seconds = clip.file.frames / clip.file.frameRate
        return (seconds * 1000.0).toLong()
    }

    // What the running idle move's frame [moveFrame] asks of his face at [now]: quiet (no blinks), and an expression
    // when it names a new one.
    private fun faceForMove(moveFrame: MoveFrame, now: Long) {
        if (moveFrame.faceQuiet) {
            face.quiet(now, MOVE_QUIET_MS)
        }
        val wanted = moveFrame.expression
        if (wanted != null && wanted != moveExpression) {
            playFace(wanted, now, false)
        }
        moveExpression = wanted
    }

    // The wished celebration, [elapsed] frames into the clip that plays ([frames] long) at [now]: in the idle loop (or
    // a mood's loop with no end part) it takes off when the loop comes round; from another mood's loop that mood's end
    // part plays first. When the flight does not fit this screen's sky, the wish is spent at once and nothing changes
    // (one try per showing, flight or not).
    private fun celebrateFromRest(elapsed: Double, frames: Double, now: Long) {
        if (!celebrationFits()) {
            celebrationWished = null
            celebratedOn = stageFrame
            return
        }
        atRest(elapsed, frames, now, { takeOffToCelebrate(it) })
    }

    // [then] runs at a rest pose of the clip that plays ([elapsed] frames into it, [frames] long) at [now]: in the idle
    // loop (or a mood's loop with no end part) when the loop comes round; from another mood's loop after that mood's end
    // part. A clip that plays once: nothing yet (a one-shot mood moves on to its follow-up mood's loop first).
    private fun atRest(elapsed: Double, frames: Double, now: Long, then: (Long) -> Unit) {
        if (!repeat) {
            return
        }
        val shown = mood
        var ending: Int? = null
        if (shown != null && raw == shown.loop) {
            ending = shown.end
        }
        if (ending != null) {
            doing = Doing.ENDING
            play(ending, false, now, then)
            return
        }
        val rounds = (elapsed / frames).toLong()
        if (rounds > loopsDone) {
            loopsDone = rounds
            then(now)
        }
    }

    // The wished celebration (the wing-five) starts at [now]: the wish is spent, and this showing has had its one try.
    private fun takeOffToCelebrate(now: Long) {
        celebrationWished = null
        celebratedOn = stageFrame
        waitingNext = null
        doing = Doing.PERCHED
        startReaction(reactions.five, now, true)
        if (move == null) {
            beginMood(now)
        }
    }

    /**
     * How far he sits at [now] while GallitoLayer draws the clip [drawn] (his own or a running move's): from 0,
     * standing on his feet, to 1, seated like a hen on a nest, drawn StageGeometry.SEAT_DROP perch sizes lower and cut at
     * the edge he is on. He sits on a small perch (every screen but Today) in every clip of SEATED_CLIPS, a move's too;
     * he stands for a clip that needs his feet, the hop, his close-up and the Look page. He springs up in STAND_MS as
     * such a clip starts, and sits down in SIT_MS as it settles; with [animated] false ("Remove animations"), or when he
     * was just put on a perch, it is at once. Gives back the amount, also kept for his taps and notes.
     */
    fun seat(drawn: Int, now: Long, animated: Boolean): Float {
        // Where he should be: seated on a small perch in a clip whose body stays on the ground.
        var target = 0f
        val frame = stageFrame
        val onPerch = doing != Doing.HOP && doing != Doing.STROLL && doing != Doing.CLOSE_UP && !closeUp.active
        if (present && frame != null && frame.smallPerch() && !lookOpen && onPerch && SEATED_CLIPS.contains(drawn)) {
            target = 1f
        }
        // A new target: the change starts from where he is now (quick when he stands up, gentle when he sits down).
        if (target != seatTo) {
            seatFrom = seatNow
            seatTo = target
            seatChangedAt = now
            seatTakes = SIT_MS
            if (target < seatNow) {
                seatTakes = STAND_MS
            }
        }
        if (!animated || seatAtOnce) {
            seatAtOnce = false
            seatFrom = target
            seatNow = target
            return seatNow
        }
        // Eased in and out over the change's time.
        var progress = (now - seatChangedAt).toFloat() / seatTakes.toFloat()
        if (progress > 1f) {
            progress = 1f
        }
        if (progress < 0f) {
            progress = 0f
        }
        val eased = progress * progress * (3f - 2f * progress)
        seatNow = seatFrom + (seatTo - seatFrom) * eased
        return seatNow
    }

    // How big he is drawn now that he sits [seatNow] of the way, for a size of [size] pixels standing: a little bigger
    // while he sits (StageGeometry.SEAT_GROWTH).
    private fun seatedSize(size: Float): Float {
        return size * (1f + seatNow * StageGeometry.SEAT_GROWTH)
    }

    // How much lower he is drawn now that he sits [seatNow] of the way, for a size of [size] pixels standing.
    private fun seatDrop(size: Float): Float {
        return seatNow * StageGeometry.SEAT_DROP * seatedSize(size)
    }

    /** What to draw at [now]: the clip, its frame, his feet and his size; null when he is not on the stage. */
    fun frame(now: Long, animated: Boolean): ActorFrame? {
        if (!present) {
            return null
        }
        if (!animated && !closeUp.active) {
            return stillFrame()
        }
        val file = file(raw)
        var elapsed = framesSince(now, file)
        if (!animated) {
            elapsed = 0.0
        } else if (repeat) {
            elapsed = elapsed % file.frames
        } else if (elapsed > file.frames - 0.001) {
            elapsed = file.frames - 0.001
        }
        if (!closeUp.active) {
            return ActorFrame(raw, elapsed, feetX, feetY, sizePx)
        }
        // Close up: placed between his perch and the close framing, tilted, turned toward the viewer, the screen
        // dimmed behind him.
        // While the learner speaks he stays below the top of the record button's area, or of the words heard when they
        // are higher (they are drawn again over him), in the layer's pixels: the words above stay clear.
        var clearTop = 0f
        val dock = closeDock
        if (dock != null) {
            val me = IntArray(2)
            layer.getLocationInWindow(me)
            clearTop = dock.restingTop() - me[1]
            val words = dock.heardWords
            if (words != null && words.isShown) {
                val at = IntArray(2)
                words.getLocationInWindow(at)
                val wordsTop = (at[1] - me[1]).toFloat()
                if (wordsTop < clearTop) {
                    clearTop = wordsTop
                }
            }
        }
        closeUp.place(feetX, feetY, sizePx, layer.width.toFloat(), layer.height.toFloat(), clearTop, now, animated,
            closePlace)
        closeUp.faceMiddle(closePlace[0], closePlace[1], closePlace[2], closeFace)
        return ActorFrame(raw, elapsed, closePlace[0], closePlace[1], closePlace[2], closeUp.tilt(now, animated),
            closeUp.turnY(now, animated), closeUp.turnX(now, animated), closeFace[0], closeFace[1],
            closeUp.dim(now, animated))
    }

    /**
     * The learner started ([speaking] true) or stopped speaking into the record button [dock] at [now]: he comes close
     * to listen (the dock's buttons glide aside), or goes back to his perch. [animated] is false with "Remove
     * animations": he is close at once, still.
     */
    fun speaking(dock: MicDock, speaking: Boolean, now: Long, animated: Boolean) {
        if (!present) {
            return
        }
        if (speaking) {
            stopMove(now)
            moveExpression = null
            closeDock = dock
            doing = Doing.CLOSE_UP
            closeUp.start(CloseUpKind.SPEAKING, now, animated)
            // His whole body at rest, with the leaning-in face over it: the framing is measured on his full size (the
            // designers' listening clips show him zoomed in, which the close-up would make bigger again).
            playFace("listen", now, true)
            if (closeUp.leavesFirst) {
                // First he takes off and leaves the screen.
                play(R.raw.gallito_flight_takeoff, false, now, { landed ->
                    play(R.raw.gallito_avatar_idle_loop, true, landed, null)
                })
            } else {
                play(R.raw.gallito_avatar_idle_loop, true, now, null)
            }
            return
        }
        if (closeUp.kind != CloseUpKind.SPEAKING) {
            return
        }
        closeUp.end(now, animated)
        // Let go while he was still on his way: he arrives close first and goes home then (tickCloseUp).
        if (closeUp.endWaits) {
            return
        }
        face.release(now)
        beginMood(now)
    }

    /**
     * The view of the words heard so far while he listens close by (the record button's heardWords, when it shows), or
     * null: GallitoLayer draws it again over him, so the learner can always read what the phone heard.
     */
    val heardWordsOver: View?
        get() {
            val dock = closeDock
            if (dock == null || closeUp.kind != CloseUpKind.SPEAKING) {
                return null
            }
            val words = dock.heardWords
            if (words == null || !words.isShown) {
                return null
            }
            return words
        }

    /** True while he is close up (listening to the learner, or a big moment) or on his way there or back. */
    val closeUpActive: Boolean
        get() {
            return closeUp.active
        }

    /** True when a big moment may start now: he is on the stage and not close up already. */
    val mayStartBigMoment: Boolean
        get() {
            return present && !closeUp.active
        }

    /**
     * A big moment at [now] (the learner's first check-in or first practice finished; the presenters decide when): he
     * comes face to face, beams, and backs away. When [surprised] (the first check-in) he is startled first, then
     * beams. With "Remove animations" ([animated] false) he does not come close: he only beams on his perch. Gives
     * back how long the face he shows first plays, in milliseconds (0 when nothing happens).
     */
    fun bigMoment(now: Long, animated: Boolean, surprised: Boolean): Long {
        if (!present || closeUp.active) {
            return 0L
        }
        // The big moment is this showing's celebration: a celebration flight the screen wished for does not follow.
        celebrationWished = null
        celebratedOn = stageFrame
        if (!animated) {
            return playFace(GallitoExpression.HAPPY_BLUSH.clipName, now, false)
        }
        stopMove(now)
        moveExpression = null
        doing = Doing.CLOSE_UP
        closeUp.start(CloseUpKind.BIG_MOMENT, now, animated)
        // Startled first (then the beam comes in tickCloseUp), or the beam at once.
        var startled = 0L
        val length: Long
        if (surprised) {
            startled = SURPRISE_FIRST_MS
            length = playFace(GallitoExpression.SURPRISE_QUICK.clipName, now, false)
            bigMomentBeamsAt = now + startled
        } else {
            length = playFace(GallitoExpression.HAPPY_BLUSH.clipName, now, false)
            bigMomentBeamsAt = 0L
        }
        bigMomentEndsAt = now + startled + BIG_MOMENT_MS
        play(R.raw.gallito_emotion_happy_loop, true, now, null)
        return length
    }

    // The close-up at [now]: the dock glides with him, a big moment ends when its time is up, and once he is back on
    // his perch the close-up is forgotten.
    private fun tickCloseUp(now: Long, animated: Boolean) {
        // A going home that waited for him to arrive close starts now: he goes back to the screen's mood.
        if (closeUp.settle(now, animated)) {
            face.release(now)
            beginMood(now)
        }
        val dock = closeDock
        if (dock != null) {
            closeUp.glideDock(dock, layer, now, animated)
        }
        // A startled start turns into his beam.
        if (closeUp.kind == CloseUpKind.BIG_MOMENT && bigMomentBeamsAt != 0L && now >= bigMomentBeamsAt) {
            bigMomentBeamsAt = 0L
            playFace(GallitoExpression.HAPPY_BLUSH.clipName, now, false)
        }
        if (closeUp.kind == CloseUpKind.BIG_MOMENT && doing == Doing.CLOSE_UP && now >= bigMomentEndsAt) {
            closeUp.end(now, animated)
            beginMood(now)
        }
        if (closeUp.backHome(now)) {
            leaveCloseUp()
        }
    }

    // Forgets the close-up at once and puts the dock's buttons back (back home, or the screen changed).
    private fun leaveCloseUp() {
        val dock = closeDock
        if (dock != null) {
            dock.glide(0f, 0f, 1f, 0f, 0f, 1f)
        }
        closeDock = null
        bigMomentBeamsAt = 0L
        closeUp.clear()
    }

    // When the clip that plays once has ended at [now], what comes next happens; gives back true then.
    private fun endClipWhenDone(now: Long): Boolean {
        val file = file(raw)
        val elapsed = framesSince(now, file)
        if (repeat || elapsed < file.frames) {
            return false
        }
        val then = onEnd
        onEnd = null
        if (then != null) {
            then()
        }
        return true
    }

    /** Where things are on the stage now, for the idle moves (layer pixels); null when he has no perch. */
    fun stageSpots(): StageSpots? {
        val frame = stageFrame
        if (frame == null || heldView() == null || !frame.skyInWindow(box)) {
            return null
        }
        val me = IntArray(2)
        layer.getLocationInWindow(me)
        // The sky's left, right and bottom are the card's left, right and top edge.
        val sky = RectF(
            (box.left - me[0]).toFloat(), (box.top - me[1]).toFloat(),
            (box.right - me[0]).toFloat(), (box.bottom - me[1]).toFloat(),
        )
        val cardTop = RectF(sky.left, sky.bottom, sky.right, sky.bottom)
        // No screen has a bubble on the scene any more, so there is none to keep clear of.
        return StageSpots(feetX, feetY, sizePx, cardTop, sky, null, frame.playElements(), lateNight)
    }

    // The screen's mood changed to [next] (moving or still): he wakes first when he sleeps; the mood that leaves plays
    // its end part first, when it has one; then the new mood begins.
    private fun moodChanged(next: GallitoMood?, nextMoving: Boolean, now: Long) {
        val previous = mood
        mood = next
        moving = nextMoving
        // The screen moved on (the answer was sent, a step runs): he puts his notepad away, then shows the new mood.
        if (doing == Doing.MOVE && move === reactions.notes) {
            reactions.notes.stop(now)
        }
        if (doing == Doing.HOP || doing == Doing.WAKING || doing == Doing.MOVE || doing == Doing.CLOSE_UP) {
            // The hop, the waking, an idle move and the close-up end in the mood shown then.
            return
        }
        if (doing == Doing.SLEEPING || doing == Doing.DOZING) {
            wake(now)
            return
        }
        if (doing == Doing.STROLL) {
            // Back on the perch at once: the screen wants him.
            strollOffset = 0f
        }
        waitingNext = null
        var leaving: Int? = null
        if (previous != null && doing == Doing.PERCHED) {
            leaving = previous.end
        }
        if (leaving != null && nextMoving) {
            play(leaving, false, now, { beginMood(it) })
            return
        }
        beginMood(now)
    }

    // The mood shown begins: its start part once (when it has one), then its loop (again and again, or once for a
    // one-shot, whose last pose stays until the screen shows its follow-up mood).
    private fun beginMood(now: Long) {
        // The humming ends here (at its end, or cut short by a touch or a mood): no note starts after this frame.
        if (show == PerchShow.HUM && humStartedAt != 0L) {
            humEndedAtFrame = (now - humStartedAt) * HUM_FRAMES_PER_MS
        }
        doing = Doing.PERCHED
        show = null
        val shown = mood
        if (shown == null) {
            play(R.raw.gallito_avatar_idle_loop, true, now, null)
            return
        }
        val start = shown.start
        if (start != null) {
            play(start, false, now, { playLoop(shown, it) })
            return
        }
        playLoop(shown, now)
    }

    // The loop part of [shown] from [now].
    private fun playLoop(shown: GallitoMood, now: Long) {
        if (mood !== shown || doing != Doing.PERCHED) {
            return
        }
        play(shown.loop, !shown.oneShot, now, null)
    }

    // Asks the director what he does next, while he stands calmly in his idle loop; its answer waits for the loop's
    // rest pose (act).
    private fun askDirector(now: Long) {
        if (waitingNext != null) {
            return
        }
        val calm = mood == GallitoMood.IDLE && moving
        val spots = stageSpots()
        val choices: MutableList<IdleMoveChoice> = ArrayList()
        for (candidate in moves) {
            var ready = false
            if (spots != null) {
                ready = candidate.ready(spots)
            }
            choices.add(IdleMoveChoice(candidate.name, ready, candidate.gapMs, candidate.oncePerDay))
        }
        val next = director.next(now, calm, choices, lateNight)
        if (next !is Next.Stay) {
            waitingNext = next
        }
    }

    // Does what the director said, at the idle loop's rest pose.
    private fun act(next: Next, now: Long) {
        if (next is Next.Small) {
            small(next.idle, now)
        } else if (next is Next.Move && next.name == CROW_MOVE) {
            startCrow(now)
        } else if (next is Next.Show) {
            perchShow(next.show, now)
        } else if (next is Next.Move) {
            startMove(next.name, now, false)
        } else if (next is Next.Doze) {
            // The doze's own clip closes his eyes: the face lets go.
            face.stop(now)
            doing = Doing.DOZING
            play(R.raw.gallito_stage_doze_off, false, now, {
                doing = Doing.SLEEPING
                play(R.raw.gallito_stage_sleep, true, it, null)
            })
        }
    }

    // A small idle: a look, a peck or a preen played once, or a stroll; then the idle loop again.
    private fun small(idle: SmallIdle, now: Long) {
        // A stroll needs his feet: seated on a small perch he looks around instead, to the side away from the last look.
        var chosen = idle
        val frame = stageFrame
        if (chosen == SmallIdle.STROLL && frame != null && frame.smallPerch()) {
            chosen = SmallIdle.LOOK_LEFT
            if (lookedLeftLast) {
                chosen = SmallIdle.LOOK_RIGHT
            }
            lookedLeftLast = !lookedLeftLast
        }
        if (chosen == SmallIdle.STROLL) {
            stroll(now)
            return
        }
        var clip = R.raw.gallito_stage_peck
        if (chosen == SmallIdle.LOOK_LEFT) {
            clip = R.raw.gallito_stage_look_left
        } else if (chosen == SmallIdle.LOOK_RIGHT) {
            clip = R.raw.gallito_stage_look_right
        } else if (chosen == SmallIdle.PREEN) {
            clip = R.raw.gallito_stage_preen
        }
        doing = Doing.SMALL
        play(clip, false, now, { beginMood(it) })
    }

    // A perch show played once on his perch; then the idle loop again. Any expression lets go of his face first (the
    // show's clip moves his eyes itself).
    private fun perchShow(chosen: PerchShow, now: Long) {
        face.stop(now)
        show = chosen
        showFeatherDropped = false
        if (chosen == PerchShow.HUM) {
            humStartedAt = now
            humEndedAtFrame = Double.MAX_VALUE
            humNoteSide = noteSideAwayFromBubble()
            humSkyTop = skyTop()
        }
        doing = Doing.SMALL
        play(clipOfShow(chosen), false, now, { beginMood(it) })
    }

    // While a perch show plays at [now]: no random blink, and the sneeze drops one feather onto his card's top edge.
    private fun tickShow(now: Long) {
        face.quiet(now, MOVE_QUIET_MS)
        if (show != PerchShow.SNEEZE || showFeatherDropped) {
            return
        }
        if (framesSince(now, file(raw)) < SNEEZE_FEATHER_FRAME) {
            return
        }
        showFeatherDropped = true
        val spots = stageSpots()
        if (spots == null) {
            return
        }
        // From his chest, with no speed of his own (he is on his perch; lower while he sits).
        val chestY = feetY + seatDrop(sizePx) - 0.4f * seatedSize(sizePx)
        feathers.drop(
            feetX.toDouble(), chestY.toDouble(), 1, 0.0,
            spots.cardTop.left.toDouble(), spots.cardTop.right.toDouble(), spots.cardTop.top.toDouble(),
        )
    }

    /**
     * Draws on [canvas] the humming's music notes at [now] (GallitoLayer calls it after drawing him): while he hums,
     * and until the last note out has risen away. Nothing with "Remove animations" ([animated] false).
     */
    fun drawNotes(canvas: Canvas, now: Long, animated: Boolean) {
        if (humStartedAt == 0L) {
            return
        }
        if (!animated) {
            humStartedAt = 0L
            return
        }
        val frames = (now - humStartedAt) * HUM_FRAMES_PER_MS
        // The notes rise from his beak, which is lower while he sits.
        val drawnFeetY = feetY + seatDrop(sizePx)
        val drawnSize = seatedSize(sizePx)
        if (!notePainter.draw(canvas, frames, humEndedAtFrame, humNoteSide, humSkyTop, feetX, drawnFeetY, drawnSize)) {
            // Every note has risen away.
            humStartedAt = 0L
        }
    }

    // The top of the free sky above his card, in the layer's pixels (under the status bar), or 0 when there is none.
    private fun skyTop(): Float {
        val spots = stageSpots()
        if (spots == null) {
            return 0f
        }
        return spots.sky.top
    }

    // The side the humming's notes keep to: away from Today's speech bubble (its words stay clear), or 0 (both sides in
    // turn) on a screen with no bubble.
    private fun noteSideAwayFromBubble(): Float {
        val spots = stageSpots()
        if (spots == null) {
            return 0f
        }
        val bubble = spots.bubble
        if (bubble == null) {
            return 0f
        }
        if (bubble.centerX() > feetX) {
            return -1f
        }
        return 1f
    }

    // A stroll along the card's top edge: toward the side with more room, a few walk loops, and back. With too little
    // room on both sides he pecks instead.
    private fun stroll(now: Long) {
        val frame = stageFrame
        if (frame == null || !frame.walkSpanInWindow(box)) {
            return
        }
        val me = IntArray(2)
        layer.getLocationInWindow(me)
        // He keeps to the screen's walk span on the card's top edge (on Today, left of his bubble).
        val roomLeft = feetX - (box.left - me[0])
        val roomRight = (box.right - me[0]) - feetX
        val loopLength = loopTravel()
        var direction = 1
        var room = roomRight
        if (roomLeft > roomRight) {
            direction = -1
            room = roomLeft
        }
        val loops = minOf(STROLL_LOOPS, (room / loopLength).toInt())
        if (loops < 1) {
            small(SmallIdle.PECK, now)
            return
        }
        strollDirection = direction
        strollLoops = loops
        strollBack = false
        doing = Doing.STROLL
        turnIn(now)
    }

    // The stroll's turn into the walk, the way he goes now.
    private fun turnIn(now: Long) {
        var clip = R.raw.gallito_stage_walk_right_in
        if (strollDirection < 0) {
            clip = R.raw.gallito_stage_walk_left_in
        }
        loopsLeft = strollLoops
        play(clip, false, now, { walkLoop(it) })
    }

    // One walk loop, the way he goes now; after the last one, the turn out.
    private fun walkLoop(now: Long) {
        if (doing != Doing.STROLL) {
            return
        }
        if (loopsLeft <= 0) {
            turnOut(now)
            return
        }
        loopsLeft = loopsLeft - 1
        var clip = R.raw.gallito_stage_walk_right
        if (strollDirection < 0) {
            clip = R.raw.gallito_stage_walk_left
        }
        play(clip, false, now, { walkLoop(it) })
    }

    // The stroll's turn out of the walk; then he walks back, or, back on his perch, stands in his mood again.
    private fun turnOut(now: Long) {
        var clip = R.raw.gallito_stage_walk_right_out
        if (strollDirection < 0) {
            clip = R.raw.gallito_stage_walk_left_out
        }
        play(clip, false, now, {
            if (doing != Doing.STROLL) {
                return@play
            }
            if (strollBack) {
                strollOffset = 0f
                beginMood(it)
            } else {
                strollBack = true
                strollDirection = -strollDirection
                turnIn(it)
            }
        })
    }

    // He wakes with a wave, then shows the screen's mood.
    private fun wake(now: Long) {
        director.wokeUp(now)
        doing = Doing.WAKING
        play(R.raw.gallito_stage_wake, false, now, { beginMood(it) })
    }

    // True when the celebration (the wing-five) fits the stage now: it needs only his perch.
    private fun celebrationFits(): Boolean {
        val spots = stageSpots()
        if (spots == null) {
            return false
        }
        return reactions.five.ready(spots)
    }

    // The idle move named [name] starts at [now], when it is still ready; [celebrate] when a screen wished for it (it
    // is then that screen's one celebration).
    private fun startMove(name: String, now: Long, celebrate: Boolean) {
        val spots = stageSpots()
        if (spots == null) {
            return
        }
        for (candidate in moves) {
            if (candidate.name == name && candidate.ready(spots)) {
                director.moveStarted(name, now)
                move = candidate
                lastMoveFrame = null
                doing = Doing.MOVE
                if (celebrate) {
                    celebratedOn = stageFrame
                }
                candidate.start(now, spots, celebrate)
                return
            }
        }
    }

    // Ends the idle move that runs at once, with no way home (a screen change).
    private fun stopMove(now: Long) {
        val running = move
        if (running != null) {
            running.cancel()
        }
        move = null
        moveExpression = null
    }

    /** Ends the idle move that runs at once (the layer was hidden, or "Remove animations" was switched on). */
    fun cancelMove() {
        // A still peek over a key (a hint with "Remove animations") stays until the hint ends.
        if (move === reactions.peek && reactions.peek.holdsStill) {
            return
        }
        dropLingering()
        val running = move
        if (running != null) {
            running.cancel()
            move = null
            moveExpression = null
            doing = Doing.PERCHED
        }
    }

    // Takes away at once what a finished move still drew (the confetti).
    private fun dropLingering() {
        val leftover = lingering
        if (leftover != null) {
            leftover.cancel()
        }
        lingering = null
    }

    // The reaction [reaction] starts at [now] from his perch, cutting a small idle or a stroll short; [celebrate] when
    // it is a screen's celebration. Gives back false, and changes nothing, when it does not fit the stage now.
    private fun startReaction(reaction: GallitoMove, now: Long, celebrate: Boolean): Boolean {
        strollOffset = 0f
        readPerch()
        val spots = stageSpots()
        if (spots == null || !reaction.ready(spots)) {
            return false
        }
        // A finished move's leftovers stay (the confetti may still fall); a waiting answer of the director is dropped.
        waitingNext = null
        // A perch show cut short ends as beginMood ends it: the humming's notes stop starting.
        if (show == PerchShow.HUM && humStartedAt != 0L) {
            humEndedAtFrame = (now - humStartedAt) * HUM_FRAMES_PER_MS
        }
        show = null
        move = reaction
        lastMoveFrame = null
        doing = Doing.MOVE
        if (celebrate) {
            celebratedOn = stageFrame
        }
        reaction.start(now, spots, celebrate)
        return true
    }

    // Starts the clip [clip] at [now]: again and again when [again], else once and then [then] (given the time it
    // ended).
    private fun play(clip: Int, again: Boolean, now: Long, then: ((Long) -> Unit)?) {
        raw = clip
        repeat = again
        startedAt = now
        loopsDone = 0L
        if (then == null) {
            onEnd = null
            return
        }
        val file = file(clip)
        val endsAt = now + (file.frames * 1000.0 / file.frameRate).toLong()
        onEnd = { then(endsAt) }
    }

    // Where he stands now: on his perch, a stroll's way from it, or on the hop's arc.
    private fun place(now: Long) {
        readPerch()
        if (doing == Doing.STROLL && (raw == R.raw.gallito_stage_walk_left || raw == R.raw.gallito_stage_walk_right)) {
            // While a walk loop plays he moves at the walk's speed (his feet stay put on the edge).
            val file = file(raw)
            val loopFrames = framesSince(now, file)
            val speed = WALK_SPEED * BODY_SIZE * sizePx / 1000f
            val walked = loopFrames.toFloat() / file.frameRate.toFloat() * speed
            val done = (strollLoops - loopsLeft - 1) * loopTravel()
            var offset = strollDirection * (done + walked)
            if (strollBack) {
                offset = -strollDirection * strollLoops * loopTravel() + offset
            }
            feetX = feetX + offset
            strollOffset = offset
        } else if (doing == Doing.STROLL) {
            // Turning, or between the two ways: where the last loop left him.
            feetX = feetX + strollOffset
        }
        if (doing == Doing.HOP) {
            hopPlace(now)
        }
    }

    // On the hop: still at the start before he leaves the ground, on an arc to the perch in the air, then on it; his
    // size changes on the way.
    private fun hopPlace(now: Long) {
        val file = file(R.raw.gallito_stage_hop)
        val at = framesSince(now, file)
        val toX = feetX
        val toY = feetY
        val toSize = sizePx
        if (at < HOP_TAKEOFF) {
            feetX = hopFromX
            feetY = hopFromY
            sizePx = hopFromSize
            return
        }
        if (at > HOP_LANDING) {
            return
        }
        val progress = ((at - HOP_TAKEOFF) / (HOP_LANDING - HOP_TAKEOFF)).toFloat()
        val eased = progress * progress * (3f - 2f * progress)
        val rise = HOP_HEIGHT * maxOf(hopFromSize, toSize)
        val top = minOf(hopFromY, toY) - rise
        feetX = hopFromX + (toX - hopFromX) * eased
        // A parabola through the start, the top and the end.
        val straight = hopFromY + (toY - hopFromY) * eased
        val lift = (straight - top) * 4f * progress * (1f - progress)
        feetY = straight - lift
        sizePx = hopFromSize + (toSize - hopFromSize) * eased
        // All of him stays in the sky, under the status bar (he is about HEIGHT disc diameters tall): a low sky
        // flattens the arc.
        val frame = stageFrame
        if (frame != null && frame.skyInWindow(box)) {
            val me = IntArray(2)
            layer.getLocationInWindow(me)
            val highestFeet = (box.top - me[1]) + HEIGHT * sizePx
            if (feetY < highestFeet) {
                feetY = highestFeet
            }
        }
    }

    /**
     * True when the next drawing shows only his own clip on his perch, nothing else of his moving: no idle move or
     * reaction (nor one still drawing, like falling confetti), no feathers, no music notes, not close up, not in a small
     * idle, a stroll, a hop or the dozing. Then GallitoLayer may draw him less often while he hardly moves (its still
     * and calm rules, needsDrawing).
     */
    /**
     * The top of the sky above his card in the layer's pixels (just under the status bar), or -1 when there is none:
     * GallitoLayer keeps a jump of his clip under it on a short phone, as the hop's clamp does.
     */
    fun skyTopInLayer(): Float {
        val frame = stageFrame
        if (frame == null || !frame.skyInWindow(box)) {
            return -1f
        }
        val me = IntArray(2)
        layer.getLocationInWindow(me)
        return (box.top - me[1]).toFloat()
    }

    fun drawsOnlyHisClip(): Boolean {
        return present && doing == Doing.PERCHED && move == null && lingering == null && feathers.shown.isEmpty() &&
            humStartedAt == 0L && !closeUp.active
    }

    /**
     * True when, while a move runs, nothing of the stage's own is drawn besides it: nothing lingering, no feathers, no
     * music notes, not close up. Then GallitoLayer asks the move itself (GallitoMove.drawsOnlyHim).
     */
    fun drawsOnlyTheMove(): Boolean {
        return present && move != null && lingering == null && feathers.shown.isEmpty() && humStartedAt == 0L &&
            !closeUp.active
    }

    /**
     * Reads where he stands again just before he is drawn at [now] (GallitoLayer, after the window's layout). The
     * clock's tick may come before a new window is laid out (a new theme, a turn of the phone, the app's start): the
     * perch read then is not where his card ends up, and the first frame drew him off his perch. Nothing to do while an
     * idle move or a reaction leads him (it places him itself) or while he is not on the stage.
     */
    fun placeBeforeDrawing(now: Long) {
        if (!present || move != null) {
            return
        }
        place(now)
    }

    // Reads his perch from the frame: the point between his feet on the card's top edge (it follows the card while it
    // moves), and his size.
    private fun readPerch() {
        val frame = stageFrame
        if (frame == null || !frame.perchPointInWindow(point)) {
            return
        }
        val me = IntArray(2)
        layer.getLocationInWindow(me)
        sizePx = frame.perchSize()
        feetX = point.x - me[0]
        // His feet sink a little into the edge, so they touch it.
        feetY = point.y - me[1] + FEET_SINK_DP * layer.resources.displayMetrics.density
    }

    // The still pose with "Remove animations": the mood's loop (a one-shot's follow-up mood) at its first frame.
    private fun stillFrame(): ActorFrame {
        // On the Look page he carries the first pair, still, at the middle of the edge (drawShowcaseStill adds it).
        if (lookOpen) {
            val middle = lookMiddle()
            if (middle != null) {
                return ActorFrame(R.raw.gallito_look_hold, 0.0, middle.feetX, middle.feetY, middle.sizePx)
            }
        }
        var still = mood
        if (still != null && still.oneShot) {
            val after = still.then
            if (after != null) {
                still = after
            }
        }
        var clip = R.raw.gallito_avatar_idle_loop
        if (still != null) {
            clip = still.loop
        }
        return ActorFrame(clip, 0.0, feetX, feetY, sizePx)
    }

    // How far one walk loop takes him, in layer pixels.
    private fun loopTravel(): Float {
        val file = file(R.raw.gallito_stage_walk_left)
        val seconds = file.frames / file.frameRate
        return (WALK_SPEED * seconds).toFloat() * BODY_SIZE * sizePx / 1000f
    }

    // True when ([x], [y]) is on him: within a disc diameter of his middle (where an idle move has taken him).
    private fun onHim(x: Float, y: Float): Boolean {
        var atX = feetX
        var atY = feetY
        var size = sizePx
        val moving = lastMoveFrame
        if (move != null && moving != null) {
            atX = moving.feetX
            atY = moving.feetY
            size = moving.sizePx
        }
        // Seated he is drawn lower and a little bigger.
        atY = atY + seatDrop(size)
        size = seatedSize(size)
        val middleY = atY - 0.45f * size
        val dx = x - atX
        val dy = y - middleY
        return dx * dx + dy * dy <= size * size * 0.25f
    }

    // The feathers move on to [now]; with "Remove animations" there are none.
    private fun moveFeathers(now: Long, animated: Boolean) {
        if (!animated) {
            feathers.clear()
            feathersMovedAt = 0L
            return
        }
        if (feathersMovedAt != 0L) {
            feathers.step((now - feathersMovedAt) / 1000.0)
        }
        feathersMovedAt = now
    }

    // The feathers the idle move's frame [moveFrame] drops at [now] fall from his body, with a little of his speed
    // (measured from the move's last frame), onto his card's top edge.
    private fun dropFeathers(moveFrame: MoveFrame, now: Long) {
        val before = lastMoveFrame
        var speedX = 0.0
        if (before != null && now > lastMoveAt) {
            speedX = (moveFrame.feetX - before.feetX) / ((now - lastMoveAt) / 1000.0)
        }
        lastMoveFrame = moveFrame
        lastMoveAt = now
        if (moveFrame.featherDrops <= 0) {
            return
        }
        val spots = stageSpots()
        if (spots == null) {
            return
        }
        val bodyY = moveFrame.feetY - 0.4f * moveFrame.sizePx
        feathers.drop(
            moveFrame.feetX.toDouble(), bodyY.toDouble(), moveFrame.featherDrops, speedX,
            spots.cardTop.left.toDouble(), spots.cardTop.right.toDouble(), spots.cardTop.top.toDouble(),
        )
    }

    // The screen's held Gallito view, or null when there is none (no frame, or a screen with no perch).
    private fun heldView(): GallitoView? {
        val frame = stageFrame
        if (frame == null) {
            return null
        }
        return frame.gallito
    }

    // How many frames of [file] have played since the clip started.
    private fun framesSince(now: Long, file: RigComp): Double {
        return (now - startedAt) * file.frameRate / 1000.0
    }

    // The clip [clip], read once and kept, without his disc.
    private fun file(clip: Int): RigComp {
        return RigDrawable.fileOnStage(context, clip)
    }
}

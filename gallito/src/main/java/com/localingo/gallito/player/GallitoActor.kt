package com.localingo.gallito.player

// GallitoActor.kt
//
// What this file does: it is one Gallito and his life. He stands on his perch (the top edge of a box of the page, or
// the floor of his own box) and plays the mood he is asked for: its start part once, its loop again and again, and its
// end part when he goes back to calm. A new mood with a start part begins at once, from the pose he has (the engine
// blends the cut). While the page is calm (the IDLE mood) he has a life of his own: now and then he looks to one side,
// pecks, preens or strolls a little along his edge and back, and once in a while does one of his perch shows (a yawn
// and stretch, a shake, a one-leg balance, nodding off, a sneeze, humming, a mind-blown "wow", pondering with a
// thought cloud); after a long quiet time he dozes off and
// sleeps until a touch or a new mood wakes him with a wave. His face blinks by itself. When his perch moves to a new
// place (another page), he hops there; once he has landed, a mood other than calm begins without the hop's last wobbles
// (GALLITO_HOP_MS). On the way he takes his new size early when he shrinks (from Today's big perch onto a task card),
// and never goes below the top edge of the thing he hops onto, so a card that rises under him lifts him with it and he
// never covers its words. A new perch on the same edge (a new step of the same card) is a quicker hop, in place or
// along the edge, landed in about 0.58 seconds (the old app's step change), and the new mood begins about
// 0.63 seconds after the step changed. For the HINT mood he flies off and peeks from behind the key the page marked
// (PeekMove); at a round or small key he stands beside it or on it instead (BesideKey.kt), flying there and back around
// the page's words, never across them (SideFlight; out of sight in a hurry when that key leaves the page), and with no
// key marked he stays on his perch; where he does not peek, he has a curious look. A perch that moves or changes while
// he peeks is followed: he goes home to it from behind the key (in a hurry when it is a new perch, or when the key
// leaves), never with a jump; but when a new page's card rises from below over the key he shows over, he steps up onto
// the key and hops onto the card's edge, riding it up (as in the old app). A joy asked while he peeks (the learner
// tapped the key he showed) sends him home that way in a hurry, and the joy goes on from its jump as he lands, so all
// of it shows soon. While the page gives him parts to hold (Settings' Look: GallitoHolds) and he is calm, he opens his
// wings like a waiter's palms and holds them (ShowcaseHold.kt). On a page, LISTENING (the learner speaks) brings him
// close (CloseUpMove): from whatever he did he takes off and leaves through the top of the window (from beside the
// record key, past its right edge, so he crosses none of the card's words), then rises huge from its bottom left and
// listens, the page dimmed a little behind him; when the mood leaves LISTENING he springs back onto his perch, and the
// new mood begins there. In his own box he listens on his floor. With the phone's animations removed he stands still in
// the mood's still pose (or peeks still over the key, or listens still in the close framing).
//
// His clips are large files (Gallito v2), so he never plays a clip before it is read: when he first appears he has
// every mood's clips and the hint's read in the background (the wanted mood's first), and he shows nothing until the
// wanted mood's clips are read; a new mood waits, in the mood he shows, until its clips are read (only in his first
// moments); what the director says next is read while the idle loop comes to its next rest pose (at its start or its
// middle), and waits for another if it must.
//
// The rules of his life are the app's old StageGallito.kt, kept (only his idle life comes quicker): the director
// (GallitoDirector) says when anything starts, the clips and their frames come from the 3D pipeline
// (gallito3d/clips/cube_life.py and cube_life_group.py, which keep the v1 clip names). Left out, with
// the screens they served: the flights, the plays with the cards, the worm snack, the critters, the celebrations and
// reactions, the big moment's face to face close-up, the morning crow and the nightcap, the falling feathers and the
// music notes, and sitting on a small perch.
//
// How it fits: Gallito.kt makes one actor for his box (Gallito) or for a page (GallitoPage), tells it the mood, the
// perch, the hint key and, on a page, the page's size, and calls draw at every frame of the page. The actor draws
// through the engine's ClipPainter (close up, through CloseUpMove).

import android.content.Context
import android.graphics.Canvas
import android.graphics.RectF
import com.localingo.gallito.GallitoMood
import com.localingo.gallito.R
import com.localingo.gallito.engine.ClipPainter
import com.localingo.gallito.engine.STANDING_HEIGHT
import com.localingo.gallito.engine.bodyCanvasScale

// The walk's speed, in canvas pixels of a full-body clip per second (WALK_SPEED in gallito3d/clips/stage.py): a brisk
// trot, 5 steps a second.
private const val WALK_SPEED: Float = 148.38f

// How many walk loops he strolls each way, at most.
private const val STROLL_LOOPS: Int = 3

// The hop's frames: he leaves the ground at HOP_TAKEOFF and lands at HOP_LANDING (gallito3d/clips/cube_life.py,
// stage_hop). The clip jumps by itself (up and down again, 200 canvas pixels high); in the air he is carried along
// the straight line from his old perch to the new one.
private const val HOP_TAKEOFF: Double = 29.0
private const val HOP_LANDING: Double = 62.0

// The hop is played from this frame of its clip, so his crouch before he leaves the ground is short (11 frames, about
// 0.18 seconds): on a new page the card that rises under him is soon clear of him. At HOP_SETTLED he stands in his own
// shape again (GALLITO_HOP_MS after the hop began).
private const val HOP_FROM: Double = 18.0
private const val HOP_SETTLED: Double = 81.0

// A hop onto a new perch on the same edge (a new step of the same card) is played from STEP_HOP_FROM, at the bottom of
// the crouch, so he leaves at once and has landed about 0.58 seconds later; a mood other than calm begins at
// STEP_HOP_MOOD_FROM, after a short squash on landing (about 0.63 seconds after the step changed). The old app's step
// change had him back on the card's edge 0.53 seconds after the change and standing 0.63 seconds after.
private const val STEP_HOP_FROM: Double = 27.0
private const val STEP_HOP_MOOD_FROM: Double = 65.0

// Two perches count as the same edge when their feet lines are at most this many of his sizes apart and his sizes on
// them differ by at most this part of it.
private const val SAME_EDGE_SIZES: Float = 0.05f

// When he shrinks on a hop (from Today's big perch onto a smaller one), he has his new size this many frames after the
// frame the hop is played from, before his crouch deepens: a card that rises under him never meets his big body.
private const val SHRINK_FRAMES: Double = 6.0

// A perch that comes back this soon after his last one went (a page changed) is reached with a hop, in milliseconds.
private const val HOP_AFTER_GONE_MS: Long = 500L

// How long the quiet that a clip with its own eye moves asks for keeps blinks away, in milliseconds.
private const val MOVE_QUIET_MS: Long = 100L

// The face expressions he plays: the heavy lids before he dozes off, and his look when he cannot peek in a hint.
private const val SLEEPY_FACE: String = "sleepy"
private const val CURIOUS_FACE: String = "curious"

// The idle loop's second rest pose, a frame (of 480) in its middle where he stands as still as at its start: what the
// director said may start there too, so it need not wait for the whole 8 second loop to come round.
private const val IDLE_LOOP_MIDDLE_REST: Double = 232.0

// A close-up leaves from where he was drawn last when that was at most this long ago (milliseconds): from a peek or a
// stroll as it was; else from his perch.
private const val RECENT_DRAWING_MS: Long = 100L

/** What Gallito is doing. */
private enum class Doing {
    // On his perch, in the mood shown.
    PERCHED,

    // A small idle or a perch show on his perch.
    SMALL,

    // Strolling along his edge and back.
    STROLL,

    // Falling asleep, asleep, waking.
    DOZING,
    SLEEPING,
    WAKING,

    // Hopping to a new perch.
    HOP,

    // Flying to the place beside a key, or back from it (SideFlight).
    FLIGHT,

    // Peeking from behind a key (PeekMove).
    HINT,

    // Close up while the learner speaks, or on his way there or back (CloseUpMove).
    CLOSE_UP,

    // Not shown: there is no perch.
    GONE,
}

/** One Gallito and his life; [context] gives his clips (res/raw). Main thread only. */
internal class GallitoActor(context: Context) {

    /** The engine's door: it reads, measures and draws his clips, and plays his face. */
    private val painter: ClipPainter = ClipPainter(context)

    // The director of his idle life, and the hint's peek.
    private val director: GallitoDirector = GallitoDirector()
    private val peek: PeekMove = PeekMove(painter)

    // Keeps his comb in the window while the hop's own jump lifts him.
    private val ceiling: RoomCeiling = RoomCeiling(painter)

    // His flight to the place beside a key and back, around the page's words.
    private val flight: SideFlight = SideFlight(painter)

    // His close-up while the learner speaks, which dims the page with the module's scrim color.
    private val closeUp: CloseUpMove = CloseUpMove(painter, context.getColor(R.color.gallito_scrim))

    // The page he is drawn over (canvas pixels, and pixels per dp), told only by a page (setPage): on a page,
    // LISTENING brings him close; in his own box it does not.
    private var onPage: Boolean = false
    private var pageWidth: Float = 0f
    private var pageHeight: Float = 0f
    private var pageDensity: Float = 1f

    // What was drawn of him last and when (0: never), for a close-up that leaves from there.
    private var lastDrawn: DrawnFrame? = null
    private var lastDrawnAt: Long = 0L

    /** The mood the page or the box asks for; the next frame follows it. */
    var wantedMood: GallitoMood = GallitoMood.IDLE

    // The perch and the hint key the host told last (canvas pixels), or null; the key's corners, where along it he
    // likes to peek (0 its left, 1 its right) and which key it is (a new key has a new number).
    private var perch: PerchSpot? = null
    private var hintKey: RectF? = null
    private var hintKeyRadius: Float = 0f
    private var hintAlong: Float = 0.5f
    private var hintKeyNumber: Int = 0

    // What he does, the clip that plays, whether it plays again and again, when it started, what happens when it ends
    // (a clip that plays once), and how many rest poses of the idle loop have passed (two each round).
    private var doing: Doing = Doing.GONE
    private var clip: Int = R.raw.gallito_avatar_idle_loop
    private var repeat: Boolean = true
    private var startedAt: Long = 0L
    private var onEnd: ((Long) -> Unit)? = null
    private var loopsDone: Long = 0L

    // The mood as he plays it now (null before the first), and what the director said while the idle loop played,
    // waiting for the loop to come to its next rest pose (its start or its middle).
    private var mood: GallitoMood? = null
    private var waitingNext: Next? = null

    // Whether the perch show that plays has its own eye moves (all do: no random blink meanwhile).
    private var showPlaying: Boolean = false

    // Whether he has asked for his steady clips (every mood's, the hint's, the hop's and the wake's) to be read.
    private var readAheadAsked: Boolean = false

    // Which place he stands on (PerchSpot.placeNumber), when his last perch went (0: never), and whether the last
    // frame was animated.
    private var placeNumber: Int = -1
    private var goneAt: Long = 0L
    private var lastAnimated: Boolean = true

    // His feet and his size now (canvas pixels), and how far a stroll has taken him from his perch.
    private var feetX: Float = 0f
    private var feetY: Float = 0f
    private var sizePx: Float = 0f
    private var strollOffset: Float = 0f

    // The hop: where it starts and how big he is there, the frame of the hop clip it is played from, and the frame
    // from which a mood other than calm may begin (a hop onto a new card, or the quicker hop of a new step).
    private var hopFromX: Float = 0f
    private var hopFromY: Float = 0f
    private var hopFromSize: Float = 0f
    private var hopFromFrame: Double = HOP_FROM
    // Whether the hop starts below the line of the place he hops onto (from beside a key in the card up to his perch
    // on its top edge): he then rises from where he stands, and is not lifted onto that line at once.
    private var hopFromBelow: Boolean = false
    private var hopMoodFrame: Double = HOP_SETTLED

    // Where he would stand on the key he peeks from behind (feet x, feet y, size), asked of the peek when a new card
    // rises over that key.
    private val onKey: FloatArray = FloatArray(3)

    /**
     * Whether the page gives him parts to hold now (Settings' Look: GallitoHolds), told by the page at every frame.
     * Calm on his perch, he then holds them on his open wings.
     */
    var holdsParts: Boolean = false

    /** Where the parts he holds rest now, worked out at every drawing (none while he holds nothing). */
    val trays: TrayPlaces = TrayPlaces()

    // The stroll: which way he goes (1: right, -1: left), how many loops each way, how many are left this way, and
    // whether he is on the way back; and which way the last look in place of a stroll went.
    private var strollDirection: Int = 1
    private var strollLoops: Int = 0
    private var loopsLeft: Int = 0
    private var strollBack: Boolean = false
    private var lookedLeftLast: Boolean = false

    /**
     * Tells where his perch is now ([spot], canvas pixels), or null when there is none (he is not shown). Gives back
     * nothing; the next frame follows it.
     */
    fun setPerch(spot: PerchSpot?) {
        perch = spot
    }

    /**
     * Tells where the hint key is now ([box], canvas pixels; null when no key is marked), how round its corners are
     * ([radius], pixels), where along it he likes to peek ([along], 0 its left, 1 its right) and which key it is
     * ([number]: a new key, another step's, has a new number). Gives back nothing.
     */
    fun setHintKey(box: RectF?, radius: Float, along: Float, number: Int) {
        hintKey = box
        hintKeyRadius = radius
        hintAlong = along
        hintKeyNumber = number
    }

    /**
     * Tells the size of the page he is drawn over ([width] by [height] canvas pixels, [density] pixels in a dp). Only a
     * page tells it (GallitoPage): there LISTENING brings him close, placed from the page's bottom left. Gives back
     * nothing; the next frame follows it.
     */
    fun setPage(width: Float, height: Float, density: Float) {
        onPage = true
        pageWidth = width
        pageHeight = height
        pageDensity = density
    }

    /** The learner touched the page at [now]: the quiet time starts again, and a sleeping Gallito wakes. */
    fun touched(now: Long) {
        director.touched(now)
        if (doing == Doing.SLEEPING || doing == Doing.DOZING) {
            wake(now)
        }
    }

    /**
     * Moves his life on to [now] (the uptime clock, milliseconds) and draws him on [canvas], whose pixels are the ones
     * the perch and the key were given in. [animated] is false when the phone's animations are removed: he is still.
     * Gives back nothing.
     */
    fun draw(canvas: Canvas, now: Long, animated: Boolean) {
        val frame = tick(now, animated)
        if (frame == null) {
            trays.amount = 0f
            return
        }
        // Kept: a close-up that starts soon leaves from here.
        lastDrawn = frame
        lastDrawnAt = now
        // Close up, the close-up draws him: the page dimmed a little behind him, then him tilted.
        if (doing == Doing.CLOSE_UP) {
            trays.amount = 0f
            closeUp.draw(canvas, frame, now, animated)
            return
        }
        // Where the parts he holds rest now (the page draws them over him, on his wings).
        findTrays(painter, frame, pageDensity, trays)
        // Behind an outline (a key, or what he stands on) his parts inside it are not drawn, except his parts in front.
        painter.draw(
            canvas, frame.clip, frame.frame, frame.feetX, frame.feetY, frame.sizePx, frame.behind, frame.front, now,
            animated,
        )
    }

    // Moves his life on to [now]; gives back what to draw, or null when he is not shown.
    private fun tick(now: Long, animated: Boolean): DrawnFrame? {
        // The first time: his steady clips are read in the background, the wanted mood's first.
        if (!readAheadAsked) {
            readAheadAsked = true
            readSteadyClips()
        }
        val perchSpot = perch
        // No perch: he is not shown. Where he was is kept, for a hop to the next perch, and so is a peek that runs: when
        // the next perch comes soon, he goes home to it from behind the key (arrive).
        if (perchSpot == null) {
            if (doing != Doing.GONE) {
                // A close-up ends here; he comes to the next perch from where it had taken him.
                closeUp.cancel()
                doing = Doing.GONE
                goneAt = now
            }
            return null
        }
        // Where he stands now: his perch, or beside the hint key during a hint at a key he cannot peek from behind.
        val spot = placeNow(perchSpot)
        // Not shown yet: he appears once the clips of the wanted mood are read (a moment, when the app starts).
        if (doing == Doing.GONE && !moodReady(wantedMood)) {
            return null
        }
        // A first perch, or a new place: he is put there (or hops there).
        if (doing == Doing.GONE || spot.placeNumber != placeNumber) {
            arrive(spot, now, animated)
        }
        // The animations came back on: his mood starts again from its beginning (a still close-up goes on close, live).
        if (animated && !lastAnimated) {
            peek.cancel()
            if (doing == Doing.CLOSE_UP) {
                closeUp.goLive(now)
            } else {
                doing = Doing.PERCHED
                beginMood(now, animated)
            }
        }
        lastAnimated = animated
        // His face: the heavy lids let go when he is no longer drowsy. While he dozes, sleeps or wakes, and during a
        // perch show, the clips move his eyes themselves: no random blink comes.
        if (painter.expression == SLEEPY_FACE && !director.drowsy(now)) {
            painter.releaseExpression(now)
        }
        if (doing == Doing.DOZING || doing == Doing.SLEEPING || doing == Doing.WAKING || showPlaying) {
            painter.quietFace(now, MOVE_QUIET_MS)
        }
        // The mood asked for changed: he follows it, once its clips are read (until then he stays in the mood he
        // shows).
        if (wantedMood != mood && moodReady(wantedMood)) {
            moodChanged(wantedMood, now, animated)
        }
        // With the animations removed he stands still on his perch, or peeks still over the key, or, listening on a
        // page, listens still in the close framing (a close-up that was not still ends: he is on his perch at once).
        if (!animated) {
            if (mood == GallitoMood.LISTENING && onPage) {
                return stillCloseUp(spot, now)
            }
            if (doing == Doing.CLOSE_UP) {
                closeUp.cancel()
                doing = Doing.PERCHED
            }
            return stillFrame(spot, now)
        }
        // The close-up leads him while it runs, to the close framing and back to his perch where it is now; then his
        // mood begins there (LISTENING again: he leaves again at once).
        if (doing == Doing.CLOSE_UP) {
            val closeFrame = closeUpFrame(spot, now)
            if (closeFrame != null) {
                return closeFrame
            }
            doing = Doing.PERCHED
            beginMood(now, animated)
            if (doing == Doing.CLOSE_UP) {
                val againFrame = closeUpFrame(spot, now)
                if (againFrame != null) {
                    return againFrame
                }
            }
        }
        // The flight to the place beside a key, or back from it, leads him while it runs, following that place where it
        // is now (his feet and size are kept, so a close-up or a hop starts from where he is); once he has landed, his
        // mood begins there.
        if (doing == Doing.FLIGHT) {
            flight.targetMoved(spot)
            // The key he flies back from has left the page (no key is marked now, or another one: a new step's): he
            // hurries out of sight, before the words that may come where he stood show.
            val keyStays = hintKey != null && besideKeyNumber(hintKeyNumber) == flight.fromPlaceNumber
            if (!keyStays) {
                flight.keyLeft(now)
            }
            val flightFrame = flight.frame(now)
            if (flightFrame != null) {
                feetX = flightFrame.feetX
                feetY = flightFrame.feetY
                sizePx = flightFrame.sizePx
                return flightFrame
            }
            readPerch(spot)
            beginMood(now, animated)
        }
        // The hint's peek leads him while it runs, following his perch and the key where they are now; then he is back
        // in his mood.
        if (doing == Doing.HINT) {
            peek.perchMoved(spot)
            peek.keyMoved(hintKey, hintKeyNumber, now)
            val peekFrame = peek.frame(now)
            if (peekFrame != null) {
                return peekFrame
            }
            doing = Doing.PERCHED
            if (peek.endedForJoy && mood == GallitoMood.JOY) {
                // He came home into a joy: it goes on from its jump (the way home was its start).
                showPlaying = false
                playLoop(GallitoMood.JOY, now)
            } else {
                beginMood(now, animated)
            }
            // Still in the HINT mood (the key had left and is back): the next peek begins at once.
            if (doing == Doing.HINT) {
                val nextPeekFrame = peek.frame(now)
                if (nextPeekFrame != null) {
                    return nextPeekFrame
                }
            }
        }
        // A hint that could not peek before (no key yet) peeks as soon as it can.
        if (mood == GallitoMood.HINT && doing == Doing.PERCHED && startPeek(now, false)) {
            val peekFrame = peek.frame(now)
            if (peekFrame != null) {
                return peekFrame
            }
        }
        // A hop: once he has landed and stands in his own shape again (hopMoodFrame: HOP_SETTLED, GALLITO_HOP_MS after
        // the hop began, or sooner on a new step's quick hop), a mood other than calm, or the parts he is given to
        // hold, begin at once, without the hop's last wobbles (the engine blends the cut), so the page's mood shows as
        // he lands. Calm, he wobbles to the hop's end.
        val wantsMoreThanCalm = (mood != null && mood != GallitoMood.IDLE) || holdingWanted()
        if (doing == Doing.HOP && wantsMoreThanCalm && framesSince(now) >= hopMoodFrame) {
            beginMood(now, animated)
        }
        // Parts to hold came while he stands calm on his perch (or does a small idle there): he holds them now. They
        // went while he holds them: his wings come down, then he is calm again.
        followHeldParts(now, animated)
        // The clip that plays once ends: what comes next happens.
        if (endClipWhenDone(now)) {
            return placedFrame(spot, now)
        }
        // In the idle loop he asks the director what comes next; its answer starts when the loop comes to one of its
        // two rest poses: its start (each round) and its middle (IDLE_LOOP_MIDDLE_REST).
        if (doing == Doing.PERCHED && repeat && clip == R.raw.gallito_avatar_idle_loop) {
            // The last half minute before he dozes off, his lids grow heavy (until a touch or a new mood).
            if (director.drowsy(now) && painter.expression == null) {
                painter.playExpression(SLEEPY_FACE, now, true)
            }
            askDirector(now)
            // How many rest poses have passed: two for each whole round, and one more past the middle of this one.
            val framesPlayed: Double = framesSince(now)
            val loopFrames: Double = painter.frames(clip)
            val rounds: Long = (framesPlayed / loopFrames).toLong()
            var restsPassed: Long = rounds * 2
            if (framesPlayed - rounds * loopFrames >= IDLE_LOOP_MIDDLE_REST) {
                restsPassed = restsPassed + 1
            }
            if (restsPassed > loopsDone) {
                loopsDone = restsPassed
                // What the director said starts now, at a rest pose of the loop, when its clips are read; else it
                // waits for the next rest pose.
                val waiting = waitingNext
                if (waiting != null && painter.isReady(clipsOfNext(waiting))) {
                    waitingNext = null
                    act(waiting, now)
                }
            }
        }
        return placedFrame(spot, now)
    }

    // He comes to the perch [spot] at [now]: on a first perch, after a long time away or without animations he is
    // there at once; from another perch he hops; from a hint (he peeks from behind a key, far from his old perch) he
    // hurries home to the new perch from behind the key (PeekMove), so he never jumps from the key to it; from beside
    // the record key, when the learner starts speaking, he takes off for his close-up from there.
    private fun arrive(spot: PerchSpot, now: Long, animated: Boolean) {
        val wasShown = doing != Doing.GONE || (goneAt != 0L && now - goneAt <= HOP_AFTER_GONE_MS)
        // Whether he stood beside a round key for a hint, or flew there (BesideKey.kt gives such a place a number
        // below zero), and the place he leaves.
        val wasBesideKey = doing != Doing.GONE && placeNumber < 0
        val leftPlace = placeNumber
        placeNumber = spot.placeNumber
        // Close up he stays close, or goes on home: the close-up reads his perch at every frame, so he goes home to
        // the new one.
        if (doing == Doing.CLOSE_UP && animated) {
            return
        }
        // He stood beside the record key and the learner tapped it: the close-up starts from right there, at once,
        // with no hop home first (the old app's close-up came about 0.8 seconds after the tap), and he leaves out past
        // the window's right edge, not up across the card's words. The close-up brings him home to his perch when the
        // learner stops.
        val listensNow = onPage && wantedMood == GallitoMood.LISTENING && moodReady(wantedMood)
        if (wasBesideKey && listensNow && animated) {
            mood = wantedMood
            startCloseUp(now, animated, true)
            return
        }
        // The face lets go: an expression of the last place does not carry over.
        painter.stopExpression(now)
        // The wanted mood, when its clips are read (else he keeps his mood, and the new one follows when they are).
        if (moodReady(wantedMood)) {
            mood = wantedMood
        }
        waitingNext = null
        strollOffset = 0f
        showPlaying = false
        // From a hint: he ducks behind the key and comes up behind the new perch, quickly; the mood begins when he is
        // there (see tick), at once as he lands when it is more than calm (no last bounce: a working page shows him
        // thinking soon). A peek that had only just started ends at once, and he hops as from his old perch. When a new
        // page's card rises from below over the key he shows over (Today to a task, or to Settings), he steps up onto
        // the key instead and hops from there onto the card's edge, small at first and riding it up as it rises (as
        // in the old app), so he never vanishes behind the new card.
        if (animated && wasShown && peek.running) {
            if (peek.standOnKeyFor(spot, onKey)) {
                feetX = onKey[0]
                feetY = onKey[1]
                sizePx = onKey[2]
            } else {
                val moreThanCalm = wantedMood != GallitoMood.IDLE && wantedMood != GallitoMood.HINT
                peek.newPerch(spot, now, moreThanCalm)
                if (peek.running) {
                    doing = Doing.HINT
                    readPerch(spot)
                    return
                }
            }
        }
        peek.cancel()
        closeUp.cancel()
        // To the place beside a key, or back from it: he flies around the page's words (up and out, in from the side;
        // out past the side, down from above), never across them. A new aim while he flies goes to the flight.
        val toKey = spot.placeNumber < 0
        val flightReady = painter.isReady(SIDE_FLIGHT_CLIPS)
        if (animated && doing == Doing.FLIGHT && flight.running) {
            flight.newAim(now, spot, toKey)
            if (!flight.running) {
                // He was still taking off from this very place: he stays on it, in his mood.
                readPerch(spot)
                beginMood(now, animated)
            }
            return
        }
        if (animated && wasShown && sizePx > 0f && flightReady && (toKey || wasBesideKey)) {
            flight.start(now, feetX, feetY, sizePx, leftPlace, spot, toKey, pageWidth)
            doing = Doing.FLIGHT
            showPlaying = false
            return
        }
        flight.cancel()
        val hopReady = painter.isReady(intArrayOf(R.raw.gallito_stage_hop))
        if (!animated || !wasShown || sizePx <= 0f || !hopReady) {
            readPerch(spot)
            beginMood(now, animated)
            return
        }
        // A working page (a new step whose perch is where he stands, and whose mood is THINKING): he starts thinking
        // at once, without the step's hop in place (as in the old app).
        val thinksHere = mood == GallitoMood.THINKING && wantedMood == GallitoMood.THINKING && standsOn(spot)
        if (thinksHere) {
            readPerch(spot)
            beginMood(now, animated)
            return
        }
        // A hop from where he is to the new perch. The clip starts at HOP_FROM: it is played as if it had started
        // that many frames ago. A new perch on the same edge (a new step of the same card) gets the quicker hop.
        hopFromFrame = HOP_FROM
        hopMoodFrame = HOP_SETTLED
        if (onSameEdge(spot)) {
            hopFromFrame = STEP_HOP_FROM
            hopMoodFrame = STEP_HOP_MOOD_FROM
        }
        hopFromX = feetX
        hopFromY = feetY
        hopFromSize = sizePx
        hopFromBelow = feetY > spot.feetY + SAME_EDGE_SIZES * sizePx
        doing = Doing.HOP
        val hop = R.raw.gallito_stage_hop
        val skippedMs = (hopFromFrame * 1000.0 / painter.frameRate(hop)).toLong()
        play(hop, false, now - skippedMs, { endedAt -> beginMood(endedAt, true) })
    }

    // Takes the new perch [spot]; gives back true when it is on the same edge as the place he stands on now (its feet
    // line and his size there the same, within SAME_EDGE_SIZES): a new step of the same card.
    private fun onSameEdge(spot: PerchSpot): Boolean {
        if (sizePx <= 0f) {
            return false
        }
        val lineGap = Math.abs(spot.feetY - feetY)
        val sizeGap = Math.abs(spot.sizePx - sizePx)
        return lineGap <= SAME_EDGE_SIZES * sizePx && sizeGap <= SAME_EDGE_SIZES * sizePx
    }

    // Takes the new perch [spot]; gives back true when he stands there already: on the same edge (onSameEdge), with
    // his feet where its feet go (within SAME_EDGE_SIZES of his size).
    private fun standsOn(spot: PerchSpot): Boolean {
        if (!onSameEdge(spot)) {
            return false
        }
        val alongGap = Math.abs(spot.feetX - feetX)
        return alongGap <= SAME_EDGE_SIZES * sizePx
    }

    // The mood asked for changed to [next] at [now]: listening on a page he comes close at once, and from close he
    // springs back to his perch first; a sleeping Gallito wakes first; on the way back to calm the mood that leaves
    // plays its end part first, when it has one; a hint flies off to its key; then the new mood begins.
    private fun moodChanged(next: GallitoMood, now: Long, animated: Boolean) {
        val previous = mood
        mood = next
        // A new mood counts as the learner doing something: the quiet time starts again.
        director.touched(now)
        // The curious look of a hint on the perch lets go.
        if (previous == GallitoMood.HINT && painter.expression == CURIOUS_FACE) {
            painter.stopExpression(now)
        }
        // The learner speaks on a page: he comes close at once, from whatever he did (a close-up that was to go home
        // stays close, when it can).
        if (next == GallitoMood.LISTENING && onPage) {
            if (doing == Doing.CLOSE_UP && animated) {
                closeUp.comeBack(now)
                return
            }
            startCloseUp(now, animated, false)
            return
        }
        // He was close: he springs back to his perch first, and the new mood begins there (at once with the
        // animations removed).
        if (doing == Doing.CLOSE_UP) {
            if (!animated) {
                closeUp.cancel()
                beginMood(now, animated)
                return
            }
            closeUp.goHome(now)
            return
        }
        // A peek out goes home first (ducking behind the key); the new mood begins when he is back. A joy is the
        // learner's tap on the key he showed: he goes home in a hurry and is glad as he lands, so the page sees all of
        // his joy before it moves on.
        if (doing == Doing.HINT) {
            if (!animated) {
                peek.cancel()
                doing = Doing.PERCHED
                beginMood(now, animated)
                return
            }
            if (next == GallitoMood.JOY) {
                peek.gladHome(now)
                return
            }
            peek.goHome(now)
            return
        }
        // The hop, the flight and the waking end in the mood shown then (a hop or a flight, once he has landed: see
        // tick).
        if (doing == Doing.HOP || doing == Doing.FLIGHT || doing == Doing.WAKING) {
            return
        }
        if (doing == Doing.SLEEPING || doing == Doing.DOZING) {
            wake(now)
            return
        }
        // Back on the perch at once from a stroll: the page wants him.
        if (doing == Doing.STROLL) {
            strollOffset = 0f
        }
        waitingNext = null
        // A hint flies off at once, from whatever he did.
        if (next == GallitoMood.HINT) {
            doing = Doing.PERCHED
            showPlaying = false
            beginMood(now, animated)
            return
        }
        // The mood that leaves plays its end part first only on the way back to calm, a mood with no start part of
        // its own. A mood with a start part begins at once, from the pose he has: the engine blends the cut in about a
        // tenth of a second (ClipBlend), so a new line never waits for the last mood's end (the thinking one alone
        // lasts 1.5 seconds).
        var leaving: Int? = null
        val nextStart: Int? = clipsOf(next).start
        if (previous != null && doing == Doing.PERCHED && nextStart == null) {
            leaving = clipsOf(previous).end
        }
        if (leaving != null && animated) {
            play(leaving, false, now, { endedAt -> beginMood(endedAt, true) })
            return
        }
        beginMood(now, animated)
    }

    // The mood shown begins at [now]: its start part once (when it has one), then its loop. For a hint he flies off
    // to the key when he can, and stays on his perch with a curious look when he cannot. Listening on a page, he comes
    // close (CloseUpMove).
    private fun beginMood(now: Long, animated: Boolean) {
        doing = Doing.PERCHED
        showPlaying = false
        var shown = mood
        if (shown == null) {
            shown = GallitoMood.IDLE
        }
        // Listening on a page: the close-up, from where he is now.
        if (shown == GallitoMood.LISTENING && onPage) {
            startCloseUp(now, animated, false)
            return
        }
        if (shown == GallitoMood.HINT) {
            if (startPeek(now, !animated)) {
                return
            }
            if (painter.expression != CURIOUS_FACE) {
                painter.playExpression(CURIOUS_FACE, now, true)
            }
        }
        // Calm with parts to hold: his wings come up with them, and he holds them (ShowcaseHold.kt).
        if (shown == GallitoMood.IDLE && holdingWanted()) {
            if (animated) {
                play(LOOK_SHOW, false, now, { endedAt -> holdLoop(endedAt) })
                return
            }
            holdLoop(now)
            return
        }
        val clips = clipsOf(shown)
        val start = clips.start
        if (start != null && animated) {
            // The start part from its startFrom frame: played as if it had started that many frames ago.
            val skippedMs = (clips.startFrom * 1000.0 / painter.frameRate(start)).toLong()
            play(start, false, now - skippedMs, { endedAt -> playLoop(shown, endedAt) })
            return
        }
        playLoop(shown, now)
    }

    // He holds the parts at [now], again and again, while he is calm on his perch with them (a new mood, a hop or the
    // parts leaving end it).
    private fun holdLoop(now: Long) {
        if (doing != Doing.PERCHED || mood != GallitoMood.IDLE) {
            return
        }
        play(LOOK_HOLD, true, now, null)
    }

    // Takes nothing; gives back true when the page gives him parts to hold and their clips are read, so holding never
    // waits for a file (the first time the parts come, the clips are asked for, and he holds them once they are read).
    private fun holdingWanted(): Boolean {
        if (!holdsParts) {
            return false
        }
        if (!painter.isReady(LOOK_CLIPS)) {
            painter.readAhead(LOOK_CLIPS, true)
            return false
        }
        return true
    }

    // Follows the parts he is given at [now]: when they come while he is calm on his perch or does a small idle there,
    // he holds them at once; when they go while his wings hold them (or come up with them), his wings come down, then
    // he is calm again. The hop and the other moves take the parts' coming into account when they end (beginMood).
    private fun followHeldParts(now: Long, animated: Boolean) {
        val holding = clip == LOOK_SHOW || clip == LOOK_HOLD
        if (holding && !holdsParts && doing == Doing.PERCHED) {
            if (animated) {
                play(LOOK_HIDE, false, now, { endedAt -> beginMood(endedAt, true) })
                return
            }
            beginMood(now, animated)
            return
        }
        val calmHere = doing == Doing.PERCHED || doing == Doing.SMALL
        if (!holding && clip != LOOK_HIDE && calmHere && mood == GallitoMood.IDLE && holdingWanted()) {
            // A small idle or a perch show gives way to the parts at once.
            painter.stopExpression(now)
            waitingNext = null
            beginMood(now, animated)
        }
    }

    // The loop part of [shown] from [now] (from its loopFrom frame: played as if it had started that many frames ago);
    // a one-shot plays once, then the loop of its follow-up mood.
    private fun playLoop(shown: GallitoMood, now: Long) {
        if (mood != shown || doing != Doing.PERCHED) {
            return
        }
        val clips = clipsOf(shown)
        val after = clips.then
        if (clips.oneShot && after != null) {
            play(clips.loop, false, now, { endedAt -> play(clipsOf(after).loop, true, endedAt, null) })
            return
        }
        val skippedMs = (clips.loopFrom * 1000.0 / painter.frameRate(clips.loop)).toLong()
        play(clips.loop, true, now - skippedMs, null)
    }

    // The hint's peek starts at [now] when a key is marked and he fits behind it ([still]: shown still, no flight).
    // Gives back true when it started.
    private fun startPeek(now: Long, still: Boolean): Boolean {
        val spot = perch
        val key = hintKey
        if (spot == null || key == null || !painter.isReady(HINT_CLIPS)) {
            return false
        }
        val place = peek.placeFor(spot, key, hintKeyRadius, hintAlong)
        if (place == null) {
            return false
        }
        // The curious look of the perch lets go: he is off to the key.
        if (painter.expression == CURIOUS_FACE) {
            painter.stopExpression(now)
        }
        readPerch(spot)
        peek.start(now, spot, key, hintKeyRadius, hintKeyNumber, place, still)
        doing = Doing.HINT
        return true
    }

    // The close-up starts at [now] for the learner speaking (shown still when not [animated]). Whatever he did stops,
    // and his face lets go of its expression. He leaves from where he was drawn a moment ago (behind a key in a hint,
    // or a stroll's way along his edge), else from his perch; [sideways] when that is beside a key (he leaves out past
    // the window's right edge, not up across the page's words).
    private fun startCloseUp(now: Long, animated: Boolean, sideways: Boolean) {
        peek.cancel()
        flight.cancel()
        painter.stopExpression(now)
        showPlaying = false
        waitingNext = null
        strollOffset = 0f
        // His own clip waits: nothing it was to do when it ended happens now.
        onEnd = null
        var from = DrawnFrame(clip, 0.0, feetX, feetY, sizePx)
        val last = lastDrawn
        if (last != null && now - lastDrawnAt <= RECENT_DRAWING_MS) {
            from = last
        }
        doing = Doing.CLOSE_UP
        closeUp.start(now, from, !animated, sideways)
    }

    // The close-up's frame at [now], on its way home to the perch [spot]; null once he is back on it. His feet and
    // size are kept, so a hop to another page's perch starts from where he is.
    private fun closeUpFrame(spot: PerchSpot, now: Long): DrawnFrame? {
        val closeFrame = closeUp.frame(now, spot, pageWidth, pageHeight, pageDensity)
        if (closeFrame == null) {
            return null
        }
        feetX = closeFrame.feetX
        feetY = closeFrame.feetY
        sizePx = closeFrame.sizePx
        return closeFrame
    }

    // With the animations removed, listening on a page: he is shown still in the close framing (the close-up starts
    // still when it does not hold still yet).
    private fun stillCloseUp(spot: PerchSpot, now: Long): DrawnFrame {
        if (doing != Doing.CLOSE_UP || !closeUp.holdsStill) {
            startCloseUp(now, false, false)
        }
        val closeFrame = closeUpFrame(spot, now)
        if (closeFrame != null) {
            return closeFrame
        }
        // Never reached: a still close-up always has a frame. His still pose on his perch, to be safe.
        closeUp.cancel()
        doing = Doing.PERCHED
        return stillFrame(spot, now)
    }

    // Asks the director what he does next, while he stands calmly in his idle loop; its answer waits for one of the
    // loop's two rest poses (act). He is calm in the IDLE mood, and after a surprise has settled into the idle loop.
    private fun askDirector(now: Long) {
        if (waitingNext != null) {
            return
        }
        val calm = mood == GallitoMood.IDLE || mood == GallitoMood.SURPRISE
        // This Gallito has no idle moves of other kinds (flights, plays): the list of them is empty.
        val next = director.next(now, calm, emptyList(), false)
        if (next !is Next.Stay) {
            waitingNext = next
            // Its clips are read while the idle loop comes to its next rest pose (they are passing clips: only the last
            // few are kept).
            painter.readAhead(clipsOfNext(next), false)
        }
    }

    // Does what the director said, at a rest pose of the idle loop (its start or its middle).
    private fun act(next: Next, now: Long) {
        if (next is Next.Small) {
            small(next.idle, now)
        } else if (next is Next.Show) {
            perchShow(next.show, now)
        } else if (next is Next.Doze) {
            // The doze's own clip closes his eyes: the face lets go.
            painter.stopExpression(now)
            doing = Doing.DOZING
            play(R.raw.gallito_stage_doze_off, false, now, { endedAt ->
                doing = Doing.SLEEPING
                play(R.raw.gallito_stage_sleep, true, endedAt, null)
            })
        }
    }

    // A small idle: a look, a peck or a preen played once, or a stroll; then his mood again.
    private fun small(idle: SmallIdle, now: Long) {
        if (idle == SmallIdle.STROLL) {
            // A stroll needs room along his edge: where there is none he looks around instead, to the side away from
            // the last look.
            if (stroll(now)) {
                return
            }
            var look = SmallIdle.LOOK_LEFT
            if (lookedLeftLast) {
                look = SmallIdle.LOOK_RIGHT
            }
            lookedLeftLast = !lookedLeftLast
            small(look, now)
            return
        }
        doing = Doing.SMALL
        play(clipOfSmall(idle), false, now, { endedAt -> beginMood(endedAt, true) })
    }

    // A perch show played once on his perch; then his mood again. Any expression lets go of his face first (the
    // show's clip moves his eyes itself).
    private fun perchShow(chosen: PerchShow, now: Long) {
        painter.stopExpression(now)
        doing = Doing.SMALL
        if (chosen == PerchShow.PONDER) {
            // Pondering is two clips: the thinking's start part (the thought cloud comes), then its end part (it goes).
            play(R.raw.gallito_loading_thinking_start, false, now, { endedAt ->
                play(R.raw.gallito_loading_thinking_end, false, endedAt, { endedAgain -> beginMood(endedAgain, true) })
            })
        } else {
            play(clipOfShow(chosen), false, now, { endedAt -> beginMood(endedAt, true) })
        }
        showPlaying = true
    }

    // Starts a stroll along his edge at [now], toward the side with more room. Gives back false when there is not
    // room for one walk loop.
    private fun stroll(now: Long): Boolean {
        val spot = perch
        if (spot == null) {
            return false
        }
        val roomLeft = spot.feetX - spot.walkLeft
        val roomRight = spot.walkRight - spot.feetX
        var direction = 1
        var room = roomRight
        if (roomLeft > roomRight) {
            direction = -1
            room = roomLeft
        }
        val loops = minOf(STROLL_LOOPS, (room / loopTravel()).toInt())
        if (loops < 1) {
            return false
        }
        strollDirection = direction
        strollLoops = loops
        strollBack = false
        doing = Doing.STROLL
        turnIn(now)
        return true
    }

    // The stroll's turn into the walk, the way he goes now.
    private fun turnIn(now: Long) {
        var turn = R.raw.gallito_stage_walk_right_in
        if (strollDirection < 0) {
            turn = R.raw.gallito_stage_walk_left_in
        }
        loopsLeft = strollLoops
        play(turn, false, now, { endedAt -> walkLoop(endedAt) })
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
        var walk = R.raw.gallito_stage_walk_right
        if (strollDirection < 0) {
            walk = R.raw.gallito_stage_walk_left
        }
        play(walk, false, now, { endedAt -> walkLoop(endedAt) })
    }

    // The stroll's turn out of the walk; then he walks back, or, back on his perch, stands in his mood again.
    private fun turnOut(now: Long) {
        var turn = R.raw.gallito_stage_walk_right_out
        if (strollDirection < 0) {
            turn = R.raw.gallito_stage_walk_left_out
        }
        play(turn, false, now, { endedAt -> afterTurnOut(endedAt) })
    }

    // After a turn out at [now]: back on his perch he stands in his mood; else he turns and walks back.
    private fun afterTurnOut(now: Long) {
        if (doing != Doing.STROLL) {
            return
        }
        if (strollBack) {
            strollOffset = 0f
            beginMood(now, true)
            return
        }
        strollBack = true
        strollDirection = -strollDirection
        turnIn(now)
    }

    // He wakes with a wave, then shows his mood.
    private fun wake(now: Long) {
        director.wokeUp(now)
        if (painter.expression == SLEEPY_FACE) {
            painter.releaseExpression(now)
        }
        doing = Doing.WAKING
        play(R.raw.gallito_stage_wake, false, now, { endedAt -> beginMood(endedAt, true) })
    }

    // Plays [chosen] from [now], again and again when [again]; [then] runs with the time it ended, when a clip that
    // plays once ends.
    private fun play(chosen: Int, again: Boolean, now: Long, then: ((Long) -> Unit)?) {
        clip = chosen
        repeat = again
        startedAt = now
        loopsDone = 0L
        onEnd = then
    }

    // When the clip that plays once has ended at [now], runs what comes next (with the time it ended, so the next clip
    // starts exactly there). Gives back true when it ended.
    private fun endClipWhenDone(now: Long): Boolean {
        if (repeat) {
            return false
        }
        val length = painter.lengthMs(clip)
        if (now - startedAt < length) {
            return false
        }
        val then = onEnd
        onEnd = null
        if (then != null) {
            then(startedAt + length)
        }
        return true
    }

    // Where he stands at [now] on [spot] and the frame of the clip that plays: on his perch, a stroll's way from it,
    // or on the hop's arc.
    private fun placedFrame(spot: PerchSpot, now: Long): DrawnFrame {
        readPerch(spot)
        // While a walk loop plays he moves at the walk's speed (his feet stay put on the edge).
        val walking = clip == R.raw.gallito_stage_walk_left || clip == R.raw.gallito_stage_walk_right
        if (doing == Doing.STROLL && walking) {
            val speed = WALK_SPEED * bodyCanvasScale(sizePx)
            val walked = (now - startedAt) / 1000f * speed
            val done = (strollLoops - loopsLeft - 1) * loopTravel()
            var offset = strollDirection * (done + walked)
            if (strollBack) {
                offset = -strollDirection * strollLoops * loopTravel() + offset
            }
            strollOffset = offset
        }
        if (doing == Doing.STROLL) {
            feetX = feetX + strollOffset
        }
        if (doing == Doing.HOP) {
            hopPlace(spot, now)
        }
        // The frame of the clip: a repeating clip goes round, a clip that plays once holds its last frame.
        val frames = painter.frames(clip)
        var at = framesSince(now)
        if (repeat) {
            at = at % frames
        } else if (at > frames - 0.001) {
            at = frames - 0.001
        }
        return DrawnFrame(clip, at, feetX, feetY, sizePx)
    }

    // On the hop: still at the start before he leaves the ground, carried from his old perch to the perch [spot] in the
    // air (the clip itself jumps up and down again over his way), then on it. Hopping down onto a lower place (beside a
    // key in the card) he goes along first and drops late; hopping up onto a higher one he rises first and goes along
    // late: so his way passes over the card's edge, never across a header's title on the way along (only his drop to a
    // place beside a key in the card, or his rise from it, passes over what is above that key). His size changes
    // from the hop's first frame: when he grows, until his landing, quickly at first; when he shrinks (Today's big
    // Gallito onto a task card), within SHRINK_FRAMES, before his crouch, so a card rising under him never meets his
    // big body. Hopping from above it, his feet's line never goes below the top edge of the thing he hops onto: a card
    // that rises past them lifts him with it, and he never covers its words (from below it, beside a key in the card,
    // he rises from where he stands instead of being lifted onto that edge at once). Last, at every frame of the hop
    // the clip never takes his comb out of the top of the window (RoomCeiling): where it would, his feet's line goes
    // down just enough, even below that edge (the clip's own jump still lifts all of him over it).
    private fun hopPlace(spot: PerchSpot, now: Long) {
        val at = framesSince(now)
        val toX = feetX
        val toY = feetY
        val toSize = sizePx
        if (at > HOP_LANDING) {
            return
        }
        // His size: how far it has changed (0 to 1), eased out (fast at first); a shrink is over within SHRINK_FRAMES.
        var sizeFrames = HOP_LANDING - hopFromFrame
        if (toSize < hopFromSize) {
            sizeFrames = SHRINK_FRAMES
        }
        var growth = ((at - hopFromFrame) / sizeFrames).toFloat()
        if (growth < 0f) {
            growth = 0f
        }
        if (growth > 1f) {
            growth = 1f
        }
        val grown = 1f - (1f - growth) * (1f - growth)
        sizePx = hopFromSize + (toSize - hopFromSize) * grown
        if (at < HOP_TAKEOFF) {
            // Before he leaves the ground his feet stay where they were.
            feetX = hopFromX
            feetY = hopFromY
        } else {
            // How far through the air he is (0 to 1).
            var progress = ((at - HOP_TAKEOFF) / (HOP_LANDING - HOP_TAKEOFF)).toFloat()
            if (progress > 1f) {
                progress = 1f
            }
            // How far along and how far up or down he has gone, eased: he leaves and lands gently. Down onto a lower
            // place he goes along first (fast at first) and drops late (slow at first); up onto a higher place he rises
            // first and goes along late. On the same edge both go together.
            val gentle = progress * progress * (3f - 2f * progress)
            val early = 1f - (1f - progress) * (1f - progress)
            val late = progress * progress
            var along = gentle
            var upOrDown = gentle
            val sameLine = SAME_EDGE_SIZES * sizePx
            if (toY > hopFromY + sameLine) {
                along = early
                upOrDown = late
            } else if (toY < hopFromY - sameLine) {
                along = late
                upOrDown = early
            }
            feetX = hopFromX + (toX - hopFromX) * along
            feetY = hopFromY + (toY - hopFromY) * upOrDown
            // His feet stay low enough for all of him to stand in his room (he is about STANDING_HEIGHT disc diameters
            // tall).
            val highestFeet = spot.roomTop + STANDING_HEIGHT * sizePx
            if (feetY < highestFeet) {
                feetY = highestFeet
            }
        }
        // Never below the top edge of the thing he hops onto: a card rising under him carries him up with it. Not when
        // the hop started below that edge (beside a key in the card): there this would lift him onto his perch's line
        // at once, before he even leaves the ground (and a close-up that starts then would leave from there).
        if (!hopFromBelow && feetY > toY) {
            feetY = toY
        }
        // At every frame of the hop (its crouch and its spring before he leaves the ground too, when he may already
        // have grown and the clip stretches him tall), the clip never takes his comb out of the top of the window:
        // this comes last, so a high perch (Today's big Gallito) cannot hold his feet up where his comb would be cut.
        feetY = ceiling.feetUnderCeiling(R.raw.gallito_stage_hop, at, feetY, sizePx, spot.roomTop)
    }

    // The still pose with the animations removed: a still peek over the key in a hint, else the mood's loop (a
    // one-shot's follow-up mood) at its first frame, on his perch.
    private fun stillFrame(spot: PerchSpot, now: Long): DrawnFrame {
        // Whatever moved stops (a flight too): he is back on his perch.
        if (doing != Doing.HINT && doing != Doing.PERCHED) {
            flight.cancel()
            doing = Doing.PERCHED
            strollOffset = 0f
            showPlaying = false
        }
        // A hint peeks still over its key while it can; a still peek that can no longer be shown ends.
        if (mood == GallitoMood.HINT && !peek.running) {
            startPeek(now, true)
        }
        if (doing == Doing.HINT) {
            peek.keyMoved(hintKey, hintKeyNumber, now)
            val peekFrame = peek.frame(now)
            if (peekFrame != null && peek.holdsStill) {
                return peekFrame
            }
            peek.cancel()
            doing = Doing.PERCHED
        }
        readPerch(spot)
        var still = mood
        if (still == null) {
            still = GallitoMood.IDLE
        }
        val clips = clipsOf(still)
        var stillClip = clips.loop
        val after = clips.then
        if (clips.oneShot && after != null) {
            stillClip = clipsOf(after).loop
        }
        // Calm with parts to hold, he holds them still.
        if (still == GallitoMood.IDLE && holdingWanted()) {
            stillClip = LOOK_HOLD
        }
        clip = stillClip
        return DrawnFrame(stillClip, 0.0, feetX, feetY, sizePx)
    }

    // Where he stands now, from his perch [perchSpot]: while the page asks for a hint at a key he cannot peek from
    // behind (a round or small key), the place beside that key (BesideKey.kt), a place of its own, so he flies there
    // and back (SideFlight); else his perch.
    private fun placeNow(perchSpot: PerchSpot): PerchSpot {
        val key = hintKey
        if (wantedMood != GallitoMood.HINT || key == null) {
            return perchSpot
        }
        if (peek.placeFor(perchSpot, key, hintKeyRadius, hintAlong) != null) {
            return perchSpot
        }
        return besideKey(perchSpot, key, hintKeyNumber)
    }

    // His feet and size from the perch [spot].
    private fun readPerch(spot: PerchSpot) {
        feetX = spot.feetX
        feetY = spot.feetY
        sizePx = spot.sizePx
    }

    // Asks for his steady clips to be read in the background: first the wanted mood's, then every other mood's, the
    // hint's, the flight's to a key, the close-up's, the hop's and the wake's (a sleeping Gallito wakes when the mood
    // changes).
    private fun readSteadyClips() {
        painter.readAhead(clipsToPlay(wantedMood), true)
        for (each in GallitoMood.entries) {
            painter.readAhead(clipsToPlay(each), true)
        }
        painter.readAhead(HINT_CLIPS, true)
        painter.readAhead(SIDE_FLIGHT_CLIPS, true)
        painter.readAhead(CLOSE_UP_CLIPS, true)
        painter.readAhead(intArrayOf(R.raw.gallito_stage_hop, R.raw.gallito_stage_wake), true)
    }

    // True when every clip [shown] may play is read (for a hint, the peek's clips too; for listening on a page, the
    // close-up's), so showing it never waits.
    private fun moodReady(shown: GallitoMood): Boolean {
        if (!painter.isReady(clipsToPlay(shown))) {
            return false
        }
        if (shown == GallitoMood.HINT && !painter.isReady(HINT_CLIPS)) {
            return false
        }
        if (shown == GallitoMood.LISTENING && onPage && !painter.isReady(CLOSE_UP_CLIPS)) {
            return false
        }
        return true
    }

    // The clips that what the director said ([next]) may play: a small idle's (a stroll's turns and walks both ways,
    // and the looks he does where there is no room for one), a perch show's, or the doze's.
    private fun clipsOfNext(next: Next): IntArray {
        if (next is Next.Small) {
            if (next.idle == SmallIdle.STROLL) {
                return intArrayOf(
                    R.raw.gallito_stage_walk_right_in,
                    R.raw.gallito_stage_walk_right,
                    R.raw.gallito_stage_walk_right_out,
                    R.raw.gallito_stage_walk_left_in,
                    R.raw.gallito_stage_walk_left,
                    R.raw.gallito_stage_walk_left_out,
                    R.raw.gallito_stage_look_left,
                    R.raw.gallito_stage_look_right,
                )
            }
            return intArrayOf(clipOfSmall(next.idle))
        }
        if (next is Next.Show) {
            if (next.show == PerchShow.PONDER) {
                return intArrayOf(R.raw.gallito_loading_thinking_start, R.raw.gallito_loading_thinking_end)
            }
            return intArrayOf(clipOfShow(next.show))
        }
        if (next is Next.Doze) {
            return intArrayOf(R.raw.gallito_stage_doze_off, R.raw.gallito_stage_sleep)
        }
        return IntArray(0)
    }

    // How far one walk loop takes him, in canvas pixels.
    private fun loopTravel(): Float {
        val seconds = painter.lengthMs(R.raw.gallito_stage_walk_left) / 1000f
        return WALK_SPEED * seconds * bodyCanvasScale(sizePx)
    }

    // How many frames of the clip that plays have played since it started, at [now].
    private fun framesSince(now: Long): Double {
        return (now - startedAt) * painter.frameRate(clip) / 1000.0
    }

    // The clip (R.raw.gallito_stage_...) that the small idle [idle] plays in place: a look, a peck or a preen. A stroll
    // is never played as one clip (small() starts its turns and walks, listed in clipsOfNext); the peck stands in for
    // it here only so that every idle has an answer.
    private fun clipOfSmall(idle: SmallIdle): Int {
        when (idle) {
            SmallIdle.LOOK_LEFT -> return R.raw.gallito_stage_look_left
            SmallIdle.LOOK_RIGHT -> return R.raw.gallito_stage_look_right
            SmallIdle.PREEN -> return R.raw.gallito_stage_preen
            SmallIdle.PECK -> return R.raw.gallito_stage_peck
            SmallIdle.STROLL -> return R.raw.gallito_stage_peck
        }
    }

    // The clip (R.raw.gallito_idle_... and two of his moods' clips) that the perch show [show] plays. The sneeze plays
    // without its loose feather and the humming without its music notes (their painters stayed with the old app).
    // Pondering plays two clips (perchShow); its first one is given here.
    private fun clipOfShow(show: PerchShow): Int {
        when (show) {
            PerchShow.YAWN -> return R.raw.gallito_idle_yawn
            PerchShow.SHAKE_OFF -> return R.raw.gallito_idle_shake
            PerchShow.ONE_LEG -> return R.raw.gallito_idle_balance
            PerchShow.NOD_OFF -> return R.raw.gallito_idle_nod
            PerchShow.SNEEZE -> return R.raw.gallito_idle_sneeze
            PerchShow.HUM -> return R.raw.gallito_idle_hum
            PerchShow.WOW -> return R.raw.gallito_emotion_mindblown
            PerchShow.PONDER -> return R.raw.gallito_loading_thinking_start
        }
    }
}

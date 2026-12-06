package com.localingo.gallito.player

// GallitoDirector.kt
//
// What this file does: it decides what Gallito does on the living stage while nothing else asks for him: when he does
// one of his small idles (a look to one side, a peck, a preen, a short stroll along his card's top edge), when one of
// his perch shows comes in place of a small idle (a yawn and stretch, a shake, a one-leg balance, nodding off, a
// sneeze, humming, a mind-blown "wow", pondering with a thought cloud), when an idle
// move of another kind may start (a flight, a play on a card, the worm snack: each one has its own file in the app),
// and when he dozes off. It keeps the rules in one place: one thing at a time; a small idle every 2 to 4 seconds
// while the app is calm (nothing being typed, said, heard or worked on, no result being read), each one as likely as
// the others but never the same twice in a row, and a stroll only in the first 7 seconds without a touch (so it ends
// before a hint, which waits at least 20 seconds, and a hint never cuts a stroll short); a perch show at most every
// 12 seconds and only after 3 seconds without a touch, never the same one twice in a row, and late at night every
// other one is the yawn; an
// idle move only after 20 seconds without a touch, at least 2 minutes between two idle moves, and each move's own
// gap; never the same idle move twice in a row when another is ready; a move that may run once a day runs once a
// day; after 3 idle moves with no touch, or 3 minutes with no touch, he dozes off. A touch wakes him and starts the
// count again.
//
// How it fits: GallitoActor asks it at every frame while he stands in his idle loop, tells it of every touch (and of
// every new mood), and does what it says; this module has no idle moves of other kinds, so it never gets Next.Move.
// It is plain Kotlin with no Android in it: the app's old GallitoDirector.kt, with quicker small idles, more perch
// shows and an even pick of the small idles. It is not
// part of the engine: it decides when he does things, not how a clip is drawn, so a new rig keeps it.

import kotlin.random.Random

/** How long the window must have gone without a touch before an idle move may start, in milliseconds. */
internal const val QUIET_FOR_IDLE_MOVE_MS: Long = 20_000L

/** The least time between two idle moves, in milliseconds. */
internal const val IDLE_MOVE_GAP_MS: Long = 120_000L

/** How many idle moves in a row without a touch before he dozes off. */
internal const val IDLE_MOVES_BEFORE_DOZE: Int = 3

/** How long without a touch before he dozes off anyway, in milliseconds. */
internal const val QUIET_FOR_DOZE_MS: Long = 180_000L

/** How long before he dozes off by the quiet time his lids grow heavy, in milliseconds. */
internal const val DROWSY_BEFORE_DOZE_MS: Long = 30_000L

/** The shortest and longest wait between two small idles, in milliseconds (a new wait is drawn each time). */
internal const val SMALL_IDLE_SHORTEST_MS: Long = 2_000L
internal const val SMALL_IDLE_LONGEST_MS: Long = 4_000L

/** The least time between two perch shows, in milliseconds (a perch show comes in place of a small idle). */
internal const val PERCH_SHOW_GAP_MS: Long = 12_000L

/** How long the window must have gone without a touch before a perch show may come, in milliseconds. */
internal const val QUIET_FOR_PERCH_SHOW_MS: Long = 3_000L

/**
 * The longest time the window may have gone without a touch for a stroll to come, in milliseconds. A stroll lasts at
 * most about 7.5 seconds and may wait about 4 seconds for the idle loop's rest pose, so it ends before a hint, which
 * comes after 20 seconds without a touch at the soonest (the app's HINT_FIRST_MS): a hint never cuts a stroll short and
 * snaps him back to his perch.
 */
internal const val STROLL_LATEST_QUIET_MS: Long = 7_000L

/** A day, in milliseconds (for the moves that run once a day). */
private const val DAY_MS: Long = 86_400_000L

/** Gallito's small idles, played on his perch between the idle moves. */
internal enum class SmallIdle {
    LOOK_LEFT,
    LOOK_RIGHT,
    PECK,
    PREEN,
    STROLL,
}

/**
 * Gallito's perch shows: short moves on his perch, each about two to four seconds, that come in place of a small idle
 * now and then. YAWN is the yawn and stretch, SHAKE_OFF the feather shake, ONE_LEG the one-leg balance, NOD_OFF the
 * nodding off and jolting awake, SNEEZE the sneeze, HUM the humming, WOW the mind-blown take, PONDER the thinking's
 * start and end (a thought cloud comes and goes).
 */
internal enum class PerchShow {
    YAWN,
    SHAKE_OFF,
    ONE_LEG,
    NOD_OFF,
    SNEEZE,
    HUM,
    WOW,
    PONDER,
}

/**
 * One idle move the app can start now, as the director sees it: its [name], whether it is [ready] (its own file says
 * so: a free sky, a card to play on ...), the least time between two of it ([gapMs]) and whether it runs at most once
 * a day ([oncePerDay]).
 */
internal class IdleMoveChoice(val name: String, val ready: Boolean, val gapMs: Long, val oncePerDay: Boolean)

/**
 * What Gallito does next on his perch: nothing new yet, a small idle, a perch show, an idle move (by name), or dozing
 * off.
 */
internal sealed class Next {
    /** He goes on as he is. */
    object Stay : Next()

    /** He plays the small idle [idle]. */
    class Small(val idle: SmallIdle) : Next()

    /** He plays the perch show [show]. */
    class Show(val show: PerchShow) : Next()

    /** The idle move named [name] starts. */
    class Move(val name: String) : Next()

    /** He dozes off. */
    object Doze : Next()
}

/**
 * The director of Gallito's idle life. [random] draws the waits and the picks (a test gives a seeded one). Times are
 * the phone's uptime clock, in milliseconds.
 */
internal class GallitoDirector(private val random: Random = Random.Default) {

    // When the window was last touched (0 until the first question: the quiet time counts from then, not from the
    // phone's start).
    private var lastTouch: Long = 0L

    // When the last idle move started, and how many have started since the last touch.
    private var lastIdleMove: Long = Long.MIN_VALUE / 2
    private var movesSinceTouch: Int = 0

    // When each idle move last started, by name, and the name of the last one.
    private val lastRun: MutableMap<String, Long> = HashMap()
    private var lastMove: String? = null

    // When the next small idle is due (0: draw a wait first).
    private var nextSmall: Long = 0L

    // The small idle played last, so the same one does not come twice in a row.
    private var lastSmall: SmallIdle? = null

    // When the last perch show came, and which one it was.
    private var lastShowAt: Long = Long.MIN_VALUE / 2
    private var lastShow: PerchShow? = null

    /** The window was touched at [now]: the quiet time and the count of idle moves start again. */
    fun touched(now: Long) {
        lastTouch = now
        movesSinceTouch = 0
        nextSmall = now + drawWait()
    }

    /**
     * What he does next at [now], standing on his perch. [calm] is true when nothing is being typed, said, heard or
     * worked on and no result or safety note is shown (the screen's facts say so). [moves] are the idle moves the app
     * has, each with whether it is ready. [lateNight] is true late at night (by the phone's clock): every other perch
     * show is then the yawn.
     */
    fun next(now: Long, calm: Boolean, moves: List<IdleMoveChoice>, lateNight: Boolean): Next {
        if (lastTouch == 0L) {
            lastTouch = now
        }
        if (nextSmall == 0L) {
            nextSmall = now + drawWait()
        }
        if (!calm) {
            // Not calm: he only waits; the small idles wait too.
            nextSmall = now + drawWait()
            return Next.Stay
        }
        val quiet = now - lastTouch
        // Dozing: after enough idle moves without a touch, or a long quiet time.
        if (movesSinceTouch >= IDLE_MOVES_BEFORE_DOZE || quiet >= QUIET_FOR_DOZE_MS) {
            return Next.Doze
        }
        // An idle move, when the app has been quiet long enough and the last one is long enough ago.
        if (quiet >= QUIET_FOR_IDLE_MOVE_MS && now - lastIdleMove >= IDLE_MOVE_GAP_MS) {
            val name = pickMove(now, moves)
            if (name != null) {
                return Next.Move(name)
            }
        }
        // A small idle, when its wait is over; now and then a perch show comes in its place.
        if (now >= nextSmall) {
            nextSmall = now + drawWait()
            if (quiet >= QUIET_FOR_PERCH_SHOW_MS && now - lastShowAt >= PERCH_SHOW_GAP_MS) {
                lastShowAt = now
                return Next.Show(pickShow(lateNight))
            }
            return Next.Small(pickSmall(quiet))
        }
        return Next.Stay
    }

    /** The idle move named [name] started at [now]: its time is kept for the gaps and the count. */
    fun moveStarted(name: String, now: Long) {
        lastIdleMove = now
        lastRun[name] = now
        lastMove = name
        movesSinceTouch = movesSinceTouch + 1
    }

    /** He woke up at [now] (a touch or a screen's wish): the count of idle moves starts again. */
    fun wokeUp(now: Long) {
        movesSinceTouch = 0
        lastTouch = now
        nextSmall = now + drawWait()
    }

    /** True in the last half minute before the quiet time sends him to sleep (a touch or a wake starts it again). */
    fun drowsy(now: Long): Boolean {
        if (lastTouch == 0L) {
            return false
        }
        return now - lastTouch >= QUIET_FOR_DOZE_MS - DROWSY_BEFORE_DOZE_MS
    }

    // One of the ready moves whose own gap (and day) is over, drawn at random, but not the last one again when another
    // may start; null when none may start.
    private fun pickMove(now: Long, moves: List<IdleMoveChoice>): String? {
        val allowed: MutableList<String> = ArrayList()
        for (move in moves) {
            if (!move.ready) {
                continue
            }
            val last = lastRun[move.name]
            if (last != null) {
                if (now - last < move.gapMs) {
                    continue
                }
                if (move.oncePerDay && now - last < DAY_MS) {
                    continue
                }
            }
            allowed.add(move.name)
        }
        if (allowed.isEmpty()) {
            return null
        }
        val last = lastMove
        if (last != null && allowed.size > 1) {
            allowed.remove(last)
        }
        return allowed[random.nextInt(allowed.size)]
    }

    // A small idle drawn at random, each one as likely as the others, never the same as the last one; a stroll only
    // when the window has gone [quiet] milliseconds without a touch, at most STROLL_LATEST_QUIET_MS.
    private fun pickSmall(quiet: Long): SmallIdle {
        val allowed: MutableList<SmallIdle> = ArrayList()
        for (idle in SmallIdle.values()) {
            if (idle == lastSmall) {
                continue
            }
            if (idle == SmallIdle.STROLL && quiet > STROLL_LATEST_QUIET_MS) {
                continue
            }
            allowed.add(idle)
        }
        val picked = allowed[random.nextInt(allowed.size)]
        lastSmall = picked
        return picked
    }

    // A perch show drawn at random, never the same as the last one. Late at night ([lateNight]) every other one is the
    // yawn: the yawn when the last one was not, else any of the others.
    private fun pickShow(lateNight: Boolean): PerchShow {
        val previous = lastShow
        if (lateNight && previous != PerchShow.YAWN) {
            lastShow = PerchShow.YAWN
            return PerchShow.YAWN
        }
        val allowed: MutableList<PerchShow> = ArrayList()
        for (show in PerchShow.values()) {
            if (show != previous) {
                allowed.add(show)
            }
        }
        val picked = allowed[random.nextInt(allowed.size)]
        lastShow = picked
        return picked
    }

    // A wait between two small idles, drawn between the shortest and the longest.
    private fun drawWait(): Long {
        val spread = SMALL_IDLE_LONGEST_MS - SMALL_IDLE_SHORTEST_MS
        return SMALL_IDLE_SHORTEST_MS + (random.nextDouble() * spread).toLong()
    }
}

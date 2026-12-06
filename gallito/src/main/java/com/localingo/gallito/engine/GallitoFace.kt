package com.localingo.gallito.engine

// GallitoFace.kt
//
// What this file does: it is Gallito's face layer. Over whatever body clip he plays, it plays
// one expression at a time and blinks at random. An expression or a blink is a face clip (res/raw/gallito_face_*.json,
// written by the pipeline's clips/face.py): it holds only the face channels it moves (the lids, the pupils, the brows,
// the cheeks, the blush, the eyes' holders, the head's tilt) and its fade, face_hold. poseFor() samples the expression,
// mixes it over the body clip's own values of those channels by its fade, closes the eyes by a blink from wherever the
// lids are (so a blink never opens lowered lids first), and gives back the pose the body clip is drawn in: the body
// keeps everything the face does not move. No blink comes while the body clip or the expression has his eyes shut, nor
// while a caller asks for quiet. With "Remove animations" nothing moves: an expression shows its still frame and no
// blink comes.
//
// How it fits: ClipPainter owns one face for each Gallito, starts the expressions GallitoActor asks for (the sleepy
// lids before he dozes, his curious look in a hint) and asks it for the pose at every drawing; it then draws the body
// clip in that pose with RigEvaluator. It reads the files with RigFile.kt and RigPose.kt. It is plain Kotlin with no
// Android in it: the app's old GallitoFace.kt, unchanged but for its package.

import kotlin.random.Random

/** The shortest and longest wait between two random blinks, in milliseconds. */
internal const val BLINK_SHORTEST_MS: Long = 2_200L
internal const val BLINK_LONGEST_MS: Long = 5_500L

/** The shortest and longest wait between two slow blinks (while he listens or is sleepy), in milliseconds. */
internal const val SLOW_BLINK_SHORTEST_MS: Long = 3_800L
internal const val SLOW_BLINK_LONGEST_MS: Long = 6_800L

/** About one random blink in five is a double blink. */
internal const val DOUBLE_BLINK_CHANCE: Double = 0.22

/** How long a stopped expression takes to let go of the face, in milliseconds. */
internal const val FACE_LET_GO_MS: Long = 300L

// The face clips play at the body clips' rate: 60 frames a second.
private const val FRAMES_PER_MS: Double = 0.06

// When a blink cannot come (his eyes are shut, or quiet is asked for), it tries again after this long, in milliseconds.
private const val BLINK_RETRY_MS: Long = 400L

// An eye counts as shut when its closed line or its happy arch shows more than half, or when its upper lid is this far
// down from its rest place (canvas pixels).
private const val SHUT_LID_DROP: Double = 38.0

// How far a blink's upper lid travels from its rest place to shut (canvas pixels: the full-body clips' closed eye).
private const val SHUT_LID_TRAVEL: Double = 102.0

// The channels that say whether his eyes are shut (the left eye stands for both).
private const val CLOSED_CHANNEL: String = "closed_L.o"
private const val ARCH_CHANNEL: String = "arch_L.o"
private const val LID_CHANNEL: String = "lid_L>lid_L_0.p"
private const val LID_ANCHOR_CHANNEL: String = "lid_L>lid_L_0.a"

// The layers of a face clip that are not face channels: its fade, its still frame and the part it repeats.
private const val HOLD_CHANNEL: String = "face_hold.o"
private const val STILL_LAYER: String = "face_still"
private const val LOOP_LAYER: String = "face_loop"

/**
 * One face clip: its [name] ("squint", "blink") and its [file]. [stillFrame] is the frame shown with "Remove
 * animations"; a clip that holds or loops part of itself repeats from [loopFrom] to [loopTo] (both -1 when it does
 * not).
 */
internal class FaceClip(val name: String, val file: RigComp) {
    val stillFrame: Double
    val loopFrom: Double
    val loopTo: Double

    init {
        // The still frame and the repeated part are the positions of two still layers of the file.
        var still = 0.0
        var from = -1.0
        var to = -1.0
        for (layer in file.layers) {
            val position = layer.transform.position
            if (position == null) {
                continue
            }
            if (layer.name == STILL_LAYER) {
                still = position.valueAt(file.inPoint)[0]
            }
            if (layer.name == LOOP_LAYER) {
                val values = position.valueAt(file.inPoint)
                from = values[0]
                to = values[1]
            }
        }
        stillFrame = still
        loopFrom = from
        loopTo = to
    }

    /** True when the clip holds or loops part of itself. */
    val loops: Boolean
        get() {
            return loopFrom >= 0.0 && loopTo > loopFrom
        }
}

/** The three blinks: a quick one, a double one and a slow one. */
internal class FaceBlinks(val quick: FaceClip, val double: FaceClip, val slow: FaceClip)

/** A face clip as it plays: started at [startedAt] (milliseconds); a [held] clip repeats its loop until released. */
private class PlayingFace(val clip: FaceClip, var startedAt: Long, var held: Boolean, val slowBlinks: Boolean) {
    // When it began letting go of the face (stop), and its fade then; -1 while it plays on.
    var letGoAt: Long = -1L
    var letGoFrom: Double = 1.0

    /** The clip's frame at [now], its held part repeated; -1 when the clip has ended. */
    fun frameAt(now: Long): Double {
        var frame = (now - startedAt) * FRAMES_PER_MS
        if (frame < 0.0) {
            frame = 0.0
        }
        if (held && clip.loops && frame > clip.loopTo) {
            val span = clip.loopTo - clip.loopFrom
            frame = clip.loopFrom + (frame - clip.loopFrom) % span
        }
        if (frame > clip.file.frames) {
            return -1.0
        }
        return frame
    }
}

/** The face's pose of one face clip at one moment: its channels and how much of the face it takes (0 to 1). */
private class FacePose(val pose: Pose, val weight: Double)

/**
 * Gallito's face layer: [blinks] are the blink clips; [random] draws the waits and the kind of each blink. Times are
 * the phone's uptime clock, in milliseconds.
 */
internal class GallitoFace(private val blinks: FaceBlinks, private val random: Random = Random.Default) {

    // The expression that plays, and the blink that plays (and its first frame: the eyes open), or null.
    private var expression: PlayingFace? = null
    private var blink: PlayingFace? = null
    private var blinkRest: Pose = Pose()

    // When the next random blink comes (0 until the first drawing), and until when blinks keep quiet.
    private var nextBlinkAt: Long = 0L
    private var quietUntil: Long = 0L

    /** The name of the expression that plays, or null. */
    val playing: String?
        get() {
            val current = expression
            if (current == null) {
                return null
            }
            return current.clip.name
        }

    /**
     * Plays the expression [clip] from [now], in place of the one that plays. A [held] clip repeats its loop (the
     * listening, the sleepy lids) until release(); [slowBlinks]: the random blinks are slow meanwhile.
     */
    fun play(clip: FaceClip, now: Long, held: Boolean, slowBlinks: Boolean) {
        expression = PlayingFace(clip, now, held, slowBlinks)
    }

    /** A held expression stops repeating at [now]: it goes on from where it is to its end, and lets go of the face. */
    fun release(now: Long) {
        val current = expression
        if (current == null || !current.held) {
            return
        }
        val frame = current.frameAt(now)
        current.held = false
        // The clip goes on from the frame it shows now (no jump).
        current.startedAt = now - (frame / FRAMES_PER_MS).toLong()
    }

    /** The expression lets go of the face at once, in FACE_LET_GO_MS from [now] (he dozes off, the screen changed). */
    fun stop(now: Long) {
        val current = expression
        if (current == null || current.letGoAt >= 0L) {
            return
        }
        current.letGoFrom = sampled(current, now, true).weight
        current.letGoAt = now
    }

    /** No random blink comes for [milliseconds] from [now] (an idle move that turns him all the way round). */
    fun quiet(now: Long, milliseconds: Long) {
        val until = now + milliseconds
        if (until > quietUntil) {
            quietUntil = until
        }
    }

    /**
     * The pose to draw the body clip [body] in at its frame [bodyFrame], at [now]: the expression and a blink mixed
     * over the body's own values of the face channels they move. [animated] is false with "Remove animations": the
     * expression's still frame, and no blink. An empty pose when the face does nothing.
     */
    fun poseFor(body: RigComp, bodyFrame: Double, now: Long, animated: Boolean): Pose {
        // The expression at this moment (it is dropped when it has ended or let go of the face).
        var expressionPose: FacePose? = null
        val current = expression
        if (current != null) {
            val sample = sampled(current, now, animated)
            if (sample.weight < 0.0) {
                expression = null
            } else {
                expressionPose = sample
            }
        }
        // A blink, at random times, over any expression.
        var blinkPose: FacePose? = null
        if (animated) {
            startBlinkWhenDue(body, bodyFrame, now, expressionPose)
            val runningBlink = blink
            if (runningBlink != null) {
                val sample = sampled(runningBlink, now, true)
                if (sample.weight < 0.0) {
                    blink = null
                } else {
                    blinkPose = sample
                }
            }
        }
        if (expressionPose == null && blinkPose == null) {
            return Pose()
        }
        // The body's own values of every channel the face moves, then the expression over them, then the blink.
        val channels = LinkedHashSet<String>()
        if (expressionPose != null) {
            channels.addAll(expressionPose.pose.values.keys)
        }
        if (blinkPose != null) {
            channels.addAll(blinkPose.pose.values.keys)
        }
        var result = valuesAt(body, channels, bodyFrame)
        if (expressionPose != null) {
            result = Pose.mix(result, expressionPose.pose, expressionPose.weight)
        }
        if (blinkPose != null) {
            closeEyes(result, blinkPose.pose)
        }
        return result
    }

    // Closes the eyes of [face] as far as the blink [blinkPose] has closed its own: each upper lid moves that share of
    // the way from where it is to shut, the closed line shows when the blink's does, and each eye is flattened as the
    // blink flattens it. A blink over lowered lids (sleepy, a squint) so goes on down from them.
    private fun closeEyes(face: Pose, blinkPose: Pose) {
        for (side in listOf("L", "R")) {
            val lidChannel = "lid_" + side + ">lid_" + side + "_0.p"
            val blinkLid = blinkPose.valueOf(lidChannel)
            val restLid = blinkRest.valueOf(lidChannel)
            if (blinkLid != null && restLid != null) {
                // How far the blink has closed this eye: 0 open, 1 shut.
                var amount = (blinkLid[1] - restLid[1]) / SHUT_LID_TRAVEL
                if (amount < 0.0) {
                    amount = 0.0
                }
                if (amount > 1.0) {
                    amount = 1.0
                }
                var current = face.valueOf(lidChannel)
                if (current == null) {
                    current = restLid
                }
                val shutY = restLid[1] + SHUT_LID_TRAVEL
                face.set(lidChannel, current[0], current[1] + (shutY - current[1]) * amount)
            }
            val closedChannel = "closed_" + side + ".o"
            val blinkClosed = blinkPose.valueOf(closedChannel)
            if (blinkClosed != null) {
                val current = face.valueOf(closedChannel)
                if (current == null || blinkClosed[0] > current[0]) {
                    face.set(closedChannel, blinkClosed[0])
                }
            }
            val eyeChannel = "eye_" + side + ".s"
            val blinkEye = blinkPose.valueOf(eyeChannel)
            if (blinkEye != null) {
                var current = face.valueOf(eyeChannel)
                if (current == null) {
                    current = doubleArrayOf(100.0, 100.0)
                }
                face.set(eyeChannel, current[0] * blinkEye[0] / 100.0, current[1] * blinkEye[1] / 100.0)
            }
        }
    }

    // The face clip [playing] at [now]: its face channels and its fade (its still frame at full fade when not
    // [animated]: it still ends when its time is up, a held one when released). The weight is below 0 when the clip
    // has ended or has let go of the face.
    private fun sampled(playing: PlayingFace, now: Long, animated: Boolean): FacePose {
        var frame = playing.frameAt(now)
        if (frame < 0.0) {
            return FacePose(Pose(), -1.0)
        }
        if (!animated) {
            frame = playing.clip.stillFrame
        }
        val pose = sampleClip(playing.clip.file, frame)
        // The fade is a channel of its own: taken out of the pose.
        var weight = 1.0
        val hold = pose.values.remove(HOLD_CHANNEL)
        if (hold != null && animated) {
            weight = hold[0] / 100.0
        }
        // Letting go: the fade goes down to nothing in FACE_LET_GO_MS.
        if (playing.letGoAt >= 0L) {
            val left = 1.0 - (now - playing.letGoAt).toDouble() / FACE_LET_GO_MS
            if (left <= 0.0) {
                return FacePose(Pose(), -1.0)
            }
            weight = playing.letGoFrom * left
        }
        return FacePose(pose, weight)
    }

    // Starts a random blink when one is due, unless quiet is asked for or his eyes are shut (in the body clip at
    // [bodyFrame] of [body], or in the expression [expressionPose]); then it tries again a little later.
    private fun startBlinkWhenDue(body: RigComp, bodyFrame: Double, now: Long, expressionPose: FacePose?) {
        val current = expression
        var slow = false
        if (current != null) {
            slow = current.slowBlinks
        }
        // The first blink comes after a wait too.
        if (nextBlinkAt == 0L) {
            nextBlinkAt = now + waitFor(slow)
            return
        }
        if (now < nextBlinkAt || blink != null) {
            return
        }
        if (now < quietUntil || eyesShut(body, bodyFrame, expressionPose)) {
            nextBlinkAt = now + BLINK_RETRY_MS
            return
        }
        var clip = blinks.quick
        if (slow) {
            clip = blinks.slow
        } else if (random.nextDouble() < DOUBLE_BLINK_CHANCE) {
            clip = blinks.double
        }
        blink = PlayingFace(clip, now, false, false)
        blinkRest = sampleClip(clip.file, 0.0)
        nextBlinkAt = now + waitFor(slow)
    }

    // A random wait before the next blink, in milliseconds.
    private fun waitFor(slow: Boolean): Long {
        if (slow) {
            return random.nextLong(SLOW_BLINK_SHORTEST_MS, SLOW_BLINK_LONGEST_MS)
        }
        return random.nextLong(BLINK_SHORTEST_MS, BLINK_LONGEST_MS)
    }

    // True when his eyes are shut: the closed line or the arch shows more than half, or the upper lid is far down, in
    // the body clip at [bodyFrame] with the expression mixed over it.
    private fun eyesShut(body: RigComp, bodyFrame: Double, expressionPose: FacePose?): Boolean {
        val channels = listOf(CLOSED_CHANNEL, ARCH_CHANNEL, LID_CHANNEL, LID_ANCHOR_CHANNEL)
        var values = valuesAt(body, channels, bodyFrame)
        if (expressionPose != null) {
            values = Pose.mix(values, expressionPose.pose, expressionPose.weight)
        }
        val closed = values.valueOf(CLOSED_CHANNEL)
        if (closed != null && closed[0] > 50.0) {
            return true
        }
        val arch = values.valueOf(ARCH_CHANNEL)
        if (arch != null && arch[0] > 50.0) {
            return true
        }
        val lid = values.valueOf(LID_CHANNEL)
        val anchor = values.valueOf(LID_ANCHOR_CHANNEL)
        if (lid != null && anchor != null && lid.size > 1 && anchor.size > 1) {
            if (lid[1] - anchor[1] > SHUT_LID_DROP) {
                return true
            }
        }
        return false
    }
}

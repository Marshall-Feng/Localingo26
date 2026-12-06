package com.localingo.gallito.player

// RoomCeiling.kt
//
// What this file does: it keeps Gallito's comb inside his room while the jump of a clip lifts him (his hop to a new
// perch, and the hop up onto his perch after a hint). The clip itself jumps above the line his feet are carried along,
// and stretches him tall as he leaves the ground, so from a high perch (Today's big Gallito, a card's corner) that jump
// would take his head out of the top of the window for a moment (and so would the spring just before he leaves the
// ground, when he has grown on the hop to a bigger perch). So at every frame of the hop it measures the top of
// all he draws in that frame (the engine's ClipPainter.topOf: his comb, stretched or not, or a raised wing) and gives
// back his feet moved down just enough that this top stays CEILING_GAP of his size under the room's top. Where the
// room has space for the whole jump, nothing changes.
//
// It also keeps the top of all he draws under any other line (feetUnderLine): taking off from beside a key, low in a
// card under its words, the takeoff's spring never lifts his comb over where it was as he stood there.
//
// How it fits: GallitoActor's hop asks feetUnderCeiling at every frame of the hop, and PeekMove's hop up at every
// frame while he is in the air; SideFlight and CloseUpMove ask feetUnderLine while he takes off from beside a key.

import com.localingo.gallito.engine.ClipPainter

// How far under the room's top his comb stays at the highest, in his sizes (disc diameters): a little gap, so the comb
// never touches the window's top edge.
private const val CEILING_GAP: Float = 0.08f

/** Keeps his comb under the top of his room during a jump; [painter] measures the clips. */
internal class RoomCeiling(private val painter: ClipPainter) {

    /**
     * Takes the frame [frame] of the jump's clip [clip], his feet's line [feetY], his size [sizePx] and the top of his
     * room [roomTop] (canvas pixels); gives back the feet's y, moved down just enough that the top of all he draws
     * stays under the room's top (the same y when it does already).
     */
    fun feetUnderCeiling(clip: Int, frame: Double, feetY: Float, sizePx: Float, roomTop: Float): Float {
        // It may come up to the room's top, less the gap.
        val highestTop = roomTop + CEILING_GAP * sizePx
        return feetUnderLine(clip, frame, feetY, sizePx, highestTop)
    }

    /**
     * Takes the frame [frame] of [clip], his feet's line [feetY], his size [sizePx] and the highest line the top of
     * all he draws may reach, [highestTop] (canvas pixels); gives back the feet's y, moved down just enough that this
     * top stays at or under that line (the same y when it does already).
     */
    fun feetUnderLine(clip: Int, frame: Double, feetY: Float, sizePx: Float, highestTop: Float): Float {
        // The top of all he draws in this frame, with his feet on this line.
        val drawnTop = painter.topOf(clip, frame, feetY, sizePx)

        if (drawnTop >= highestTop) {
            return feetY
        }
        return feetY + (highestTop - drawnTop)
    }
}

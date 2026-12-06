package com.localingo.gallito.player

// MoodClips.kt
//
// What this file does: it says which clips each of Gallito's moods plays. A mood is a short chain of clips: an optional
// start part (played once), a loop part (played again and again) and an optional end part (played when he goes back
// to calm; a new mood with a start part of its own begins at once instead). A one-shot plays its clip once and then
// settles into the loop of its follow-up mood. The hint is not a
// chain: it is a move (PeekMove), and only when he cannot peek does he stay on his perch, in his idle loop with a
// curious look. The clips are the designers' and the 3D pipeline's, as the app's old GallitoMood.kt chose them (JOY is
// its HAPPY, SURPRISE its SURPRISED, THINKING its THINKING and WORKING).
//
// The clip names are the same for Gallito v2 (each v2 clip replaced the v1 file of its name), so the moods play the
// same parts, redrawn. A v2 mood clip is a large file: clipsToPlay lists every clip a mood may play, so the actor has
// them all read before it shows the mood.
//
// How it fits: GallitoActor asks clipsOf for the mood it shows, and clipsToPlay for the clips to read ahead. A new mood
// is one new line here and one new name in GallitoMood (Gallito.kt); a new rig changes only the clip names.

import com.localingo.gallito.GallitoMood
import com.localingo.gallito.R

// The frame the joy's loop starts at, after its start part: 0.18 seconds before his jump with wings up (frame 47 of
// gallito_emotion_happy_loop, measured on the clip), his wings wound down for it, so even a short joy shows the
// jump (the old app's cheer). The loop's first frames, a happy sway, come round later.
private const val JOY_LOOP_FROM: Double = 36.0

// The frame the thinking's start part starts at: its first frames are a slow lead-in (his wing barely moves), so he is
// seen thinking soon after a working page comes, his thought bubble about 0.2 seconds later and his wing at his chin
// about 0.35 seconds later (as in the old app). Measured on gallito_loading_thinking_start (66 frames).
private const val THINKING_START_FROM: Double = 12.0

/**
 * The clips of one mood: [loop] is its loop part; [start] and [end] its start and end parts, or null; [oneShot] true
 * when the loop plays only once, after which he settles into the loop of the mood [then]. [loopFrom] is the frame the
 * loop starts at the first time (0: its beginning), and [startFrom] the frame the start part starts at.
 */
internal class MoodClips(
    val loop: Int,
    val start: Int?,
    val end: Int?,
    val oneShot: Boolean,
    val then: GallitoMood?,
    val loopFrom: Double = 0.0,
    val startFrom: Double = 0.0,
)

/** Takes a mood; gives back the clips it plays. */
internal fun clipsOf(mood: GallitoMood): MoodClips {
    when (mood) {
        GallitoMood.IDLE -> return MoodClips(R.raw.gallito_avatar_idle_loop, null, null, false, null)
        GallitoMood.THINKING -> return MoodClips(
            R.raw.gallito_loading_thinking_loop,
            R.raw.gallito_loading_thinking_start,
            R.raw.gallito_loading_thinking_end,
            false,
            null,
            startFrom = THINKING_START_FROM,
        )
        GallitoMood.LISTENING -> return MoodClips(
            R.raw.gallito_listen_avatar_loop,
            R.raw.gallito_listen_avatar_start,
            R.raw.gallito_listen_avatar_end,
            false,
            null,
        )
        GallitoMood.TALKING -> return MoodClips(
            R.raw.gallito_avatar_talk_loop,
            R.raw.gallito_avatar_talk_start,
            R.raw.gallito_avatar_talk_end,
            false,
            null,
        )
        GallitoMood.JOY -> return MoodClips(
            R.raw.gallito_emotion_happy_loop,
            R.raw.gallito_emotion_happy_start,
            R.raw.gallito_emotion_happy_end,
            false,
            null,
            JOY_LOOP_FROM,
        )
        GallitoMood.SURPRISE -> return MoodClips(R.raw.gallito_emotion_mindblown, null, null, true, GallitoMood.IDLE)
        // When he cannot peek from behind a key, the hint is his idle loop (the actor adds a curious look).
        GallitoMood.HINT -> return MoodClips(R.raw.gallito_avatar_idle_loop, null, null, false, null)
    }
}

/**
 * Takes a mood; gives back every body clip it may play: its start, loop and end parts and, for a one-shot, the loop of
 * the mood it settles into. (The hint's peek plays more clips: PeekMove's HINT_CLIPS.)
 */
internal fun clipsToPlay(mood: GallitoMood): IntArray {
    val clips = clipsOf(mood)
    val list = ArrayList<Int>()
    val start = clips.start
    if (start != null) {
        list.add(start)
    }
    list.add(clips.loop)
    val end = clips.end
    if (end != null) {
        list.add(end)
    }
    val after = clips.then
    if (after != null) {
        list.add(clipsOf(after).loop)
    }
    return list.toIntArray()
}

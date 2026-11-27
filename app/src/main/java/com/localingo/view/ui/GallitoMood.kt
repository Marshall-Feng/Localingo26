package com.localingo.view.ui

// GallitoMood.kt
//
// What this file does: it lists the moods of Gallito, the mascot. Each mood is a short chain of the designers' files in
// res/raw: an optional start part (played once), a loop part (played again and again) and an optional end part (played
// when the mood changes), as in the Gallito assets of the Figma design. A one-shot plays its file once (after its start
// part, when it has one) and settles into its follow-up mood (then). Several moods share files when the design has one
// look for them. The files of WAVE, TALKING, CONFUSED, CHEER, CELEBRATE (the clap) and JOY_TEARS were made by the
// artist from the designers' own files (same rig, shapes and colors).
//
// How it fits: the moods are the vocabulary of the screens: a presenter gives facts and the screen picks the mood (see
// docs/DESIGN.md, "Gallito"); GallitoView plays it. SAD and CRY are only for Gallito's own trouble, never about what
// the learner chose or did.

import com.localingo.R

/**
 * One mood of Gallito:
 * - [loop]: the raw file of its loop part; [start] and [end]: the files of its start and end parts, when it has them;
 * - [inDisc]: the files draw Gallito in his own disc (the avatar files do; the emotion and loading files are only
 *   Gallito, so the view draws the disc);
 * - [oneShot]: it plays once; [then]: the mood it settles into afterwards.
 */
enum class GallitoMood(
    val loop: Int,
    val start: Int? = null,
    val end: Int? = null,
    val inDisc: Boolean = false,
    val oneShot: Boolean = false,
    val then: GallitoMood? = null,
) {
    IDLE(R.raw.gallito_avatar_idle_loop, inDisc = true),
    HAPPY(R.raw.gallito_emotion_happy_loop, R.raw.gallito_emotion_happy_start, R.raw.gallito_emotion_happy_end),
    CELEBRATE(R.raw.gallito_emotion_clap_loop, R.raw.gallito_emotion_clap_start, R.raw.gallito_emotion_clap_end),
    WAVE(R.raw.gallito_avatar_wave, inDisc = true, oneShot = true, then = IDLE),
    THINKING(
        R.raw.gallito_loading_thinking_loop,
        R.raw.gallito_loading_thinking_start,
        R.raw.gallito_loading_thinking_end,
    ),
    WORKING(
        R.raw.gallito_loading_thinking_loop,
        R.raw.gallito_loading_thinking_start,
        R.raw.gallito_loading_thinking_end,
    ),
    LISTENING(
        R.raw.gallito_listen_avatar_loop,
        R.raw.gallito_listen_avatar_start,
        R.raw.gallito_listen_avatar_end,
        inDisc = true,
    ),
    TALKING(
        R.raw.gallito_avatar_talk_loop,
        R.raw.gallito_avatar_talk_start,
        R.raw.gallito_avatar_talk_end,
        inDisc = true,
    ),
    SAD(R.raw.gallito_emotion_sad_loop_light, R.raw.gallito_emotion_sad_start, R.raw.gallito_emotion_sad_end),
    CRY(R.raw.gallito_emotion_sad_loop_strong, R.raw.gallito_emotion_sad_start, R.raw.gallito_emotion_sad_end),
    SURPRISED(R.raw.gallito_emotion_mindblown, oneShot = true, then = IDLE),
    SLEEPING(R.raw.gallito_avatar_idle_long, inDisc = true),
    CHEER(R.raw.gallito_emotion_cheer_loop, R.raw.gallito_emotion_cheer_start, R.raw.gallito_emotion_cheer_end),
    CONFUSED(
        R.raw.gallito_avatar_confused_loop,
        R.raw.gallito_avatar_confused_start,
        R.raw.gallito_avatar_confused_end,
        inDisc = true,
    ),
    JOY_TEARS(
        R.raw.gallito_emotion_joytears_loop,
        R.raw.gallito_emotion_joytears_start,
        R.raw.gallito_emotion_joytears_end,
    ),

    // The first launch's hello: he drops into the empty disc (the designers' drop-in, which ends on the wave's first
    // pose), waves, then settles into IDLE. WAVE stays the plain wave everywhere else ("Nothing today").
    WELCOME(R.raw.gallito_avatar_wave, R.raw.gallito_avatar_dropin, inDisc = true, oneShot = true, then = IDLE),
}

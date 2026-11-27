package com.localingo.view.ui

// GallitoExpression.kt
//
// What this file does: it lists the expressions of Gallito's face that a screen may ask for: a look that plays once
// over whatever he does (his mood, an idle move), such as a curious look when he asks a question or a wink at a tip.
// Each names its face clip (res/raw/gallito_face_<name>.json, written by gallito3d/clips/face.py). A name written by
// hand could be mistyped and play nothing; an expression from this list always has its clip.
//
// How it fits: the screens pass one to expressOnStage (view/core/GallitoLayer.kt), which asks the stage's Gallito
// (StageGallito) to play it; GallitoFaceFiles reads the clip by its name. The blinks are not here: the face layer
// plays them by itself. Idle moves name their face clips in their own frames (MoveFrame.expression).

/** One expression of Gallito's face, with the name of its face clip ([clipName]). */
enum class GallitoExpression(val clipName: String) {
    // Playful doubt about a word, never about what the learner did or chose.
    SQUINT("squint"),

    // Wide eyes: a surprise, long and short.
    SURPRISE("surprise"),
    SURPRISE_QUICK("surprise_quick"),

    // His happy arches, long and short, and with blush (a big moment).
    HAPPY("happy"),
    HAPPY_QUICK("happy_quick"),
    HAPPY_BLUSH("happy_blush"),

    // A cheeky wink (a tip that nudges).
    WINK("wink"),

    // A double take with his head tilted (he asks a question).
    CURIOUS("curious"),

    // Puffed cheeks, chewing, a big mouthful (the worm snack).
    PUFF("puff"),
    CHEW("chew"),
    MOUTHFUL("mouthful"),
}

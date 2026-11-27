package com.localingo.view.core

// PlayElement.kt
//
// What this file does: it names a part of the screen Gallito may play on: the
// view, which plays it allows (landing on its top edge, leaning over it from behind, digging his head into it) and
// the color of its face, which the little mound has where his head goes in.
//
// How it fits: a Screen lists its own play elements (Screen.playElements); StageFrame adds its card's top edge first;
// StageGallito hands them to the idle moves in StageSpots.elements, and PlayMove plays on them.

import android.view.View

/** The plays Gallito may play on a play element. */
enum class Play {
    // He lands on its top edge and stands there a moment.
    STAND,

    // He leans over its top edge from behind, his wings hanging over its front.
    LEAN,

    // He digs his head into its top edge (a headstand), his feet kicking in the air.
    DIG,
}

/**
 * A part of the screen Gallito may play on: [view], the [plays] it allows, and [surface], the color resource of its
 * face (R.color.*).
 */
class PlayElement(val view: View, val plays: Set<Play>, val surface: Int)

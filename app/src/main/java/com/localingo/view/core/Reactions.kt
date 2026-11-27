package com.localingo.view.core

// Reactions.kt
//
// What this file does: it holds Gallito's reactions to the learner: the wing-five after a
// finished task, the confetti toss for a milestone, taking notes while the learner types, the welcome back, his peek
// from behind a key and the key he lifts in a hint, his answer to a tap on him, and the parts of the app he carries on
// Settings' Look page (ShowcaseMove). Each is a move of the stage
// (GallitoMove) that a screen or a touch asks for; the director never picks them, so they are kept apart from the idle
// moves.
//
// How it fits: StageGallito makes one Reactions and starts its moves when a screen asks (through GallitoLayer) or a tap
// lands on him; the layer draws them like any move.

import android.content.Context
import android.view.View

/** Gallito's reactions, one of each; [context] gives their clips and colors, [layer] is GallitoLayer. */
class Reactions(context: Context, layer: View) {

    /** The wing-five: the celebration of a done page. */
    val five: WingFiveMove = WingFiveMove(context)

    /** The confetti toss: the week's real-use goal reached. */
    val toss: ConfettiMove = ConfettiMove(context)

    /** Taking notes while the learner types. */
    val notes: NotesMove = NotesMove(context)

    /** The welcome when the learner comes back after a while. */
    val welcome: WelcomeMove = WelcomeMove(context)

    /** His answer to taps on him: a giggle, or a dizzy spin. */
    val taps: TapMove = TapMove(context)

    /** The screen's main button, brought to the learner as a hint (the hint's second part). */
    val offer: OfferMove = OfferMove(context, layer)

    /** The hint's first part: he peeks out from behind the key he wants pressed. */
    val peek: PeekMove = PeekMove(context, layer)

    /** On Settings' Look page: he carries two parts of the app on his open wings, in the theme that is shown. */
    val showcase: ShowcaseMove = ShowcaseMove(context)

    /** True when [move] is one of these reactions. */
    fun owns(move: GallitoMove?): Boolean {
        return move === five || move === toss || move === notes || move === welcome || move === taps ||
            move === offer || move === peek || move === showcase
    }
}

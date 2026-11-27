package com.localingo.view.core

// ScreenChange.kt
//
// What this file does: it names the kinds of change from one screen to the next on the living stage, as ScreenHost
// moves the cards: a tab change slides them, a pushed screen rises, Back lowers it, and a change with no move (the
// window's first screen, the same screen shown again, a window made again) shows the card at once.
//
// How it fits: ScreenHost tells its listener (onScreenChange) the kind of each change, so Gallito's layer can move him
// in step with the cards.

/** The kind of a change of screen. */
enum class ScreenChange {
    /** No move: the window's first screen, the same screen shown again, or a window made again. */
    AT_ONCE,

    /** A tab change: the cards slide sideways. */
    TAB,

    /** A screen pushed over the one under it: its card rises. */
    PUSH,

    /** Back: the card on top goes down and the one under it is shown. */
    BACK,
}

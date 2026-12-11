package com.localingo

// Page.kt
//
// What this file does: it names every page of the app. The app shows one page at a time, and this list is the whole
// map of the demo: Today, Settings, and one page for each of the three tasks.
//
// How it fits: MainActivity keeps the page that is shown and draws it with one `when` over these names. The screen
// change (animation/ScreenChange.kt) reads them to know whether the new card rises or the old card lowers (and that
// between TASK1 and TASK3 it only fades).

/** The pages of the app. */
enum class Page {
    /** The home page: the week, the goal, "Start check-in" and the place chip. */
    TODAY,

    /** Settings: the look of the app, and the place profile (where Task 2 starts). */
    SETTINGS,

    /**
     * Task 1: a daily check-in to get ready for a conversation (Sunday's video call). Its first step, Tell, is the
     * check-in's, and Task 3 starts there too ("Couldn't say it").
     */
    TASK1,


    /** Task 2: phrases at a place (the gym). */
    TASK2,

    /** Task 3: a missed moment, saved by voice and practiced (the hotel front desk), after the check-in's Tell. */
    TASK3,

}

package com.localingo.controller.core

// UnsavedProgress.kt
//
// What this file does: it is the question a task's presenter answers before the learner ends the whole task with the
// terminate key: would something be lost? Progress that is in the saved data (a check-in's run, a kept phrase, a grade)
// is never lost; only what lives in the presenter's memory is (a step that is working now, the lines of a practice, a
// place's visit, a note not yet saved).
//
// How it fits: the task presenters (check-in, new phrases, practice, a place's phrases, the note, the review round)
// implement it; TerminatePresenter asks every presenter of the back stack before it asks the learner.

/** A presenter that can say whether ending its task now would lose something the learner did. */
interface UnsavedProgress {

    /** True when ending the task now would lose something that is not in the saved data. */
    fun hasUnsavedProgress(): Boolean
}

package com.localingo.controller.core

// DocumentSaver.kt
//
// What this file does: it declares how the app saves a file the learner chooses a place for ("Export my data"): the
// controller hands over the bytes and a suggested name, and hears one answer: saved, the learner changed their mind,
// or it did not work (and why, as a kind the screen has words for).
//
// How it fits: this is a port. The view (view/platform) fills it in with Android's own file picker (the Storage Access
// Framework), which needs no permission and no network. The My data presenter calls it.

/** Why a file could not be saved. The screen words each kind; the learner never sees an exception. */
enum class SaveProblem {
    // The phone has no app that can offer a place to save a file (no file picker).
    NO_PLACE,

    // The place was chosen, but the file could not be written there (the place is full, or no longer there, or
    // refused it).
    COULD_NOT_WRITE,
}

/** How a save ended. */
sealed interface SaveResult {

    /** The file is where the learner chose. */
    data object Saved : SaveResult

    /** The learner closed the picker without choosing a place. Nothing was written. Not an error. */
    data object Cancelled : SaveResult

    /** It did not work, for the [problem]. Nothing, or nothing usable, was written. */
    data class Failed(val problem: SaveProblem) : SaveResult
}

/** Saves a file where the learner chooses. Called on the main thread; done is called, once, on the main thread. */
interface DocumentSaver {

    /**
     * Offers the learner a place to save [bytes] as a file named [suggestedName] (they may change it) of the type
     * [mime], and writes them there. The place is chosen by the learner in the phone's own picker; nothing is written
     * before they choose, and nothing is sent anywhere. [done] hears how it ended.
     */
    fun save(suggestedName: String, mime: String, bytes: ByteArray, done: (SaveResult) -> Unit)
}

/** The saver of a build that has none: the save does not work. The default of AppServices. */
object NoDocumentSaver : DocumentSaver {

    override fun save(suggestedName: String, mime: String, bytes: ByteArray, done: (SaveResult) -> Unit) {
        done(SaveResult.Failed(SaveProblem.NO_PLACE))
    }
}

package com.localingo.controller.checkin

// UnfinishedCheckIns.kt
//
// What this file does: it lets go of the check-ins that were not finished when the app last ended, so a new run of the
// app starts with a fresh check-in. A check-in
// is unfinished when its saved run could still go on (SavedRun.resumable: a step is working, waits, failed or was
// stopped; a record of the first version of the app counts as finished). Each one goes with its new phrases; a phrase
// the learner kept stays. Nothing of it is in the profile: the profile update is saved only when the run is done.
//
// How it fits: AppServices calls dropUnfinishedCheckIns once, when it is made at the start of the app, before any
// presenter exists, so the check-in, Today ("Start check-in", never "Continue check-in") and My data never see one.
// Within one run of the app an open check-in stays in the store and its presenter picks it up again
// (CheckInPresenter.restore).

import com.localingo.ai.framework.SavedRun
import com.localingo.model.app.AppStore
import com.localingo.model.app.PhraseStatus
import com.localingo.model.app.SourceKind

/**
 * Deletes every check-in of [store] whose run is not finished, with its new phrases (kept phrases stay). Gives back how
 * many check-ins went (0 when every check-in was finished).
 */
fun dropUnfinishedCheckIns(store: AppStore): Int {
    // The ids are found first, since deleting a check-in changes the list being read.
    val unfinished = ArrayList<String>()
    for (record in store.checkIns) {
        if (SavedRun.fromJson(record.checkIn).resumable) {
            unfinished.add(record.id)
        }
    }

    // Each one goes with the phrases it made that are still new (not yet kept, skipped or reported).
    for (id in unfinished) {
        store.removePhrases({ phrase ->
            phrase.source.kind == SourceKind.CHECK_IN && phrase.source.id == id && phrase.status == PhraseStatus.NEW
        })
        store.removeCheckIn(id)
    }
    return unfinished.size
}

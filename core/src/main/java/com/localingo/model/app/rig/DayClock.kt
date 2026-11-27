package com.localingo.model.app.rig

// DayClock.kt
//
// What this file does: it says, from the hour of the phone's own clock, whether it is the morning when Gallito may crow
// (the day's first calm moment on the stage, once a day) and whether it is late at night, when he wears his nightcap
// and yawns more. No location and no weather: only the hour.
// The hours sit on the stage's own tints (view/ui/StageSceneDrawable.kt: morning 5 to 10 o'clock, day 11 to 16,
// evening 17 to 4), so the sky and Gallito always agree.
//
// How it fits: the app's StageGallito reads the hour when the app comes back to the front (as the scene does for its
// tint) and asks these two functions. It is plain Kotlin with no Android in it.

/** The first and the last hour of the morning crow (5:00 to 10:59, the morning tint's hours). */
const val CROW_FIRST_HOUR: Int = 5
const val CROW_LAST_HOUR: Int = 10

/** The first hour of "late at night" and the last one (22:00 to 4:59: the late part of the evening tint). */
const val LATE_NIGHT_FIRST_HOUR: Int = 22
const val LATE_NIGHT_LAST_HOUR: Int = 4

/** True when [hour] (0 to 23) is in the morning crow's hours. */
fun isMorningCrowHour(hour: Int): Boolean {
    return hour >= CROW_FIRST_HOUR && hour <= CROW_LAST_HOUR
}

/** True when [hour] (0 to 23) is late at night: from 22 o'clock until 4:59 the next morning. */
fun isLateNight(hour: Int): Boolean {
    if (hour >= LATE_NIGHT_FIRST_HOUR) {
        return true
    }
    return hour <= LATE_NIGHT_LAST_HOUR
}

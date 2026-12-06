package com.localingo.stories

// StoryWords.kt
//
// What this file does: it gives the stories their words in the phone's language. The story lines a page shows (what
// Sam says, what Gallito understood, the practice talk's lines, the meanings and tips of the phrases, the titles of the
// sets) are string resources in res/values/strings_stories.xml, with the same names in Spanish (values-es) and Chinese
// (values-zh), like every other word of the app. A story file asks for one line with
// storyWords(R.string.story1_talk_title) and gets it in the language the phone uses at that moment. The Spanish
// phrases Sam learns stay in the story files: they are sample data in the language being learned.
//
// How it fits: MainActivity calls useStoryResources once, when the window is made and before any page is drawn.
// Task1Story.kt, Task2Story.kt and Task3Story.kt call storyWords for each line a page shows. Nothing is saved: the
// app's context is only kept in memory while the app runs.

import android.content.Context

/** The app's own context (it lives as long as the app does), kept by useStoryResources; null before that. */
private var appContext: Context? = null

/**
 * Keeps the app's own context, taken from [context] (the window), so that the stories can read their words. Gives back
 * nothing.
 */
fun useStoryResources(context: Context) {
    appContext = context.applicationContext
}

/**
 * Takes the resource name [id] of a story line (for example R.string.story1_talk_title) and gives back its words in the
 * phone's current language ("" if useStoryResources has not been called yet).
 */
fun storyWords(id: Int): String {
    // Before the window is made there are no words to read.
    val context: Context? = appContext
    if (context == null) {
        return ""
    }

    // The app's resources follow the phone's language, also after it changes while the app runs.
    return context.resources.getString(id)
}

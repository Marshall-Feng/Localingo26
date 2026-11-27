package com.localingo.ai.testkit

// ProjectFiles.kt
//
// What this file does: it finds the files the tests read: the prompts and the small model's data (where the app keeps
// them), the Demo's scripted replies, the sample learners, the tests' own learners and replies, and the local models in
// AI_models/.
//
// How it fits: every test reads its files through these names, so no test holds a path of its own. Gradle tells the
// tests where the project folder is (the system property "localingo.projectFolder", set in
// AI_architecture/build.gradle.kts); a test started some other way finds it by looking upward for settings.gradle.kts.

import java.io.File

/** The folders and files of the project that the tests read. */
object ProjectFiles {

    /** The project folder: the one that holds settings.gradle.kts. */
    val projectFolder: File = findProjectFolder()

    /** The prompts, the team's text (app/src/main/assets/ai/prompts/). */
    val prompts: File = File(projectFolder, "app/src/main/assets/ai/prompts")

    /** The small model's labels.json and templates.json (app/src/main/assets/ai/understanding/). */
    val understanding: File = File(projectFolder, "app/src/main/assets/ai/understanding")

    /** The app's ready phrases and jokes, offered when no model can write (ReadyContent.kt). */
    val appFallback: File = File(projectFolder, "app/src/main/assets/ai/fallback")

    /** A small sample of ready phrases and jokes for the tests, so they do not depend on the app's drafts. */
    val fallbackSample: File = File(projectFolder, "AI_architecture/src/test/resources/fallback_sample")

    /** The Demo's scripted replies, as a debug build of the app has them (app/src/debug/assets/ai/demo/). */
    val appDemo: File = File(projectFolder, "app/src/debug/assets/ai/demo")

    /** The fictional sample learners of the debug build (app/src/debug/assets/ai/samples/). */
    val appSamples: File = File(projectFolder, "app/src/debug/assets/ai/samples")

    /** The tests' own scripted replies, for the cases the app's Demo does not cover. */
    val testDemo: File = File(projectFolder, "AI_architecture/src/test/resources/demo")

    /** The tests' own fictional learners. */
    val testLearners: File = File(projectFolder, "AI_architecture/src/test/resources/learners")

    /** The local models (AI_models/README.md lists them). Git ignores the model files. */
    val aiModels: File = File(projectFolder, "AI_models")

    // The folder named by the system property, or else the nearest folder above the working folder that holds
    // settings.gradle.kts. Throws IllegalStateException when there is none, because then no test can find its files.
    private fun findProjectFolder(): File {
        val named = System.getProperty("localingo.projectFolder")
        if (named != null && named.isNotBlank()) {
            return File(named)
        }
        var folder: File? = File(System.getProperty("user.dir")).absoluteFile
        while (folder != null) {
            if (File(folder, "settings.gradle.kts").isFile) {
                return folder
            }
            folder = folder.parentFile
        }
        throw IllegalStateException("cannot find the project folder (no settings.gradle.kts above the working folder)")
    }
}

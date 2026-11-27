package com.localingo.controller.dev

// DevSamples.kt
//
// What this file does: it lists the fictional sample learners and loads one. A debug build carries them as assets,
// and the app copies them to its ai folder at every start (ai/samples/<name>.json). Loading one replaces the profile,
// so the app can be tried as Alex, Daniel or Mei (who learn Spanish), Lin (a Chinese speaker who learns English),
// Jordan (an English speaker who learns Mandarin Chinese), Dara (a Spanish speaker who learns English) or Maya (a
// Spanish speaker who learns Mandarin Chinese) without the first launch: every pair of the three languages. They speak and learn only English, Spanish and Chinese, the languages of this version.
//
// How it fits: Developer options (DevPresenter) list them and load one after a question; the debug link (DevLink.kt)
// loads one by its first name. The folder is the app services' samplesDir (null in a release build).

import com.localingo.ai.framework.Profile
import com.localingo.controller.core.AppServices
import com.localingo.controller.core.Route
import java.io.File

// The file in the samples folder that holds the sample inputs of the measuring tool, not a learner.
private const val INPUTS_FILE = "inputs.json"

/**
 * The sample learners that are there, sorted by file name. Empty in a build without samples (a release build).
 */
fun sampleLearners(services: AppServices): List<SampleLearner> {
    val names = ArrayList<String>()
    val folder = services.samplesDir
    if (folder != null) {
        // listFiles gives null when the folder cannot be read.
        val files = folder.listFiles()
        if (files != null) {
            for (file in files) {
                if (file.isFile && file.name.endsWith(".json") && file.name != INPUTS_FILE) {
                    names.add(file.name.removeSuffix(".json"))
                }
            }
        }
    }
    names.sort()
    val learners = ArrayList<SampleLearner>()
    for (name in names) {
        learners.add(SampleLearner(name, firstNameOf(name)))
    }
    return learners
}

// The learner's first name from a file name: the part before the first "_", with a capital first letter
// ("alex_es_a2" gives "Alex").
private fun firstNameOf(fileName: String): String {
    val first = fileName.substringBefore('_')
    if (first.isEmpty()) {
        return first
    }
    return first.substring(0, 1).uppercase() + first.substring(1)
}

/**
 * Replaces everything the app saved by the sample [learner]: the profile is the sample, onboarding is done, and the
 * check-ins, phrases and days of whoever was there before are gone. The settings (the model choice, the layouts) stay.
 * Shows Today. Throws IllegalArgumentException, naming the file, when the build has no samples or the sample is not a
 * usable profile.
 */
fun loadSample(services: AppServices, learner: SampleLearner) {
    val folder = services.samplesDir
    if (folder == null) {
        throw IllegalArgumentException("this build has no sample learners")
    }
    val file = File(folder, learner.id + ".json")
    val profile: Profile
    try {
        profile = Profile.fromJson(file.readText(Charsets.UTF_8))
    } catch (error: Exception) {
        throw IllegalArgumentException("sample ${file.path} is not a usable profile: ${error.message}", error)
    }
    val store = services.store
    // The settings as they are now, to be put back: deleteAll also resets the settings.
    val settings = store.settings
    services.replaceData({
        store.deleteAll()
        // The settings from before (not the reset ones), with onboarding done.
        store.updateSettings({ settings.copy(onboarded = true) })
        store.setProfile(profile)
    })
    services.navigator.resetTo(Route.Today)
}

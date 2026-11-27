package com.localingo.view.platform

// AiFolders.kt
//
// What this file does: it puts the files of the AI module where the module reads them, and says where the model files
// live on this phone. The build puts the AI files in the APK's assets under "ai/" (the prompts, the small model's
// labels and templates, and in a debug build the Demo's scripted replies and the sample learners). The AI module reads
// plain files, so this file copies them into the app's private folder "files/ai/", the ready phrases and jokes
// ("fallback/") included. The copy is made only when this install of the app is not the one that was copied last. The
// model files (the downloaded small model and language models) live in the app's own folder on shared storage, where a
// download and "adb push" can reach them. The keys file ("files/ai/keys.bin") is never touched by the copy.
//
// How it fits: the view's App calls installAiFiles at start and gives the folders to the AI module; the downloader
// (AndroidDownloader) moves a checked model file into modelsFolder.

import android.content.Context
import com.localingo.ai.framework.AiFiles
import java.io.File

/**
 * The AI module's folders on this phone ([files]), the folder of the Demo's scripted replies ([demo]) and the folder of
 * the sample learners ([samples]); the last two are null in a release build.
 */
class AiFolders(val files: AiFiles, val demo: File?, val samples: File?)

/**
 * Copies the AI files out of the APK (see copyAssetFolders) and gives back where the module finds them. [debuggable]
 * decides whether the Demo (scripted replies) and the samples are offered: a release build has none.
 */
fun installAiFiles(context: Context, debuggable: Boolean): AiFolders {
    val root = File(context.filesDir, "ai")
    copyAssetFolders(context, "ai", root, listOf("prompts", "understanding", "fallback", "demo", "samples"))
    // The models folder is the app's own on shared storage; a phone without shared storage keeps it in private storage.
    var models = modelsFolder(context)
    if (models == null) {
        models = File(root, "models")
    }
    var demo: File? = null
    var samples: File? = null
    if (debuggable) {
        demo = File(root, "demo")
        samples = File(root, "samples")
    }
    return AiFolders(AiFiles(File(root, "prompts"), File(root, "understanding"), models), demo, samples)
}

/**
 * Copies the folders [folders] of the APK's assets (under [assetPrefix], or at the top when it is empty) to [target].
 * It does nothing when this install of the app is the one copied last. The install is told by the time the package was
 * last updated: Android Studio's Run installs the app again with the same version code, so a prompt edited during
 * development must still reach the phone (the version code would not tell). The time is written after the copy, so a
 * copy that was cut off is done again. Old files are removed first, so a file that was taken out of the APK disappears
 * too. A folder that the APK does not have (the Demo of a release build) stays empty.
 */
fun copyAssetFolders(context: Context, assetPrefix: String, target: File, folders: List<String>) {
    val stamp = File(target, ".installed")
    // getPackageInfo with a number for its flags is deprecated from Android 13; this plain form still works on every
    // version the app runs on. "Suppress" keeps the compiler from warning about it.
    @Suppress("DEPRECATION")
    val installed = context.packageManager.getPackageInfo(context.packageName, 0).lastUpdateTime.toString()

    // Nothing to do when the stamp names this install and every folder is there.
    if (stamp.isFile && stamp.readText() == installed && allFoldersThere(target, folders)) {
        return
    }

    for (folder in folders) {
        val into = File(target, folder)
        into.deleteRecursively()
        into.mkdirs()
        var from = folder
        if (assetPrefix.isNotEmpty()) {
            from = assetPrefix + "/" + folder
        }
        // "list" gives the names in an asset folder, an empty array for a folder that is not there, or null.
        var names = context.assets.list(from)
        if (names == null) {
            names = arrayOf()
        }
        for (name in names) {
            copyAsset(context, from + "/" + name, File(into, name))
        }
    }
    stamp.writeText(installed)
}

// True when every folder of [folders] is a folder in [target].
private fun allFoldersThere(target: File, folders: List<String>): Boolean {
    for (folder in folders) {
        if (!File(target, folder).isDirectory) {
            return false
        }
    }
    return true
}

// Copies the asset at [assetPath] into the file [destination]. Both streams are closed at the end, also after a
// failure.
private fun copyAsset(context: Context, assetPath: String, destination: File) {
    val input = context.assets.open(assetPath)
    try {
        val output = destination.outputStream()
        try {
            input.copyTo(output)
        } finally {
            output.close()
        }
    } finally {
        input.close()
    }
}

/**
 * The folder of the model files: the app's own folder on shared storage,
 * /sdcard/Android/data/com.localingo/files/models/. No storage permission is needed for it, "adb push" reaches it, and
 * Android deletes it with the app. Null when the phone has no shared storage.
 */
internal fun modelsFolder(context: Context): File? {
    return context.getExternalFilesDir("models")
}

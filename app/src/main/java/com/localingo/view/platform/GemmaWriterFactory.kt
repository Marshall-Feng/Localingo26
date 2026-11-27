package com.localingo.view.platform

// GemmaWriterFactory.kt
//
// What this file does: it gives the AI module the language model on the phone: a PhoneWriterFactory over the Gemma
// engine (GemmaEngine.kt). The rules (one engine for each file, one question at a time, stop, errors in plain words)
// are the controller's PhoneWriterOpener, which this class wraps; it only adds the engine's opener and release, which
// the main window calls when the app has been in the background a while. It also says how much memory the phone has:
// the rule that a phone with too little memory cannot choose a model file is the AI module's (ModelRegistry), fed by
// totalMemoryMb.
//
// How it fits: the view's App makes one GemmaWriterFactory and gives it to the AI module; MainActivity calls release;
// Developer options read backend.

import android.app.ActivityManager
import android.content.Context
import com.localingo.ai.llm.PhoneWriterFactory
import com.localingo.ai.llm.Writer
import com.localingo.controller.core.EngineOpener
import com.localingo.controller.core.LanguageModelEngine
import com.localingo.controller.core.PhoneWriterOpener
import java.io.File

/** The language model on the phone, for the AI module. [context] gives the cache folder of the engine. */
class GemmaWriterFactory(private val context: Context) : PhoneWriterFactory {

    // The controller's rules around the Gemma engine. The opener is what the controller calls to load a file; the
    // engine keeps what it prepares for the GPU in the app's cache folder (asked for at each load, so Android makes the
    // folder again if it was cleared).
    private val writers: PhoneWriterOpener = PhoneWriterOpener(object : EngineOpener {
        override fun open(modelPath: String, contextTokens: Int): LanguageModelEngine {
            return GemmaEngine.open(modelPath, context.cacheDir.path, contextTokens)
        }
    })

    /** The writer of [modelFile] (see PhoneWriterOpener.open). */
    override fun open(modelFile: File): Writer {
        return writers.open(modelFile)
    }

    /** Closes the engines to free their memory; a step loads them again. Main thread. */
    fun release() {
        writers.release()
    }

    /** "GPU" or "CPU" of the loaded engine, or null (Developer options). */
    fun backend(): String? {
        return writers.backend()
    }
}

/** The phone's total memory in megabytes, or null when Android does not say (then memory stops no model). */
fun totalMemoryMb(context: Context): Long? {
    val memory = ActivityManager.MemoryInfo()
    // The manager fills [memory]. A phone that gives no manager leaves it at 0, which means "not known".
    val manager = context.getSystemService(ActivityManager::class.java)
    if (manager != null) {
        manager.getMemoryInfo(memory)
    }
    val megabytes = memory.totalMem / (1024 * 1024)
    if (megabytes > 0) {
        return megabytes
    }
    return null
}

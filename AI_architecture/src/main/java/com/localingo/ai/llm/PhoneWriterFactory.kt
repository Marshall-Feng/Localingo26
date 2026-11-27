package com.localingo.ai.llm

// PhoneWriterFactory.kt
//
// What this file does: it declares the port for the language model that runs on the phone (Gemma, run by the
// LiteRT-LM library). The AI module has no Android class and no library, so it cannot run that model itself: the app
// gives it a factory, and the module asks the factory for a Writer when the learner chose the model on the phone and
// its file is installed.
//
// How it fits: the app fills this port (the controller's OnDeviceWriters, wrapped by the view's GemmaWriterFactory).
// ModelRegistry calls open() once per file and keeps the writer. That writer obeys the same rules as every Writer:
// write() answers or throws ModelException, and stop() ends a call in progress so write() throws StoppedException.

import java.io.File

/** Opens the model file the learner downloaded and gives a Writer that runs on this phone. The app implements it. */
interface PhoneWriterFactory {
    /**
     * Opens [modelFile] (a `.litertlm` file, already checked by size and SHA-256) and gives back a writer. Loading may
     * take seconds and memory. Throws ModelException (kind NOT_READY) when the phone cannot run it, for example when it
     * has too little memory.
     */
    fun open(modelFile: File): Writer
}

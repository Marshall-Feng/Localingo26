package com.localingo.ai.llm

// Writer.kt
//
// What this file does: it says what the AI module needs from a model that writes text: give it a system prompt and a
// user message, get the reply text back, and be able to stop a call that is running.
//
// How it fits: the framework calls a step's model only through this interface, so an online provider (OnlineWriter),
// Gemma on the phone (the app's PhoneWriterFactory) and the Demo (DemoWriter) are all the same to it. The app's own
// writers (the debug build's slow-or-failing Demo, the model on the phone) implement it too.

/** One chat call: a system prompt and a user message in, the reply text out. */
interface Writer {
    /**
     * Sends [system] and [user] to the model at [temperature] (0 is predictable, 2 is creative) and gives back its
     * reply. Throws ModelException (in plain words) when the model cannot answer, and StoppedException when stop()
     * ended the call.
     */
    fun write(system: String, user: String, temperature: Double): String

    /**
     * Ends the call in progress at once, so that write() throws StoppedException. It is called from another thread
     * than the one waiting in write(), and does nothing when no call is running. This default does nothing, which is
     * right for a writer that answers at once (the Demo); a writer that waits for a server or for the phone's model
     * overrides it.
     */
    fun stop() {
    }
}

package com.localingo.view.platform

// AndroidSpeaker.kt
//
// What this file does: it reads a phrase aloud with Android's own text-to-speech ("Hear it"). It speaks only when the
// learner taps; the text is given to the phone's speech engine and nothing is recorded or sent by this app. It uses
// ONLY voices that are installed on the phone and need no network connection: a phrase is never given to an engine's
// online voice, which would send it to the engine's maker. A language with no such voice says "no voice", and "Hear
// it" is not offered.
//
// The engine holds a service of the phone, so it runs only while it is needed: it starts when a screen first asks about a voice or
// the learner taps "Hear it", and it shuts down when the app goes out of sight (shutDown) or after IDLE_SHUTDOWN_MS
// without use. Each language's answer (a voice, or none) is kept while the engine is off, so drawing a screen does not
// start it again. Until the engine says it is ready, status is STARTING (the button says the voice is getting ready);
// a tap meanwhile is kept and read as soon as it is ready, so no word is lost. When it becomes ready the controller is
// told, so every screen redraws and the button works without anything else having to redraw it.
//
// How it fits: this fills in the controller's Speaker port; the app services listen to its changes. The main window
// (MainActivity) calls refresh when it comes back to the front, and shutDown when it goes out of sight.
// The speed: until the learner first turns on "Hear it slower", the app never sets a speed, so the engine reads at the
// speed set in the phone's own settings, as it always has. From then on every speak sets the phone's own speed, or three
// quarters of it while the switch is on.

import android.content.ContentResolver
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.speech.tts.TextToSpeech
import android.speech.tts.Voice
import com.localingo.controller.core.Speaker
import com.localingo.controller.core.VoiceStatus
import java.util.Locale

// How much slower "Hear it slower" reads: three quarters of the phone's own speed.
private const val SLOWER_PART: Float = 0.75f

// The phone's speech speed is kept as a whole number where 100 is the normal speed.
private const val NORMAL_RATE: Int = 100

// How long the engine stays up after its last use (its start or a phrase read) before it is shut down to free the
// phone: one minute, in milliseconds.
private const val IDLE_SHUTDOWN_MS: Long = 60_000L

/** The phone's text-to-speech, with offline voices only. */
class AndroidSpeaker(context: Context) : Speaker {

    // Where the engine is: off (not started, or shut down), starting, ready, or it failed to start.
    private enum class Engine { OFF, STARTING, READY, FAILED }

    // Set by the engine's callback (on the main thread) and read by status. "Volatile": a change is seen at once.
    @Volatile
    private var engineState: Engine = Engine.OFF

    // Who to tell when the engine's state changes, and the main thread's queue to tell it on.
    private var onChange: (() -> Unit)? = null
    private val main: Handler = Handler(Looper.getMainLooper())

    // The app's context, which the engine is made with.
    private val appContext: Context = context.applicationContext

    // The engine while it runs, or null while it is off. Each start has a number, so the start callback of an engine
    // that was shut down meanwhile is ignored.
    private var engine: TextToSpeech? = null
    private var engineStart: Int = 0

    // A phrase tapped while the engine was starting, read as soon as it is ready (null: none), and its language.
    private var waitingText: String? = null
    private var waitingTag: String = ""

    // Shuts the engine down after IDLE_SHUTDOWN_MS without use (posted again at every use).
    private val idleShutdown: Runnable = Runnable { shutDown() }

    // Where the phone's own speech speed is read from.
    private val resolver: ContentResolver = appContext.contentResolver

    // Whether the next speak reads slower (the switch "Hear it slower"), and whether the app has ever set a speed.
    private var slower: Boolean = false
    private var speedTouched: Boolean = false

    // The offline voice found for each language tag (null: there is none). Asking the engine is a call to another
    // process, and every screen asks at every redraw, so the answer is kept until refresh (the window came back: a
    // voice may have been installed).
    private val offlineVoices: MutableMap<String, Voice?> = LinkedHashMap()

    // Starts the engine when it is off; its callback says when it is up.
    private fun startEngine() {
        if (engine != null) {
            return
        }
        engineStart = engineStart + 1
        val thisStart = engineStart
        engineState = Engine.STARTING
        engine = TextToSpeech(appContext, { status -> engineStarted(status, thisStart) })
    }

    // The engine of the start [thisStart] is up ([status] is SUCCESS) or failed: a phrase that waited is read, the
    // controller is told on the main thread, and the idle shutdown is counted from now. An engine shut down meanwhile
    // (another start number) is ignored.
    private fun engineStarted(status: Int, thisStart: Int) {
        main.post({
            if (thisStart == engineStart && engine != null) {
                if (status == TextToSpeech.SUCCESS) {
                    engineState = Engine.READY
                } else {
                    engineState = Engine.FAILED
                }
                val text = waitingText
                waitingText = null
                if (text != null && engineState == Engine.READY) {
                    speakNow(text, waitingTag)
                }
                tellChange()
                restartIdleCount()
            }
        })
    }

    // Counts IDLE_SHUTDOWN_MS from now before the engine is shut down.
    private fun restartIdleCount() {
        main.removeCallbacks(idleShutdown)
        main.postDelayed(idleShutdown, IDLE_SHUTDOWN_MS)
    }

    /**
     * Shuts the engine down to free the phone (the app went out of sight, or it was not used for a while). The voices
     * found are kept, so a screen still knows which languages can be heard; the next "Hear it" starts it again.
     */
    fun shutDown() {
        main.removeCallbacks(idleShutdown)
        val running = engine
        if (running == null) {
            return
        }
        engine = null
        engineState = Engine.OFF
        waitingText = null
        // Some engines throw when they are stopped while busy; the engine is let go either way.
        try {
            running.stop()
            running.shutdown()
        } catch (error: Exception) {
            engineState = Engine.OFF
        }
    }

    // Tells the controller, when it listens, that what the speaker can do may have changed.
    private fun tellChange() {
        val listener = onChange
        if (listener != null) {
            listener()
        }
    }

    override fun setOnChange(listener: (() -> Unit)?) {
        onChange = listener
    }

    /**
     * Forgets the voices found so far and tells the controller, so every screen asks again. MainActivity calls it when
     * the window comes back.
     */
    fun refresh() {
        offlineVoices.clear()
        tellChange()
    }

    // An installed voice of the language [tag] that works with no network, or null. A voice counts only when the engine
    // says it needs no connection and does not offer network synthesis; the voice of the same country is preferred,
    // then any voice of the language. KEY_FEATURE_NETWORK_SYNTHESIS is deprecated in favor of
    // isNetworkConnectionRequired, which is checked too; an engine may still set only the older key, and a voice that
    // might use a network must never be chosen.
    @Suppress("DEPRECATION")
    private fun offlineVoice(tag: String): Voice? {
        if (offlineVoices.containsKey(tag)) {
            return offlineVoices[tag]
        }
        val wanted = Locale.forLanguageTag(tag)
        // Some engines throw, or give no list, when asked for their voices: then there is no voice.
        var all: Set<Voice> = emptySet()
        val running = engine
        if (running == null) {
            return null
        }
        try {
            val voices = running.voices
            if (voices != null) {
                all = voices
            }
        } catch (error: Exception) {
            all = emptySet()
        }
        // The voices of the language that need no network and are installed, in the engine's order.
        val usable = ArrayList<Voice>()
        for (voice in all) {
            val features = voice.features
            if (!voice.isNetworkConnectionRequired &&
                !features.contains(TextToSpeech.Engine.KEY_FEATURE_NETWORK_SYNTHESIS) &&
                !features.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED) &&
                languageOf(voice.locale) == languageOf(wanted)
            ) {
                usable.add(voice)
            }
        }
        // The first voice of the same country, when the tag names one; else the first usable voice.
        var found: Voice? = null
        if (wanted.country.isNotEmpty()) {
            for (voice in usable) {
                if (voice.locale.country == wanted.country) {
                    found = voice
                    break
                }
            }
        }
        if (found == null && usable.isNotEmpty()) {
            found = usable[0]
        }
        offlineVoices[tag] = found
        return found
    }

    // The language code of [locale], with the Mandarin code "cmn" read as "zh" (some engines label their Mandarin
    // voices "cmn"), so a Chinese phrase finds them.
    private fun languageOf(locale: Locale): String {
        if (locale.language == "cmn") {
            return "zh"
        }
        return locale.language
    }

    override fun status(tag: String): VoiceStatus {
        // A language asked about before keeps its answer while the engine is off: drawing a button starts nothing.
        if (engineState == Engine.OFF && offlineVoices.containsKey(tag)) {
            if (offlineVoices[tag] != null) {
                return VoiceStatus.READY
            }
            return VoiceStatus.NONE
        }
        startEngine()
        if (engineState == Engine.STARTING) {
            return VoiceStatus.STARTING
        }
        if (engineState == Engine.FAILED) {
            return VoiceStatus.NONE
        }
        // Ready only when the phone has an installed voice for the language that needs no network.
        if (offlineVoice(tag) != null) {
            return VoiceStatus.READY
        }
        return VoiceStatus.NONE
    }

    override fun speak(text: String, tag: String) {
        // The engine starts when it is off; a tap while it starts is read as soon as it is ready.
        startEngine()
        if (engineState == Engine.STARTING) {
            waitingText = text
            waitingTag = tag
            return
        }
        if (engineState != Engine.READY) {
            return
        }
        speakNow(text, tag)
    }

    // Reads [text] in the language [tag] with its offline voice, on the engine that is ready; the idle shutdown is
    // counted from now.
    private fun speakNow(text: String, tag: String) {
        val running = engine
        if (running == null) {
            return
        }
        restartIdleCount()
        // With no offline voice the text is never given to the engine.
        val voice = offlineVoice(tag)
        if (voice == null) {
            return
        }
        running.voice = voice
        // The speed: left to the phone until the switch was first turned on; from then on set at every speak.
        if (slower || speedTouched) {
            var speed = phoneSpeed()
            if (slower) {
                speed = speed * SLOWER_PART
            }
            running.setSpeechRate(speed)
            speedTouched = true
        }
        // QUEUE_FLUSH replaces whatever is being read. The last argument names the utterance (the app never looks at
        // it).
        running.speak(text, TextToSpeech.QUEUE_FLUSH, null, "localingo")
    }

    override fun setSlower(slower: Boolean) {
        this.slower = slower
    }

    // The phone's own speech speed (1.0 is normal), from its text-to-speech settings; normal when the phone does not
    // say.
    private fun phoneSpeed(): Float {
        var rate = NORMAL_RATE
        try {
            rate = Settings.Secure.getInt(resolver, Settings.Secure.TTS_DEFAULT_RATE, NORMAL_RATE)
        } catch (problem: SecurityException) {
            rate = NORMAL_RATE
        }
        if (rate <= 0) {
            rate = NORMAL_RATE
        }
        return rate.toFloat() / NORMAL_RATE.toFloat()
    }
}

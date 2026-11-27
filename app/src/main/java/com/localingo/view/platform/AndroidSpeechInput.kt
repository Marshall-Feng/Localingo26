package com.localingo.view.platform

// AndroidSpeechInput.kt
//
// What this file does: it turns the learner's voice into text with Android's ON-DEVICE speech recognizer, only while
// the learner holds the mic button. Nothing is recorded or stored by this app (only the text comes back), and no audio
// is sent anywhere: the on-device recognizer works on the phone. The language is the tag the controller gives. The
// microphone permission is asked on the first tap, never at first launch, and always behind a short dialog of the app
// that says why: "Continue" brings the phone's own question, and that tap then ends with
// PERMISSION_ASKED ("tap the button again"). When the learner refused the microphone for good (the phone no longer
// asks), the dialog says so and offers the phone's settings for the app instead. "Not now" ends it with NOT_ALLOWED
// ("you can type instead"). The "Listening" timer starts when the recognizer says it is ready (onReadyForSpeech), not
// when the button was tapped.
//
// It also knows whether the recognizer has the speech pack of a language (the framework's own API, no library). From
// Android 13 the app asks the recognizer which languages are installed, being fetched, or can be fetched
// (checkRecognitionSupport), and "Get the speech pack" asks the phone's own speech service to fetch one
// (triggerModelDownload); the pack comes from the maker of the phone's speech service, no word of the learner is sent,
// and recognition itself stays on the phone. On Android 12 the phone cannot say in advance (the answer is "unknown"
// until a hold fails with "language unavailable"), and "Get the speech pack" opens the phone's speech settings.
//
// How it fits: this fills in the controller's SpeechInput port (in a debug build behind DevSpeechInput). The main
// window (MainActivity) sets activity, calls refresh when it comes back to the front, and passes the answer to the
// permission question to permissionResult. Every callback to the controller runs on the main thread.

import android.Manifest
import android.annotation.TargetApi
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.speech.RecognitionListener
import android.speech.RecognitionSupport
import android.speech.RecognitionSupportCallback
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import com.localingo.controller.core.PackMatch
import com.localingo.controller.core.SpeechAvailability
import com.localingo.controller.core.SpeechError
import com.localingo.controller.core.SpeechInput
import com.localingo.controller.core.matchSpeechPack
import com.localingo.R
import com.localingo.view.ui.Dialogs

// The number that names our microphone permission request, so the answer can be told from another one.
private const val PERMISSION_REQUEST: Int = 4711

// The small file where the app notes that it asked for the microphone once, and the name of that note: after a first
// ask, a phone that no longer shows its question means the learner refused for good.
private const val SPEECH_NOTES: String = "speech_input"
private const val MICROPHONE_ASKED: String = "microphone_asked"

// While the phone fetches a pack, it is asked again this often how far it is, in milliseconds.
private const val POLL_MS: Long = 3000L

// The phone may take a moment to list a language it was just asked to fetch as "being fetched". For this long after the
// ask, an answer that still says "can be fetched" is not believed, so the screen does not flicker back to the button.
private const val GRACE_MS: Long = 20_000L

// Android 13, the first version that lists the speech packs.
private const val ANDROID_13: Int = 33

/** The phone's on-device speech recognizer. [context] is the application's context. */
class AndroidSpeechInput(private val context: Context) : SpeechInput {

    /**
     * The window that is in front, set by MainActivity: the permission question is asked through it. Null when no
     * window is.
     */
    var activity: Activity? = null

    // The recognizer that listens now, and the function that tells the controller it failed (kept for the answer to a
    // permission question).
    private var recognizer: SpeechRecognizer? = null
    private var pendingError: ((SpeechError) -> Unit)? = null

    // The main thread's queue, for asking again about packs being fetched.
    private val handler: Handler = Handler(Looper.getMainLooper())
    private var onChange: (() -> Unit)? = null

    // What the phone said for each language (Android 13 and later), and when each ask to fetch a pack was made (time
    // since the phone started, in milliseconds).
    private val known: MutableMap<String, PackMatch> = LinkedHashMap()
    private val fetchAsked: MutableMap<String, Long> = LinkedHashMap()

    // The languages whose last hold failed with "language unavailable": the pack is missing whatever the lists said
    // (and the only answer on Android 12, which has no lists).
    private val missing: MutableSet<String> = LinkedHashSet()

    // The languages being checked now, so one check is not started twice.
    private val checking: MutableSet<String> = LinkedHashSet()

    // The recognizer that checks and asks for packs. It is kept while a pack is being fetched, then thrown away.
    private var helper: SpeechRecognizer? = null

    // Whether the phone has an on-device recognizer at all, or null when not asked yet. Asked once and kept (asking is
    // a call to the phone's package service, and every screen asks at every redraw); asked again when the window comes
    // back to the front.
    private var recognizerExists: Boolean? = null

    // Asks again about every language that is being fetched.
    private val poll: Runnable = Runnable { askAgainAboutFetching() }

    override fun setOnChange(listener: (() -> Unit)?) {
        onChange = listener
    }

    // Tells the controller, when it listens, that the availability may have changed.
    private fun tellChange() {
        val listener = onChange
        if (listener != null) {
            listener()
        }
    }

    // True when the phone has an on-device recognizer (asked once, see recognizerExists).
    private fun hasRecognizer(): Boolean {
        val answer = recognizerExists
        if (answer != null) {
            return answer
        }
        val exists = SpeechRecognizer.isOnDeviceRecognitionAvailable(context)
        recognizerExists = exists
        return exists
    }

    override fun availability(tag: String): SpeechAvailability {
        if (!hasRecognizer()) {
            return SpeechAvailability.UNAVAILABLE
        }
        if (Build.VERSION.SDK_INT < ANDROID_13) {
            // No lists on Android 12: only a failed hold tells that the pack is missing.
            if (missing.contains(tag)) {
                return SpeechAvailability.CAN_GET_PACK
            }
            return SpeechAvailability.UNKNOWN
        }
        val match = known[tag]
        if (match == null) {
            // Not asked yet: ask now (the answer comes later, through onChange) and, meanwhile, offer the mic.
            askAbout(tag)
            return SpeechAvailability.UNKNOWN
        }
        // A hold that failed with "language unavailable" beats a list that said the pack was there.
        if (missing.contains(tag) && match.availability == SpeechAvailability.AVAILABLE) {
            return SpeechAvailability.CAN_GET_PACK
        }
        return match.availability
    }

    // Asks the recognizer about the language [tag] (Android 13 and later). The answer is stored and onChange is called.
    // "TargetApi(33)" tells the compiler that this function uses Android 13's functions only after the version test.
    @TargetApi(33)
    private fun askAbout(tag: String) {
        if (Build.VERSION.SDK_INT < ANDROID_13) {
            return
        }
        // "add" gives false when the language is already being checked.
        if (!checking.add(tag)) {
            return
        }
        val engine = helperRecognizer()
        val intent = recognizeIntent(tag)
        engine.checkRecognitionSupport(intent, context.mainExecutor, object : RecognitionSupportCallback {
            override fun onSupportResult(support: RecognitionSupport) {
                checking.remove(tag)
                var match = matchSpeechPack(
                    tag,
                    support.installedOnDeviceLanguages,
                    support.pendingOnDeviceLanguages,
                    support.supportedOnDeviceLanguages,
                )
                // Just after the ask the phone may not list the pack as pending yet: keep saying "getting it" for a
                // short time.
                val asked = fetchAsked[tag]
                if (match.availability == SpeechAvailability.CAN_GET_PACK && asked != null &&
                    now() - asked < GRACE_MS
                ) {
                    match = PackMatch(SpeechAvailability.GETTING_PACK, match.packTag)
                }
                if (match.availability == SpeechAvailability.AVAILABLE) {
                    missing.remove(tag)
                    fetchAsked.remove(tag)
                }
                known[tag] = match
                tellChange()
                settle()
            }

            override fun onError(error: Int) {
                // The phone cannot say (the service does not support the check): the mic is offered and a hold finds
                // out.
                checking.remove(tag)
                known[tag] = PackMatch(SpeechAvailability.UNKNOWN, null)
                tellChange()
                settle()
            }
        })
    }

    // A request to recognize free speech in the language [tag].
    private fun recognizeIntent(tag: String): Intent {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, tag)
        return intent
    }

    // The recognizer used for checks and pack requests: made when first needed, thrown away when nothing is being
    // fetched.
    private fun helperRecognizer(): SpeechRecognizer {
        val existing = helper
        if (existing != null) {
            return existing
        }
        val made = SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
        helper = made
        return made
    }

    // The languages that are being fetched now, in the order they were first asked about.
    private fun languagesBeingFetched(): List<String> {
        val fetching = ArrayList<String>()
        for (entry in known.entries) {
            if (entry.value.availability == SpeechAvailability.GETTING_PACK) {
                fetching.add(entry.key)
            }
        }
        return fetching
    }

    // After an answer: while any pack is being fetched, ask again in a few seconds; when none is and no check runs, let
    // the helper go.
    private fun settle() {
        val fetching = languagesBeingFetched()
        handler.removeCallbacks(poll)
        if (fetching.isNotEmpty()) {
            handler.postDelayed(poll, POLL_MS)
        } else if (checking.isEmpty()) {
            val existing = helper
            if (existing != null) {
                existing.destroy()
            }
            helper = null
        }
    }

    // The poll: asks again about every language that is being fetched (a copy of the list is walked, because asking
    // changes what is known).
    private fun askAgainAboutFetching() {
        for (tag in languagesBeingFetched()) {
            askAbout(tag)
        }
    }

    override fun getPack(tag: String) {
        if (!hasRecognizer()) {
            return
        }
        if (Build.VERSION.SDK_INT < ANDROID_13) {
            // Android 12 has no way to ask: the phone's speech settings open, where the learner adds the language.
            openSpeechSettings()
            return
        }
        val match = known[tag]
        if (match == null) {
            return
        }
        // Only a pack that can be had, or one a failed hold showed missing although the list said it was there.
        val canGet = match.availability == SpeechAvailability.CAN_GET_PACK
        val missingAfterAll = missing.contains(tag) && match.availability == SpeechAvailability.AVAILABLE
        if (!canGet && !missingAfterAll) {
            return
        }
        // The tag the phone listed for the language is what it can fetch ("en-US" for "en").
        var packTag = match.packTag
        if (packTag == null) {
            packTag = tag
        }
        helperRecognizer().triggerModelDownload(recognizeIntent(packTag))
        // At once "getting it", and the phone is asked how far it is until the pack arrives.
        fetchAsked[tag] = now()
        known[tag] = PackMatch(SpeechAvailability.GETTING_PACK, match.packTag)
        tellChange()
        settle()
    }

    // Opens the phone's voice input settings, or its settings when it has no such page.
    private fun openSpeechSettings() {
        val window = activity
        for (action in listOf(Settings.ACTION_VOICE_INPUT_SETTINGS, Settings.ACTION_SETTINGS)) {
            try {
                val intent = Intent(action)
                if (window != null) {
                    window.startActivity(intent)
                } else {
                    // Started from outside a window, the page needs a task of its own.
                    context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
                return
            } catch (error: ActivityNotFoundException) {
                // This phone has no such page: the next one is tried.
            }
        }
    }

    /**
     * MainActivity calls this when the window comes back to the front: the learner may have added a language in the
     * phone's speech settings, or the pack may have arrived while the app was away. Every language that was not
     * available is asked about again.
     */
    fun refresh() {
        recognizerExists = null
        if (Build.VERSION.SDK_INT < ANDROID_13) {
            // No lists on Android 12: the languages that failed are tried again at the next hold.
            if (missing.isNotEmpty()) {
                missing.clear()
                tellChange()
            }
            return
        }
        missing.clear()
        // The languages to ask about again, listed first (asking changes what is known).
        val notAvailable = ArrayList<String>()
        for (entry in known.entries) {
            if (entry.value.availability != SpeechAvailability.AVAILABLE) {
                notAvailable.add(entry.key)
            }
        }
        for (tag in notAvailable) {
            askAbout(tag)
        }
    }

    // The clock the grace time is measured on: time since the phone started, which never goes back.
    private fun now(): Long {
        return SystemClock.elapsedRealtime()
    }

    override fun start(
        tag: String,
        onPartial: (String) -> Unit,
        onFinal: (String) -> Unit,
        onError: (SpeechError) -> Unit,
        onReady: () -> Unit,
    ) {
        end()
        if (!hasRecognizer()) {
            onError(SpeechError.UNAVAILABLE)
            return
        }
        if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            val window = activity
            if (window == null) {
                onError(SpeechError.NOT_ALLOWED)
            } else {
                pendingError = onError
                askForMicrophone(window)
            }
            return
        }
        val engine = SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
        recognizer = engine
        engine.setRecognitionListener(Listener(tag, onPartial, onFinal, onError, onReady))
        // Listen in the tag the recognizer itself listed for the language, when it listed one ("cmn-Hans-CN" for the
        // app's "zh-CN"): a tag it does not list may be refused as not supported.
        var listenTag = tag
        val match = known[tag]
        if (match != null) {
            val listed = match.packTag
            if (listed != null) {
                listenTag = listed
            }
        }
        val intent = recognizeIntent(listenTag)
        intent.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        engine.startListening(intent)
    }

    // Asks for the microphone through the window [window]: first the app's own dialog that says why, then, on
    // "Continue", the phone's question. When the phone will no longer ask (refused for good after a first ask), the
    // dialog offers the phone's settings for the app. "Not now" or closing the dialog ends the tap with NOT_ALLOWED.
    private fun askForMicrophone(window: Activity) {
        val notes = context.getSharedPreferences(SPEECH_NOTES, Context.MODE_PRIVATE)
        val askedBefore = notes.getBoolean(MICROPHONE_ASKED, false)
        val phoneStillAsks = window.shouldShowRequestPermissionRationale(Manifest.permission.RECORD_AUDIO)
        val title = window.getString(R.string.microphone_title)
        val notNow = window.getString(R.string.microphone_not_now)
        if (askedBefore && !phoneStillAsks) {
            // Refused for good: only the phone's settings can turn the microphone on now.
            Dialogs.confirm(window, window.getString(R.string.microphone_off),
                window.getString(R.string.microphone_open_settings), notNow,
                {
                    openAppSettings(window)
                    endAsk(SpeechError.NOT_ALLOWED)
                },
                { endAsk(SpeechError.NOT_ALLOWED) },
                title = title)
            return
        }
        Dialogs.confirm(window, window.getString(R.string.microphone_why), window.getString(R.string.microphone_continue),
            notNow,
            {
                notes.edit().putBoolean(MICROPHONE_ASKED, true).apply()
                window.requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), PERMISSION_REQUEST)
            },
            { endAsk(SpeechError.NOT_ALLOWED) },
            title = title)
    }

    // Ends the tap that asked for the microphone with [error], once.
    private fun endAsk(error: SpeechError) {
        val tell = pendingError
        pendingError = null
        if (tell != null) {
            tell(error)
        }
    }

    // Opens the phone's settings page of this app, where the learner can turn the microphone on.
    private fun openAppSettings(window: Activity) {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
        intent.data = Uri.fromParts("package", context.packageName, null)
        try {
            window.startActivity(intent)
        } catch (error: ActivityNotFoundException) {
            // A phone with no such page: the learner can still type.
        }
    }

    // What the recognizer of one hold in the language [tag] tells, passed on to the controller's functions (the text
    // so far, the final text, a failure, "ready"). "inner": it uses the fields and functions of the speech input around
    // it (missing, end, tellChange).
    private inner class Listener(
        private val tag: String,
        private val tellPartial: (String) -> Unit,
        private val tellFinal: (String) -> Unit,
        private val tellError: (SpeechError) -> Unit,
        private val tellReady: () -> Unit,
    ) : RecognitionListener {

        // The recognizer is listening now: the timer starts here, not when the button was touched.
        override fun onReadyForSpeech(params: Bundle?) {
            tellReady()
        }

        override fun onPartialResults(partialResults: Bundle?) {
            val text = bestOf(partialResults)
            if (text != null) {
                tellPartial(text)
            }
        }

        override fun onResults(results: Bundle?) {
            end()
            val text = bestOf(results)
            if (text == null) {
                tellError(SpeechError.NOTHING_HEARD)
            } else {
                tellFinal(text)
            }
        }

        override fun onError(error: Int) {
            end()
            // The language exists but its pack is not on the phone: the screens offer to get it instead of the mic. A
            // language the recognizer does not support at all is not offered.
            if (error == SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE) {
                missing.add(tag)
                tellChange()
            }
            tellError(speechErrorOf(error))
        }

        // The rest of the listener is not used.
        override fun onBeginningOfSpeech() {
        }

        override fun onRmsChanged(rmsdB: Float) {
        }

        override fun onBufferReceived(buffer: ByteArray?) {
        }

        override fun onEndOfSpeech() {
        }

        override fun onEvent(eventType: Int, params: Bundle?) {
        }
    }

    // The controller's kind of failure for the recognizer's [error] code.
    private fun speechErrorOf(error: Int): SpeechError {
        if (error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) {
            return SpeechError.NOTHING_HEARD
        }
        if (error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) {
            return SpeechError.NOT_ALLOWED
        }
        if (error == SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE) {
            return SpeechError.LANGUAGE_MISSING
        }
        if (error == SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED) {
            return SpeechError.UNAVAILABLE
        }
        return SpeechError.FAILED
    }

    // The first result of a recognizer's answer [bundle], or null when there is none or it is blank.
    private fun bestOf(bundle: Bundle?): String? {
        if (bundle == null) {
            return null
        }
        val results = bundle.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
        if (results == null || results.isEmpty()) {
            return null
        }
        val first = results[0]
        if (first == null || first.isBlank()) {
            return null
        }
        return first
    }

    override fun stop() {
        // The recognizer then ends with its final result or an error.
        val listening = recognizer
        if (listening != null) {
            listening.stopListening()
        }
    }

    // Throws the recognizer away. It is made again for the next hold.
    private fun end() {
        val listening = recognizer
        if (listening != null) {
            listening.destroy()
        }
        recognizer = null
    }

    /**
     * MainActivity passes the learner's answer to the permission question here: [requestCode] names the request and
     * [granted] says whether the learner allowed the microphone.
     */
    fun permissionResult(requestCode: Int, granted: Boolean) {
        if (requestCode != PERMISSION_REQUEST) {
            return
        }
        val tell = pendingError
        if (tell == null) {
            return
        }
        pendingError = null
        // The hold that asked is over (the question took the finger), so the learner is told to hold again, or that it
        // is refused.
        if (granted) {
            tell(SpeechError.PERMISSION_ASKED)
        } else {
            tell(SpeechError.NOT_ALLOWED)
        }
    }
}

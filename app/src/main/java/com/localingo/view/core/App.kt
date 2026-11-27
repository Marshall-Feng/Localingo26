package com.localingo.view.core

// App.kt
//
// What this file does: it is the Application object. Android creates it once, when the app's process starts, before
// any screen. It copies the AI module's files out of the APK into the app's folder (only when this install is not the
// one copied last), makes the AI module (one for the whole process: its files, the language model on the phone, the
// learner's encrypted keys), opens the saved data, builds the app services (AppServices, the object every screen
// shares), and sets the daily reminder again. In a debug build it first saves the test keys the build carries into the
// encrypted key store, so nobody types a key again; a release build carries none. When a saved file cannot be read it
// keeps the problem instead, and the main window shows a plain-words screen (Close, or Start fresh).
//
// How it fits: the manifest names this class as the application. MainActivity, the receivers and the phone services
// reach the app's one services, notifier, speaker, speech input and document saver through it.

import android.app.Application
import android.content.pm.ApplicationInfo
import com.localingo.BuildConfig
import com.localingo.ai.AiReadWrite
import com.localingo.controller.core.AppServices
import com.localingo.controller.core.DevFlags
import com.localingo.controller.core.DevWriter
import com.localingo.controller.core.Runner
import com.localingo.controller.core.TestKeys
import com.localingo.controller.settings.Reminders
import com.localingo.model.app.AppStore
import com.localingo.model.app.StoreException
import com.localingo.view.platform.AiFolders
import com.localingo.view.platform.AndroidDocumentSaver
import com.localingo.view.platform.AndroidDownloader
import com.localingo.view.platform.AndroidHaptics
import com.localingo.view.platform.AndroidKeys
import com.localingo.view.platform.AndroidNotifier
import com.localingo.view.platform.AndroidSpeaker
import com.localingo.view.platform.AndroidSpeechInput
import com.localingo.view.platform.GemmaWriterFactory
import com.localingo.view.platform.installAiFiles
import com.localingo.view.platform.totalMemoryMb
import java.io.File
import java.time.Clock
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.ThreadFactory

/**
 * The app's process. Most of its parts are made the first time they are asked for (each getter below makes its part
 * once and keeps it), so a part that a start never reaches (the saved data could not be opened) is never made.
 * Everything here is used from the main thread.
 */
class App : Application() {

    /** What every screen shares. Null while startProblem is set. */
    var services: AppServices? = null
        private set

    /** Why the saved data could not be opened, or null. */
    var startProblem: StoreException? = null
        private set

    // The two background threads: model calls (one at a time) and file writes (in order). Daemon threads, so that they
    // never keep the process alive.
    private val modelThread: ExecutorService = singleThread("localingo-model")
    private val ioThread: ExecutorService = singleThread("localingo-io")

    // The parts made on first use, null until then.
    private var speakerMade: AndroidSpeaker? = null
    private var notifierMade: AndroidNotifier? = null
    private var hapticsMade: AndroidHaptics? = null
    private var downloaderMade: AndroidDownloader? = null
    private var documentSaverMade: AndroidDocumentSaver? = null
    private var phoneWritersMade: GemmaWriterFactory? = null
    private var keysMade: AndroidKeys? = null
    private var testKeysMade: TestKeys? = null
    private var aiMade: AiReadWrite? = null
    private var aiFoldersMade: AiFolders? = null
    private var speechInputMade: AndroidSpeechInput? = null

    /**
     * The phone's text-to-speech, made once and given to every AppServices (a start after "Start fresh" too). Its
     * engine starts when a screen first asks for a voice and shuts down while the app is out of sight or idle
     * (AndroidSpeaker).
     */
    val speaker: AndroidSpeaker
        get() {
            val made = speakerMade
            if (made != null) {
                return made
            }
            val created = AndroidSpeaker(this)
            speakerMade = created
            return created
        }

    /** The phone's notifications. MainActivity tells it which window is in front (for the permission question). */
    val notifier: AndroidNotifier
        get() {
            val made = notifierMade
            if (made != null) {
                return made
            }
            // Its words are made in the app language at each use.
            val created = AndroidNotifier(this, { AppLanguage.chosen(this) })
            notifierMade = created
            return created
        }

    /** The phone's vibrator, behind the gate that every presenter uses (the Settings switch "Vibration"). */
    val haptics: AndroidHaptics
        get() {
            val made = hapticsMade
            if (made != null) {
                return made
            }
            val created = AndroidHaptics(this)
            hapticsMade = created
            return created
        }

    /**
     * The phone's download service, behind the gate that every presenter uses. Making it picks up a download that was
     * started before the app was closed.
     */
    val downloader: AndroidDownloader
        get() {
            val made = downloaderMade
            if (made != null) {
                return made
            }
            val created = AndroidDownloader(this, { AppLanguage.chosen(this) })
            downloaderMade = created
            return created
        }

    /**
     * Saves a file the learner chooses a place for ("Export my data"), with the phone's own file picker. MainActivity
     * tells it which window is in front and gives it the answer.
     */
    val documentSaver: AndroidDocumentSaver
        get() {
            val made = documentSaverMade
            if (made != null) {
                return made
            }
            val created = AndroidDocumentSaver(this, ioThread, mainExecutor)
            documentSaverMade = created
            return created
        }

    /**
     * The language model on the phone (LiteRT-LM running a Gemma file). The AI module asks it for a writer when the
     * learner chose that model and its file is installed; MainActivity releases it when the app has been in the
     * background a while.
     */
    val phoneWriters: GemmaWriterFactory
        get() {
            val made = phoneWritersMade
            if (made != null) {
                return made
            }
            val created = GemmaWriterFactory(this)
            phoneWritersMade = created
            return created
        }

    /** What Developer options ask the Demo to do (fail the next call, be slow); only a debug build has a Demo. */
    val devFlags: DevFlags = DevFlags()

    /** The learner's own provider keys, encrypted with a key of the Android Keystore. */
    val keys: AndroidKeys
        get() {
            val made = keysMade
            if (made != null) {
                return made
            }
            val created = AndroidKeys(this)
            keysMade = created
            return created
        }

    /**
     * The test keys of this build: the field of the Gradle build for a debug build, always empty for a release build,
     * which ignores it as well.
     */
    val testKeys: TestKeys
        get() {
            val made = testKeysMade
            if (made != null) {
                return made
            }
            val created = TestKeys(keys, BuildConfig.TEST_KEYS, debuggable())
            testKeysMade = created
            return created
        }

    /**
     * The AI module, one for the whole process (it holds the opened models and the worker thread). A new state of a
     * run reaches the app on the main thread. Made when first asked, after the files were copied.
     */
    val ai: AiReadWrite
        get() {
            val made = aiMade
            if (made != null) {
                return made
            }
            val folders = aiFolders()
            val created = AiReadWrite.create(
                folders.files,
                phoneWriters,
                keys,
                deliver = { job -> mainExecutor.execute(job) },
                deviceMemoryMb = { totalMemoryMb(this) },
                demo = folders.demo,
                wrapDemo = { demo -> DevWriter(demo, devFlags) },
            )
            aiMade = created
            return created
        }

    // The AI module's files as this install has them: the assets copied to the app's folder (when this install is a
    // new one), and where the models, the Demo and the sample learners are. The Demo and the samples only in a debug
    // build.
    private fun aiFolders(): AiFolders {
        val made = aiFoldersMade
        if (made != null) {
            return made
        }
        val created = installAiFiles(this, debuggable())
        aiFoldersMade = created
        return created
    }

    // True in a debug build: the flag FLAG_DEBUGGABLE is set among the app's flags ("and" keeps that one bit).
    private fun debuggable(): Boolean {
        return (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
    }

    /**
     * The phone's on-device speech recognizer. MainActivity tells it which window is in front (for the permission
     * question).
     */
    val speechInput: AndroidSpeechInput
        get() {
            val made = speechInputMade
            if (made != null) {
                return made
            }
            val created = AndroidSpeechInput(this)
            speechInputMade = created
            return created
        }

    // The services being built, so that a failed write (reported on the io thread) can be given to them. "Volatile":
    // the io thread reads what the main thread wrote.
    @Volatile
    private var current: AppServices? = null

    override fun onCreate() {
        super.onCreate()
        // A debug build saves the keys it carries before anything asks which models can run (a key that is saved
        // already, the learner's own, is kept).
        testKeys.install()
        start()
    }

    /**
     * Opens the saved data and makes the services; on a problem with a file, keeps the problem. Also used by "Start
     * fresh".
     */
    fun start() {
        startProblem = null
        // A failed file write is given to the services being built (and nothing happens before there are any).
        val runner = Runner(modelThread, ioThread, mainExecutor, { error ->
            val services = current
            if (services != null) {
                services.writeFailed(error)
            }
        })
        try {
            val store = AppStore(File(filesDir, "data"), { job -> runner.onIo(job) })
            val debuggable = debuggable()
            // The parts are made here in the order they are written (the first start makes them).
            val made = AppServices(
                store, runner, Clock.systemDefaultZone(), speaker, speechInput, notifier, ai, debuggable,
                downloader = downloader,
                documentSaver = documentSaver,
                appVersion = appVersion(),
                haptics = haptics,
                dev = devFlags,
                samplesDir = aiFolders().samples,
                testKeys = testKeys,
            )
            current = made
            services = made
            // The phone forgets alarms in some cases (a restart, an update) and Android Studio's Run installs the app
            // again: the reminder is set again at every start (setting it replaces the alarm that is there).
            Reminders.reschedule(store, notifier)
        } catch (error: StoreException) {
            services = null
            startProblem = error
        }
    }

    // Android calls this only on emulated devices; a real phone ends the process without it. The AI module's worker
    // thread is a daemon, so nothing waits for it either way.
    override fun onTerminate() {
        ai.close()
        super.onTerminate()
    }

    // The app's version name, written in the header of the export ("" when it has none).
    private fun appVersion(): String {
        // getPackageInfo with a number for its flags is deprecated from Android 13; this plain form still works on
        // every version the app runs on. "Suppress" keeps the compiler from warning about it.
        @Suppress("DEPRECATION")
        val version = packageManager.getPackageInfo(packageName, 0).versionName
        if (version == null) {
            return ""
        }
        return version
    }

    // A single background thread named [name], a daemon.
    private fun singleThread(name: String): ExecutorService {
        val factory = object : ThreadFactory {
            override fun newThread(job: Runnable): Thread {
                val thread = Thread(job, name)
                thread.isDaemon = true
                return thread
            }
        }
        return Executors.newSingleThreadExecutor(factory)
    }
}

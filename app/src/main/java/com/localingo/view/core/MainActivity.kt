package com.localingo.view.core

// MainActivity.kt
//
// What this file does: it is the app's only Activity, the one window every screen is shown in. It holds the screen
// container and the keys over the sky, with Gallito's layer over them (main_activity.xml), hands the back gesture to the screen
// host, and reads the intent extras that open a screen from outside: "route" (a route key; a release build takes it
// only from the app's own notifications, through the notification entry, and a debug build from any intent) and, in a
// debug build only, "dev" (the debug link, see the Developer options feature). When the saved data could not be opened
// it shows the plain-words problem screen instead. It also passes the phone's answers (a permission, the file picker)
// to the phone services, and frees the model's memory when the window has been out of sight a while. When the window is
// made again (a new theme or app language, a rotation), the shown screen comes back as it was, with a page of its own
// still open (ScreenHost.saveVisual and restoreVisual).
//
// How it fits: the manifest names it as the launcher's activity (and its alias NotificationEntry); it reads the App's
// services and shows their routes through ScreenHost and ScreenFactory. AppHeader's back button calls goBack through
// mainActivityOf.

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.View
import android.widget.TextView
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher
import com.localingo.R
import com.localingo.controller.core.AppServices
import com.localingo.controller.core.acceptsRoute
import com.localingo.controller.core.moveAside
import com.localingo.controller.core.welcomeBackNow
import com.localingo.controller.dev.applyDevLink
import com.localingo.view.quick.QuickSheetView
import com.localingo.view.quick.TerminateView
import com.localingo.view.ui.GallitoMood
import com.localingo.view.ui.GallitoView
import java.io.File
import java.io.IOException

// The names of the intent extras, and the tag of the log lines. The log never holds anything the learner wrote.
private const val EXTRA_ROUTE: String = "route"
private const val EXTRA_DEV: String = "dev"

// A debug build's extra that starts one of Gallito's playful extras or sets a test hour (GallitoLayer.debugExtra).
private const val EXTRA_GALLITO: String = "gallito"
private const val TAG: String = "Localingo"

/**
 * The class name of the notification entry: the non-exported alias of this activity in the manifest that the app's
 * notifications start. It must be the same as the alias's name in the manifest.
 */
const val NOTIFICATION_ENTRY: String = "com.localingo.view.core.NotificationEntry"

// How long the window may be out of sight before the language model's engine is closed to free its memory: five
// minutes, in milliseconds.
private const val RELEASE_ENGINE_AFTER_MS: Long = 5 * 60 * 1000L

// Where the time the window last went out of sight is kept on the phone (for Gallito's welcome back), and its name.
private const val STAGE_PREFS: String = "gallito_stage"
private const val LEFT_AT: String = "left_at"

// Android 13, the first version with the back callback.
private const val ANDROID_13: Int = 33

/** The app's window. */
class MainActivity : Activity() {

    private var services: AppServices? = null
    private var host: ScreenHost? = null

    // The quick sheet of this window (the settings key opens it), or null before the window has its services.
    private var quickSheet: QuickSheetView? = null

    // The terminate key's question in this window, or null before the window has its services.
    private var terminateView: TerminateView? = null

    // Closes the engine of the model on the phone after the window has been out of sight a while (see onStop).
    private val handler: Handler = Handler(Looper.getMainLooper())
    private val releaseEngine: Runnable = Runnable { app().phoneWriters.release() }

    // The back callback that is registered now (Android 13 and later), or null (see updateBackCallback).
    private var backCallback: OnBackInvokedCallback? = null

    /**
     * The Android theme the window was made with (a style resource): the learner's look (AppThemes.kt). Settings' Look
     * page compares it with the saved choice and makes the window again when they differ.
     */
    var themeStyle: Int = 0
        private set

    // The app's process object.
    private fun app(): App {
        return application as App
    }

    // The app's language is applied before the window exists, so every string of every screen comes in it
    // (AppLanguage.kt). A window that is made again after the learner changed the language (Settings asks for it) is
    // made with the new choice, which the services hold.
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLanguage.wrap(newBase, AppLanguage.chosen(newBase)))
    }

    // Runs when the window is created (also after the phone is rotated or switches between light and dark mode, when
    // Android builds the window again; the presenters and the saved data live in the process, so nothing is lost).
    override fun onCreate(savedInstanceState: Bundle?) {
        // The learner's look is set before the window is made, so every view, color and font comes in it. A switch of
        // the phone's dark mode makes the window again, so Match the phone follows it.
        themeStyle = AppThemes.styleFor(this)
        setTheme(themeStyle)
        super.onCreate(savedInstanceState)
        val app = app()
        val problem = app.startProblem
        if (problem != null) {
            showStartProblem(app, problem.file.name, problem.file)
            return
        }
        val services = app.services
        if (services == null) {
            throw IllegalStateException("the app has neither services nor a start problem")
        }
        this.services = services
        // The window's content is padded by the system bars: see SystemBars.kt.
        val content = layoutInflater.inflate(R.layout.main_activity, null)
        setContentView(content)
        val bars = SystemBars(content, content.findViewById(R.id.screen_container))
        bars.attach()
        val host = ScreenHost(
            services,
            ScreenFactory(this, services),
            findViewById(R.id.screen_container),
            findViewById(R.id.review_key),
            findViewById(R.id.stage_scene),
            findViewById(R.id.settings_key),
            findViewById(R.id.terminate_key),
        )
        this.host = host
        // The quick sheet the settings key opens, drawn from the presenter that lives in the app services, so it is
        // still open when the window is made again in a new look.
        val sheet = QuickSheetView(this, services.quickSheet)
        quickSheet = sheet
        services.quickSheet.attach({ state -> sheet.render(state) })
        // The terminate key's question, drawn from its presenter in the app services as well.
        val terminateQuestion = TerminateView(this, services.terminate)
        terminateView = terminateQuestion
        services.terminate.attach({ state -> terminateQuestion.render(state) })
        // The stage's one Gallito (on Gallito's layer) goes to each new screen's perch, in step with the cards.
        val gallitoLayer = findViewById<GallitoLayer>(R.id.gallito_layer)
        gallitoLayer.skyKeys = listOf(
            findViewById(R.id.review_key),
            findViewById(R.id.settings_key),
            findViewById(R.id.terminate_key),
        )
        host.onScreenChange = { _, to, change, _ -> gallitoLayer.changeScreen(to, change != ScreenChange.AT_ONCE) }
        // A link in the intent that started the window is applied once. A window made again after a rotation has a
        // saved state and the same intent, and must not apply it again (a link that loads a sample would delete the
        // learner's data).
        if (savedInstanceState == null) {
            applyLink(services, intent)
        }
        services.navigator.onChange = {
            host.show()
            updateBackCallback()
        }
        host.show()
        // A window made again (the learner chose a new theme or app language, or the phone was rotated) shows the
        // screen as the old window left it, such as Settings with its Look page open, before it is first drawn.
        if (savedInstanceState != null) {
            host.restoreVisual(savedInstanceState)
        }
        updateBackCallback()
    }

    // The window is about to go away and be made again (a new theme or app language, a rotation): the shown screen
    // keeps what is purely visual in the window's saved state, which onCreate gets back.
    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        val shownHost = host
        if (shownHost != null) {
            shownHost.saveVisual(outState)
        }
    }

    // Shows the [layout] as the window's content, padded by the system bars (the app is drawn edge to edge). The
    // layout's own root must not carry padding: this replaces it.
    private fun setPaddedContentView(layout: Int) {
        val content = layoutInflater.inflate(layout, null)
        padBySystemBars(content)
        setContentView(content)
    }

    // The window is already running and a link arrives (the activity is single-task).
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val shownServices = services
        if (shownServices != null) {
            applyLink(shownServices, intent)
        }
        val shownHost = host
        if (shownHost != null) {
            shownHost.show()
        }
        updateBackCallback()
    }

    // Applies the "route" and (debug only) "dev" and "gallito" extras of [intent], then removes them so the same link is
    // not applied twice.
    private fun applyLink(services: AppServices, intent: Intent?) {
        if (intent == null) {
            return
        }
        var dev: String? = null
        if (services.debuggable) {
            dev = intent.getStringExtra(EXTRA_DEV)
        }
        // The component the intent was sent to: the alias when a notification started it. A release build opens a
        // screen from "route" only then, so another app cannot open screens by sending one.
        val component = intent.component
        val throughNotification = component != null && component.className == NOTIFICATION_ENTRY
        val accepted = acceptsRoute(services.debuggable, throughNotification)
        var route: String? = null
        if (accepted) {
            route = intent.getStringExtra(EXTRA_ROUTE)
        }
        if (dev != null || route != null) {
            // The link's warnings (a key it does not know, a route it cannot open) go to the log.
            for (warning in applyDevLink(services, dev, route)) {
                Log.w(TAG, warning)
            }
        }
        // A debug build may ask Gallito for one of his playful extras now (for trying them on the emulator).
        if (services.debuggable) {
            val gallito = intent.getStringExtra(EXTRA_GALLITO)
            val layer = findViewById<GallitoLayer>(R.id.gallito_layer)
            if (gallito != null && layer != null) {
                layer.debugExtra(gallito)
            }
        }
        // They are removed (also a route that was not accepted), so the same intent is not looked at twice.
        intent.removeExtra(EXTRA_DEV)
        intent.removeExtra(EXTRA_ROUTE)
        intent.removeExtra(EXTRA_GALLITO)
    }

    /**
     * The shown screen drew a state: Gallito steps onto the page that is shown now (ScreenHost.refreshStage), and the
     * back callback follows the pages that are open (updateBackCallback).
     */
    fun screenDrawn() {
        val shownHost = host
        if (shownHost != null) {
            shownHost.refreshStage()
        }
        updateBackCallback()
    }

    /**
     * Registers or unregisters the app's back callback to match what ScreenHost.canGoBack says now. Android 13 and
     * later send the back gesture to a callback that the app registers only while it has something to go back to (a
     * pushed screen, or a page of the shown screen that is open): on a tab's own page with nothing open there is no
     * callback, so Android shows its own "back to home" preview and closes the app as it does for any app. Android 12
     * calls onBackPressed. Called after every screen change and every state a screen draws; cheap when nothing changed.
     */
    fun updateBackCallback() {
        if (Build.VERSION.SDK_INT < ANDROID_13) {
            return
        }
        val shownHost = host
        val wanted = shownHost != null && shownHost.canGoBack()
        val registered = backCallback
        if (wanted && registered == null) {
            val callback = OnBackInvokedCallback { goBack() }
            backCallback = callback
            onBackInvokedDispatcher.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT, callback)
        } else if (!wanted && registered != null) {
            onBackInvokedDispatcher.unregisterOnBackInvokedCallback(registered)
            backCallback = null
        }
    }

    /**
     * Goes back one screen; back at a tab's root closes the app. Also the back arrow of a page's header (AppHeader).
     */
    fun goBack() {
        val shownHost = host
        if (shownHost == null || !shownHost.back()) {
            finish()
        }
    }

    // The back button of Android 12 (13 and later use the back callback of updateBackCallback). Deprecated in the
    // framework; "Suppress" keeps the compiler quiet about calling the framework's own version.
    @Deprecated("Android 12 only; Android 13 and later use the back callback of updateBackCallback")
    override fun onBackPressed() {
        if (Build.VERSION.SDK_INT >= ANDROID_13) {
            @Suppress("DEPRECATION")
            super.onBackPressed()
        } else {
            goBack()
        }
    }

    // The window in front is the one the microphone question, the notifications question and the file picker are
    // shown through.
    override fun onResume() {
        super.onResume()
        val app = app()
        app.speechInput.activity = this
        // The learner may have added a language in the phone's speech settings, or a speech pack may have arrived
        // while the app was away.
        app.speechInput.refresh()
        // A voice may have been installed meanwhile: the offline voices are looked for again.
        app.speaker.refresh()
        app.notifier.activity = this
        // The names of the notification channels follow the app language, which the learner may have changed.
        app.notifier.refreshChannels()
        app.documentSaver.activity = this
    }

    // The language model's engine holds gigabytes of memory. When the window has been out of sight for
    // RELEASE_ENGINE_AFTER_MS, the engine is closed (it is loaded again when a step needs it); coming back before that
    // cancels the closing.
    override fun onStop() {
        super.onStop()
        handler.postDelayed(releaseEngine, RELEASE_ENGINE_AFTER_MS)
        // The phone's speech engine for "Hear it" is let go at once while the app is out of sight (it keeps the phone
        // busy); the next "Hear it" starts it again.
        app().speaker.shutDown()
        // When the window went out of sight, for Gallito's welcome back (kept on the phone, so a restart counts too).
        val editor = getSharedPreferences(STAGE_PREFS, MODE_PRIVATE).edit()
        editor.putLong(LEFT_AT, System.currentTimeMillis())
        editor.apply()
    }

    override fun onStart() {
        super.onStart()
        handler.removeCallbacks(releaseEngine)
        welcomeBackIfAway()
    }

    // Gallito welcomes the learner back when the app was out of sight long enough (core welcomeBackNow decides: 4 hours
    // or more, once a day, never on the first start).
    private fun welcomeBackIfAway() {
        val shownServices = services
        if (shownServices == null) {
            return
        }
        val leftAt = getSharedPreferences(STAGE_PREFS, MODE_PRIVATE).getLong(LEFT_AT, 0L)
        var away: Long? = null
        if (leftAt > 0L) {
            away = System.currentTimeMillis() - leftAt
        }
        if (!welcomeBackNow(shownServices, away)) {
            return
        }
        val layer: GallitoLayer? = findViewById(R.id.gallito_layer)
        if (layer != null) {
            layer.welcomeBack()
        }
    }

    override fun onPause() {
        val app = app()
        app.speechInput.activity = null
        app.notifier.activity = null
        app.documentSaver.activity = null
        super.onPause()
    }

    // The answer of the file picker that "Export my data" started: the place the learner chose, or none. The
    // framework's way (AndroidX's result API is not used); deprecated in the framework.
    @Deprecated("The framework's way; AndroidX's result API is not used.")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        app().documentSaver.activityResult(requestCode, resultCode, data)
    }

    // The answer to a permission question: granted when the first (and only) permission asked for was granted.
    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        val granted = grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED
        app().speechInput.permissionResult(requestCode, granted)
        app().notifier.permissionResult(requestCode, granted)
    }

    // The window is going away for good or for a rotation: the screen stops listening, and the navigator stops calling
    // it.
    override fun onDestroy() {
        val shownServices = services
        if (shownServices != null) {
            shownServices.navigator.onChange = null
        }
        val shownHost = host
        if (shownHost != null) {
            shownHost.detach()
        }
        // The quick sheet stops drawing in this window; the presenter keeps whether it is open.
        val sheet = quickSheet
        if (shownServices != null && sheet != null) {
            shownServices.quickSheet.detach()
            sheet.detach()
        }
        val question = terminateView
        if (shownServices != null && question != null) {
            shownServices.terminate.detach()
            question.detach()
        }
        super.onDestroy()
    }

    // The saved [file] (called [name]) could not be read. Two choices, in plain words: close, or start fresh (the file
    // is kept aside).
    private fun showStartProblem(app: App, name: String, file: File) {
        setPaddedContentView(R.layout.start_problem)
        findViewById<TextView>(R.id.problem_title).text = getString(R.string.start_problem_title, name)
        // Gallito is sad about the app's own trouble (not about anything the learner did).
        findViewById<GallitoView>(R.id.problem_gallito).show(GallitoMood.SAD)
        findViewById<View>(R.id.problem_close).setOnClickListener({ finish() })
        findViewById<View>(R.id.problem_fresh).setOnClickListener({
            try {
                moveAside(file)
            } catch (error: IOException) {
                Log.w(TAG, "could not move ${file.name} aside: ${error.message}")
            }
            app.start()
            // Makes the window again, now with the services (or with the next problem).
            recreate()
        })
    }
}

/**
 * The window [context] belongs to, or null: a view's context may be wrapped (the app language wraps it), so the
 * wrappers are peeled off until the activity is found.
 */
fun mainActivityOf(context: Context): MainActivity? {
    var current: Context? = context
    while (current is ContextWrapper) {
        if (current is MainActivity) {
            return current
        }
        current = current.baseContext
    }
    return null
}

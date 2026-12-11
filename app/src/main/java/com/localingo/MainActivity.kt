package com.localingo

// MainActivity.kt
//
// What this file does: it is the app's only window. It keeps the few things the whole demo shares while the app runs:
// which page is shown, the learner's theme, the place profile (its switch and the saved gym), whether the notification
// "1 new card" waits on Today, whether a check-in was done today, how many times a phrase was used for real, the
// missed moment the learner told on the check-in's Tell (for Task 3's page), and the shown page's own back action
// (PageBack.kt). It draws the living stage (ui/StageFrame.kt) with the shown page's card on it, chosen with one `when`
// over the pages (Today draws the notification itself), and the window's one Gallito over everything: one stage and
// one mood for the whole window, so he hops from card to card when the page changes. Back goes to the page first (one
// step back inside it, when the page asks for that), then to Today. Nothing is saved: when the app restarts, the demo
// starts again on Today.
//
// How it fits: the manifest names it as the activity the launcher opens. As it starts, it has the gallito module read
// Gallito's calm clip ahead, lets the stories read their lines from the app's words (stories/StoryWords.kt), and holds
// its first frame until he can be drawn. ComposeHost puts Compose into the window; AppTheme (ui/theme/) gives every
// page the chosen theme; ScreenChange (animation/) raises a new page's card over the old one, or lowers it back to
// Today. Each page gets what it shows and what its taps do from here, as plain values and functions, and Gallito's
// stage (its card marks his perch, its keys his hint) and his mood holder (the page writes his mood into it); a page
// never opens another page itself.

import android.app.Activity
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.view.View
import android.view.ViewTreeObserver
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import com.localingo.animation.ScreenChange
import com.localingo.checkinworker.CheckInWorker
import com.localingo.checkinworker.cancelDailyCheckIn
import com.localingo.checkinworker.scheduleDailyCheckIn
import com.localingo.gallito.GallitoMood
import com.localingo.gallito.GallitoPage
import com.localingo.gallito.GallitoStage
import com.localingo.gallito.gallitoReady
import com.localingo.gallito.readGallitoAhead
import com.localingo.gallito.rememberGallitoStage
import com.localingo.settings.SettingsPage
import com.localingo.stories.useStoryResources
import com.localingo.task1.Task1Page
import com.localingo.task2.Task2Page
import com.localingo.task3.Task3Page
import com.localingo.today.TodayPage
import com.localingo.ui.RoundKey
import com.localingo.ui.StageFrame
import com.localingo.ui.theme.AppTheme
import com.localingo.ui.theme.SystemBarIcons
import com.localingo.ui.theme.ThemeChoice
import com.localingo.ui.theme.WindowBackground
import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.provider.Settings

// Android 13, the first version with the back callback (OnBackInvokedCallback).
private const val ANDROID_13: Int = 33
private const val REQUEST_NOTIFICATIONS: Int = 1

// The longest time the window's first frame waits for Gallito's calm clip, in milliseconds (see holdFirstFrame).
private const val GALLITO_WAIT_MS: Long = 1000L

/** The app's window. */
class MainActivity : Activity() {

    // Gives Compose the window's lifecycle (see ComposeHost.kt).
    private val composeHost: ComposeHost = ComposeHost()

    // The page that is shown. A change of it redraws the window with the new page.
    private val shownPage: MutableState<Page> = mutableStateOf(Page.TODAY)

    // The learner's theme. Clay is the default.
    private val themeChoice: MutableState<ThemeChoice> = mutableStateOf(ThemeChoice.CLAY)

    // Whether the learner has added a place (the gym, in Settings > Place profile > Where you are). Before that, Today
    // offers "Add a place".
    private val placeAdded: MutableState<Boolean> = mutableStateOf(false)

    // Whether the place profile's switch ("Save places") is on. Today shows the gym's chip only while it is on.
    private val placeCardsOn: MutableState<Boolean> = mutableStateOf(false)

    // Whether the in-app notification "1 new card" waits on Today (Task 2 starts from it). It waits when the app
    // starts, and again each time the learner leaves Settings or ends Task 2 early ("Not today", or Back), so Task 2
    // can start from it once more; it does not come back after a check-in (Task 1 or Task 3), so today's new check mark
    // in the week stays in view. Opening the place or putting it away clears it.
    private val newCardWaiting: MutableState<Boolean> = mutableStateOf(true)

    // Whether Settings opens straight on its place profile (from the notification or "Add a place") rather than on
    // its first page.
    private val settingsOnPlaceProfile: MutableState<Boolean> = mutableStateOf(false)

    // Whether the learner finished a check-in today (Task 1 or Task 3). Today then marks today in the week strip.
    private val checkedInToday: MutableState<Boolean> = mutableStateOf(false)

    // Whether the learner finished the gym's phrases (Task 2's Done). Gallito's line on Today then stops offering them.
    private val placePracticed: MutableState<Boolean> = mutableStateOf(false)

    // Whether Today was left at least once since the app started: Gallito's hint on Today then waits longer.
    private val todayLeft: MutableState<Boolean> = mutableStateOf(false)

    // How many times the learner said they used a phrase for real. Today's real-use goal counts them.
    private val phraseUses: MutableState<Int> = mutableStateOf(0)

    // Whether the check-in's Tell (on the Task 1 page) opens with "Couldn't say it" chosen: when the learner comes back
    // to Tell from Task 3's page. From Today it opens on "Coming up".
    private val tellOnMissedMoment: MutableState<Boolean> = mutableStateOf(false)

    // The missed moment the learner told on Tell with "Couldn't say it" chosen: the words, and how many seconds they
    // spoke (0 for typed words). Task 3's page starts its note with them.
    private val momentWords: MutableState<String> = mutableStateOf("")
    private val momentSeconds: MutableState<Int> = mutableStateOf(0)

    // Gallito's mood, for the window's one Gallito: the shown page writes it (with SideEffect) each time it is drawn.
    private val gallitoMood: MutableState<GallitoMood> = mutableStateOf(GallitoMood.IDLE)

    // The shown page's own back action, set by a page with several steps (see PageBack.kt).
    private val pageBack: PageBack = PageBack()

    // The back callback that is registered now (Android 13 and later), or null while Today is shown.
    private var backCallback: OnBackInvokedCallback? = null

    // Whether the daily reminder is on (saved), whether the phone refused the permission, and the reminder time.
    private val notificationsOn: MutableState<Boolean> = mutableStateOf(false)
    private val notificationsBlocked: MutableState<Boolean> = mutableStateOf(false)
    private val reminderHour: MutableState<Int> = mutableStateOf(9)
    private val reminderMinute: MutableState<Int> = mutableStateOf(0)

    private val reminderPrefs: SharedPreferences by lazy {
        getSharedPreferences("reminder", Context.MODE_PRIVATE)
    }

    // Runs once when the window is made. The manifest says the window handles rotation, dark mode and the other
    // changes of the phone itself, so it is never made again while the app runs and the demo keeps its place.
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= ANDROID_13) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }
        scheduleDailyCheckIn(this)
        // this is for testing
        androidx.work.WorkManager.getInstance(this)
            .enqueue(androidx.work.OneTimeWorkRequestBuilder<CheckInWorker>().build())

        // Gallito's calm clip starts being read at once, in the background, while the window gets ready.
        readGallitoAhead(this)
        // The stories read the lines they show from the app's words, in the phone's language (stories/StoryWords.kt).
        useStoryResources(this)
        drawBehindSystemBars()
        composeHost.start(this, savedInstanceState) {
            WholeWindow()
        }
        holdFirstFrame()
    }

    // The window's first frame waits until Gallito's calm clip is read (at most GALLITO_WAIT_MS), so Today's first
    // frame already shows him instead of the page without him. Meanwhile the phone keeps showing the app's starting
    // screen, as it does for any app until its first frame. Android asks before each frame is drawn whether to draw it
    // (OnPreDrawListener): the answer is "not yet" (false) until the clip is read or the time is over, then "yes"
    // (true), and the question is not asked again.
    private fun holdFirstFrame() {
        val startedAt: Long = SystemClock.uptimeMillis()
        val content: View = findViewById(android.R.id.content)
        val listener: ViewTreeObserver.OnPreDrawListener = object : ViewTreeObserver.OnPreDrawListener {
            override fun onPreDraw(): Boolean {
                val waited: Long = SystemClock.uptimeMillis() - startedAt
                if (!gallitoReady() && waited < GALLITO_WAIT_MS) {
                    return false
                }
                content.viewTreeObserver.removeOnPreDrawListener(this)
                return true
            }
        }
        content.viewTreeObserver.addOnPreDrawListener(listener)
    }

    // The app draws behind the status bar and the navigation bar on every Android version: the stage's sky runs up
    // behind the status bar, and each page's card keeps clear of the bars (ui/StageCard.kt). Android 15 and later
    // always do this for an app that targets them, which is why the call is marked old ("deprecated") there; Android 12
    // to 14 still need it.
    @Suppress("DEPRECATION")
    private fun drawBehindSystemBars() {
        window.setDecorFitsSystemWindows(false)
    }

    // The window's later steps, told to Compose so it draws only while the window is shown.
    override fun onStart() {
        super.onStart()
        composeHost.moved(Lifecycle.Event.ON_START)
    }

    override fun onResume() {
        super.onResume()
        composeHost.moved(Lifecycle.Event.ON_RESUME)
    }

    override fun onPause() {
        composeHost.moved(Lifecycle.Event.ON_PAUSE)
        super.onPause()
    }

    override fun onStop() {
        composeHost.moved(Lifecycle.Event.ON_STOP)
        super.onStop()
    }

    override fun onDestroy() {
        composeHost.moved(Lifecycle.Event.ON_DESTROY)
        super.onDestroy()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        composeHost.save(outState)
    }

    // The back gesture on Android 12 (Android 13 and later use the back callback, see updateBackCallback): from any
    // other page it goes back (goBack); on Today it leaves the app as usual.
    @Deprecated("Android 13 and later use the back callback (updateBackCallback).")
    @Suppress("DEPRECATION")
    override fun onBackPressed() {
        if (shownPage.value != Page.TODAY) {
            goBack()
        } else {
            super.onBackPressed()
        }
    }

    /** Shows [page], with the page change. The old page's own back action goes with it. */
    private fun openPage(page: Page) {
        if (shownPage.value == Page.TODAY && page != Page.TODAY) {
            todayLeft.value = true
        }
        pageBack.clear()
        shownPage.value = page
        updateBackCallback()
    }

    /**
     * Back (the back gesture, or the back key of a page's header): one step back inside the page while the page has
     * its own back action, else back to Today.
     */
    private fun goBack() {
        val handledByPage: Boolean = pageBack.runPageAction()
        if (handledByPage) {
            return
        }
        // Back out of Settings or Task 2 leaves them early: the notification waits again on Today. Back out of the
        // check-in does not bring it.
        val leaving: Page = shownPage.value
        if (leaving == Page.SETTINGS || leaving == Page.TASK2) {
            goToTodayWithCard()
        } else {
            goToToday()
        }
    }

    /**
     * Goes straight back to Today, the page every other page was opened from, whatever step the page is on. The
     * notification "1 new card" does not come again (after a check-in, today's new check mark stays in view).
     */
    private fun goToToday() {
        openPage(Page.TODAY)
    }

    /**
     * Goes back to Today with the notification "1 new card" waiting again (it slides down a moment after Today
     * appears), so Task 2 can start from it once more: on leaving Settings, and on Task 2's early end "Not today".
     */
    private fun goToTodayWithCard() {
        newCardWaiting.value = true
        openPage(Page.TODAY)
    }

    /**
     * The terminate key over a task's card (the X at the top left): straight back to Today, whatever step the task is
     * on, like Back on the task's first step (leaving Task 2 early brings the notification again).
     */
    private fun terminateTask() {
        if (shownPage.value == Page.TASK2) {
            goToTodayWithCard()
        } else {
            goToToday()
        }
    }

    /** Opens Settings, on its place profile when [onPlaceProfile] is true, else on its first page. */
    private fun openSettings(onPlaceProfile: Boolean) {
        settingsOnPlaceProfile.value = onPlaceProfile
        openPage(Page.SETTINGS)
    }

    /** Takes nothing; gives back true when the gym is saved and the place profile is on (Today shows its chip). */
    private fun hasPlace(): Boolean {
        return placeAdded.value && placeCardsOn.value
    }

    /**
     * Opens the learner's place (Today's chip or "Add a place", or the notification "1 new card"): the visit to the
     * gym once it is saved, else Settings' place profile, where Task 2 starts. The waiting notification is opened too.
     */
    private fun openPlace() {
        newCardWaiting.value = false
        if (hasPlace()) {
            openPage(Page.TASK2)
        } else {
            openSettings(onPlaceProfile = true)
        }
    }

    /**
     * Today's "Start check-in": the check-in's Tell (on the Task 1 page), with "Coming up" chosen. A notification
     * "1 new card" still waiting from the app's start is put away, so it does not cover today's new check mark when
     * the learner comes back to Today (leaving Settings brings it again).
     */
    private fun startCheckIn() {
        // Put away the waiting notification.
        newCardWaiting.value = false
        // Open Tell with "Coming up" chosen.
        tellOnMissedMoment.value = false
        openPage(Page.TASK1)
    }

    /**
     * The learner told a missed moment on Tell ("Couldn't say it"): [words] and how many [seconds] they spoke. Task 3's
     * page goes on with them (it fades in, inside the same card, see ScreenChange).
     */
    private fun tellMoment(words: String, seconds: Int) {
        momentWords.value = words
        momentSeconds.value = seconds
        openPage(Page.TASK3)
    }

    private fun finishCheckIn() {
        checkedInToday.value = true
        phraseUses.value = phraseUses.value + 1
    }

    /** Back from Task 3's page to the check-in's Tell, with "Couldn't say it" still chosen. */
    private fun backToTell() {
        tellOnMissedMoment.value = true
        openPage(Page.TASK1)
    }

    /** "Save this place" (Where you are): the gym is saved, its notification waits, and Today shows its chip. */
    private fun arriveAtGym() {
        placeAdded.value = true
        goToTodayWithCard()
    }

    // Android 13 and later: while a page other than Today is shown, the back gesture comes to the app (goBack); on
    // Today no callback is registered, so the phone leaves the app with its own back animation. The callback has the
    // usual priority (PRIORITY_DEFAULT), so the keyboard's own callback, which the keyboard adds while it is open,
    // comes first: as in the old app and in Android, the first Back closes the keyboard (Tell's "Type instead", "Not
    // quite", Task 3's Edit) and the next Back goes one step back. Back never does nothing: when no keyboard is open,
    // it reaches this callback. (Android 12 gives Back to an open keyboard first by itself, before onBackPressed.)
    private fun updateBackCallback() {
        if (Build.VERSION.SDK_INT < ANDROID_13) {
            return
        }
        val wantsBack: Boolean = shownPage.value != Page.TODAY
        val registered: OnBackInvokedCallback? = backCallback
        if (wantsBack && registered == null) {
            val callback: OnBackInvokedCallback = OnBackInvokedCallback {
                goBack()
            }
            onBackInvokedDispatcher.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT, callback)
            backCallback = callback
        } else if (!wantsBack && registered != null) {
            onBackInvokedDispatcher.unregisterOnBackInvokedCallback(registered)
            backCallback = null
        }
    }

    // The whole window: the chosen theme, the window's one Gallito over the living stage, the sky keys of the shown
    // page, and the shown page's card on the stage.
    @Composable
    private fun WholeWindow() {
        // Gallito's stage for the whole window, made once: the shown page's card marks his perch on it.
        val gallito: GallitoStage = rememberGallitoStage()
        AppTheme(choice = themeChoice.value) {
            // The status bar's and the navigation bar's icons: dark on a light theme, light on a dark one.
            SystemBarIcons(window = window)
            // The theme's page color behind everything, also behind the system bars.
            WindowBackground {
                WindowGallito(gallito = gallito) {
                    StageFrame(
                        hero = shownPage.value == Page.TODAY,
                        startKey = startKeyOf(shownPage.value),
                        endKey = endKeyOf(shownPage.value),
                    ) {
                        ScreenChange(page = shownPage.value) { drawn: Page ->
                            PageOnStage(drawn = drawn, gallito = gallito)
                        }
                    }
                }
            }
        }
    }

    // The window's one Gallito, drawn over [content] on [gallito]'s stage, in the mood the shown page wrote. Only this
    // part is drawn again when his mood changes.
    @Composable
    private fun WindowGallito(gallito: GallitoStage, content: @Composable () -> Unit) {
        GallitoPage(stage = gallito, mood = gallitoMood.value, modifier = Modifier.fillMaxSize()) {
            content()
        }
    }

    // One page while the screen change draws it ([drawn]). The shown page gets the window's Gallito: its card marks
    // his perch on [gallito] and it writes his mood. A page that is leaving gets a stage and a mood holder nobody
    // reads, so its card and keys no longer move him.
    @Composable
    private fun PageOnStage(drawn: Page, gallito: GallitoStage) {
        val unusedStage: GallitoStage = rememberGallitoStage()
        val unusedMood: MutableState<GallitoMood> = remember { mutableStateOf(GallitoMood.IDLE) }

        // Which stage and mood holder the page gets: the window's while it is the shown page, else the unused ones.
        var pageStage: GallitoStage = unusedStage
        var pageMood: MutableState<GallitoMood> = unusedMood
        if (drawn == shownPage.value) {
            pageStage = gallito
            pageMood = gallitoMood
        }

        // One call in one place: Compose keeps the page's state (its step, its words) when it stops being the shown
        // page, so the card that leaves shows what the learner saw, not a fresh start. (Two calls in an if and an
        // else would be two different places for Compose, and the page would start again from its first step.)
        ShowPage(page = drawn, gallito = pageStage, mood = pageMood)
    }

    // The round key over the sky at the top left for [page]: the terminate key on a task page, else none.
    private fun startKeyOf(page: Page): (@Composable () -> Unit)? {
        if (page == Page.TASK1 || page == Page.TASK2 || page == Page.TASK3) {
            return {
                RoundKey(
                    icon = R.drawable.ic_close,
                    description = stringResource(R.string.ui_terminate),
                    onTap = { terminateTask() },
                )
            }
        }
        return null
    }

    // The round key over the sky at the top right for [page]: the Settings key on Today, else none.
    private fun endKeyOf(page: Page): (@Composable () -> Unit)? {
        if (page == Page.TODAY) {
            return {
                RoundKey(
                    icon = R.drawable.ic_tune,
                    description = stringResource(R.string.settings_title),
                    onTap = { openSettings(onPlaceProfile = false) },
                )
            }
        }
        return null
    }
    private fun hasNotificationPermission(): Boolean {
        if (Build.VERSION.SDK_INT < ANDROID_13) {
            return true
        }
        return checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    }

    // Reads the saved reminder. It counts as on only while the phone allows notifications.
    private fun loadReminder() {
        reminderHour.value = reminderPrefs.getInt("hour", 9)
        reminderMinute.value = reminderPrefs.getInt("minute", 0)
        notificationsOn.value = reminderPrefs.getBoolean("on", false) && hasNotificationPermission()
        if (notificationsOn.value) {
            notificationsBlocked.value = false
        }
    }

    // The switch: turning on asks for the permission when it is missing; turning off cancels the reminder.
    private fun setNotifications(on: Boolean) {
        if (!on) {
            notificationsOn.value = false
            reminderPrefs.edit().putBoolean("on", false).apply()
            cancelDailyCheckIn(this)
        } else if (hasNotificationPermission()) {
            enableReminder()
        } else {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), REQUEST_NOTIFICATIONS)
        }
    }

    private fun enableReminder() {
        notificationsOn.value = true
        notificationsBlocked.value = false
        reminderPrefs.edit().putBoolean("on", true).apply()
        scheduleDailyCheckIn(this, reminderHour.value, reminderMinute.value)
    }

    private fun setReminderTime(hour: Int, minute: Int) {
        reminderHour.value = hour
        reminderMinute.value = minute
        reminderPrefs.edit().putInt("hour", hour).putInt("minute", minute).apply()
        if (notificationsOn.value) {
            scheduleDailyCheckIn(this, hour, minute)
        }
    }

    private fun openPhoneNotificationSettings() {
        val intent: Intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
        startActivity(intent)
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray,
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode != REQUEST_NOTIFICATIONS) {
            return
        }
        if (grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) {
            enableReminder()
        } else {
            notificationsBlocked.value = true
        }
    }
    // The page switch: one `when` over the pages. Each page gets what it shows and what its taps do, Gallito's stage
    // ([gallito]) and his mood holder ([mood]). A task page also gets the PageBack (Back inside the page), onBack
    // (Back, as the back gesture) and onLeave (straight to Today, for the key that finishes the task); Task 2 also gets
    // onNotToday, its early end.
    @Composable
    private fun ShowPage(page: Page, gallito: GallitoStage, mood: MutableState<GallitoMood>) {
        when (page) {
            Page.TODAY -> TodayPage(
                gallito = gallito,
                gallitoMood = mood,
                firstVisit = !todayLeft.value,
                placeAdded = hasPlace(),
                placePracticed = placePracticed.value,
                checkedInToday = checkedInToday.value,
                phraseUses = phraseUses.value,
                cardWaiting = newCardWaiting.value,
                onStartCheckIn = { startCheckIn() },
                onOpenPlace = { openPlace() },
                onDismissCard = { newCardWaiting.value = false },
            )
            Page.SETTINGS -> SettingsPage(
                gallito = gallito,
                gallitoMood = mood,
                pageBack = pageBack,
                openOnPlaceProfile = settingsOnPlaceProfile.value,
                chosen = themeChoice.value,
                onChoose = { choice: ThemeChoice -> themeChoice.value = choice },
                placeCardsOn = placeCardsOn.value,
                placeSaved = placeAdded.value,
                onPlaceCardsChange = { on: Boolean -> placeCardsOn.value = on },
                onPlaceSaved = { arriveAtGym() },
                onBack = { goBack() },
                onLeave = { goToTodayWithCard() },
                notificationsOn = notificationsOn.value,
                notificationsBlocked = notificationsBlocked.value,
                reminderHour = reminderHour.value,
                reminderMinute = reminderMinute.value,
                onNotificationsChange = { on: Boolean -> setNotifications(on) },
                onReminderTime = { hour: Int, minute: Int -> setReminderTime(hour, minute) },
                onOpenPhoneSettings = { openPhoneNotificationSettings() },
            )
            Page.TASK1 -> Task1Page(
                gallito = gallito,
                gallitoMood = mood,
                pageBack = pageBack,
                startOnMissedMoment = tellOnMissedMoment.value,
                onMomentTold = { words: String, seconds: Int -> tellMoment(words, seconds) },
                onCheckedIn = { finishCheckIn() },
                onBack = { goBack() },
                onLeave = { goToToday() },
            )
            Page.TASK2 -> Task2Page(
                gallito = gallito,
                gallitoMood = mood,
                pageBack = pageBack,
                onBack = { goBack() },
                onNotToday = { goToTodayWithCard() },
                onLeave = {
                    placePracticed.value = true
                    goToToday()
                },
            )
            Page.TASK3 -> Task3Page(
                gallito = gallito,
                gallitoMood = mood,
                pageBack = pageBack,
                toldWords = momentWords.value,
                toldSeconds = momentSeconds.value,
                onBackToTell = { backToTell() },
                onCheckedIn = { finishCheckIn() },
                onPhraseUsed = { },
                onBack = { goBack() },
                onLeave = { goToToday() },
            )
        }
    }
}

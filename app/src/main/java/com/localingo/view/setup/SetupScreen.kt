package com.localingo.view.setup

// SetupScreen.kt
//
// What this file does: it draws the setup, "How should Gallito think?": the models to download, the question about
// the internet, the key of the online writer, the downloads and the end. Each page is its own class (ModelsPage,
// InternetPage, KeyPage, DownloadsPage, DonePage) that shows itself while the state is on it; the screen only gives the
// state to the five, scrolls to the top when the page changes and sends the back gesture to the presenter. It decides
// nothing: what is offered, what was refused and how far a download is are all in the state.
//
// How it fits: the app shell's ScreenFactory makes it for Route.Setup with the SetupPresenter (its SetupActions). Its
// layout is setup_screen.xml, which holds the five pages.

import android.content.Context
import android.view.View
import android.widget.ScrollView
import com.localingo.R
import com.localingo.controller.setup.SetupActions
import com.localingo.controller.setup.SetupPage
import com.localingo.controller.setup.SetupState
import com.localingo.view.core.Screen

/** The setup screen in the window [context]; [actions] is what a tap calls. */
class SetupScreen(context: Context, private val actions: SetupActions) : Screen<SetupState>(context) {

    override val root: View = View.inflate(context, R.layout.setup_screen, null)

    private val scroll: ScrollView = root.findViewById(R.id.setup_scroll)
    private val models: ModelsPage = ModelsPage(root, context, actions)
    private val internet: InternetPage = InternetPage(root, context, actions)
    private val key: KeyPage = KeyPage(root, context, actions)
    private val downloads: DownloadsPage = DownloadsPage(root, context, actions)
    private val done: DonePage = DonePage(root, actions)

    // Purely visual memory: the page shown last (to scroll to the top when it changes) and the state last drawn (for
    // the back gesture).
    private var shownPage: SetupPage? = null
    private var last: SetupState? = null

    override fun render(state: SetupState) {
        last = state
        models.render(state)
        internet.render(state)
        key.render(state)
        downloads.render(state)
        done.render(state)
        if (shownPage != state.page) {
            scroll.scrollTo(0, 0)
            shownPage = state.page
        }
    }

    // Back goes one page back, except from the models page and the end, where the app's own back leaves the screen.
    override fun canGoBack(): Boolean {
        val state = last
        if (state == null) {
            return false
        }
        return state.page != SetupPage.MODELS && state.page != SetupPage.DONE
    }

    override fun onBack(): Boolean {
        if (!canGoBack()) {
            return false
        }
        actions.back()
        return true
    }
}

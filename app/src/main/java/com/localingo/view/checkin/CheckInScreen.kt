package com.localingo.view.checkin

// CheckInScreen.kt
//
// What this file does: it draws the check-in. It shows a CheckInState as one page at a time, the page the state names:
// the question (AskPage), Gallito's follow-up question (FollowUpPage), what Gallito understood (FocusPage), the
// practice conversation (ConversationPage), the translation when it waits (TranslationPage), Gallito thinking while a
// step runs (ThinkingPage), a message with a way on (MessagePage), or the finished check-in (DonePage). The pages are
// made once and only shown or hidden, so the text being typed survives every redraw. "Start over" is offered at the top
// right of the page's header on the pages where the learner decides (the confirmations and a problem) and asks first. The reason question is left by
// the back gesture before the screen is. It decides nothing.
//
// How it fits: the app's screen factory makes one for the check-in route, with the route's mode, and connects it to
// the CheckInPresenter. Its layout is checkin_screen.xml, which holds the frame for the pages.

import android.app.Dialog
import android.content.Context
import android.view.View
import android.widget.FrameLayout
import com.localingo.R
import com.localingo.ai.framework.StepId
import com.localingo.controller.checkin.CheckInActions
import com.localingo.controller.checkin.CheckInState
import com.localingo.controller.checkin.InputBar
import com.localingo.controller.core.CheckInMode
import com.localingo.view.core.GallitoHint
import com.localingo.view.core.Screen
import com.localingo.view.ui.AppHeader
import com.localingo.view.ui.Dialogs

/** The check-in screen of the window [context], calling [actions]; [mode] is how the check-in was opened. */
class CheckInScreen(
    context: Context,
    private val actions: CheckInActions,
    mode: CheckInMode,
) : Screen<CheckInState>(context) {

    override val root: View = View.inflate(context, R.layout.checkin_screen, null)

    // 1. The pages, made once, and the "Start over" bar under them.
    private val ask: AskPage = AskPage(context, actions, mode)
    private val followUp: FollowUpPage = FollowUpPage(context, actions)
    private val focus: FocusPage = FocusPage(context, actions)
    private val conversation: ConversationPage = ConversationPage(context, actions)
    private val translation: TranslationPage = TranslationPage(context, actions)
    private val thinking: ThinkingPage = ThinkingPage(context, actions)
    private val message: MessagePage = MessagePage(context, actions)
    private val done: DonePage = DonePage(context, actions)

    // Gallito's hints, one for the main key of each page where the learner acts: the
    // microphone or Send on the question, the yes of the focus and of the talk, and the done page's main key.
    private val askSend: View = ask.root.findViewById(R.id.ask_send)
    private val askMic: View = ask.root.findViewById<View>(R.id.ask_mic).findViewById(R.id.mic_button)
    private val focusYes: View = focus.root.findViewById(R.id.focus_build)
    private val talkYes: View = conversation.root.findViewById(R.id.conversation_yes)
    private val doneSee: View = done.root.findViewById(R.id.done_see_main)
    private val hints: List<Pair<View, GallitoHint>> = listOf(
        Pair(askSend, GallitoHint(askSend, "checkin.ask")),
        Pair(askMic, GallitoHint(askMic, "checkin.ask")),
        Pair(focusYes, GallitoHint(focusYes, "checkin.focus")),
        Pair(talkYes, GallitoHint(talkYes, "checkin.talk")),
        Pair(doneSee, GallitoHint(doneSee, "checkin.done")),
    )
    private val pages: List<View> = listOf(ask.root, followUp.root, focus.root, conversation.root, translation.root,
        thinking.root, message.root, done.root)

    // Purely visual memory: the "Start over" question while it is open, and the last state (for the back gesture).
    private var dialog: Dialog? = null
    private var last: CheckInState? = null

    init {
        // Every page fills the frame; only one is visible at a time.
        val frame: FrameLayout = root.findViewById(R.id.checkin_pages)
        for (page in pages) {
            frame.addView(page, FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
        }
    }

    /** 3. Draws [state]: shows the page it names and fills that page. */
    override fun render(state: CheckInState) {
        last = state
        val bar = state.bar
        val shown = pageFor(state)
        for (page in pages) {
            if (page === shown) {
                page.visibility = View.VISIBLE
            } else {
                page.visibility = View.GONE
            }
        }
        // The screen stays on while a step runs, so a step that takes minutes is not cut short by the phone going to
        // sleep (Android drops the flag when the screen is left).
        root.keepScreenOn = state.busy != null
        // The thinking page is always told, so its seconds stop when nothing runs.
        thinking.show(state)
        if (shown === ask.root) {
            ask.show(state)
        } else if (shown === focus.root) {
            focus.show(state)
        } else if (shown === conversation.root) {
            conversation.show(state)
        } else if (shown === translation.root) {
            translation.show(state)
        } else if (shown === message.root) {
            message.show(state)
        } else if (shown === done.root) {
            done.show(state)
        } else if (shown === followUp.root) {
            followUp.show(state)
        }
        // Each hint's need: its key is on the page that is shown, nothing runs, and no reason sheet is open.
        val calm = state.busy == null && bar !is InputBar.Reason
        for (entry in hints) {
            val key = entry.first
            val onShownPage = key.rootView != null && pageOf(key) === shown
            entry.second.update(calm && onShownPage && shownChain(key))
        }

        // "Start over" is offered only where the learner decides: the confirmation pages and the problem page, never while Gallito works. It goes while the reason sheet is open: the
        // sheet has its own ways out.
        val confirming = shown === focus.root || shown === conversation.root || shown === translation.root
        val deciding = (confirming || bar is InputBar.Problem) && bar !is InputBar.Reason
        // It sits at the top right of the page's header (the chosen design).
        val header = shown.findViewById<AppHeader>(headerIdOf(shown))
        if (header != null) {
            if (state.canStartOver && deciding) {
                showHeaderAction(header, context, context.getString(R.string.checkin_start_over), true,
                    { actions.askStartOver() })
            } else if (shown === ask.root && ask.skipOffered) {
                // The first page's "Skip for today" sits in the same place, as a quiet action.
                showHeaderAction(header, context, context.getString(R.string.checkin_skip), false,
                    { actions.nothingToday() })
            } else {
                showHeaderAction(header, context, null, false, {})
            }
        }
        renderQuestion(state.startOverAsked)
    }

    // The id of the header (an AppHeader) inside the page [page].
    private fun headerIdOf(page: View): Int {
        if (page === ask.root) {
            return R.id.ask_header
        }
        if (page === followUp.root) {
            return R.id.follow_header
        }
        if (page === focus.root) {
            return R.id.focus_header
        }
        if (page === conversation.root) {
            return R.id.conversation_header
        }
        if (page === translation.root) {
            return R.id.translation_header
        }
        if (page === thinking.root) {
            return R.id.thinking_header
        }
        if (page === message.root) {
            return R.id.message_header
        }
        return R.id.done_header
    }

    // The page [state] names: thinking while a step runs; the result's page while it waits (or the learner says what
    // is different); the question page for typing or a win; the done page; the follow-up question; else
    // the message page.
    private fun pageFor(state: CheckInState): View {
        val bar = state.bar
        if (state.busy != null) {
            return thinking.root
        }
        var deciding: StepId? = null
        if (bar is InputBar.Confirm) {
            deciding = bar.step
        } else if (bar is InputBar.Reason) {
            deciding = bar.step
        }
        if (deciding != null) {
            if (deciding == StepId.UNDERSTAND) {
                return focus.root
            }
            if (deciding == StepId.TRANSLATE) {
                return translation.root
            }
            return conversation.root
        }
        if (bar is InputBar.Typing || bar is InputBar.Win) {
            return ask.root
        }
        if (bar is InputBar.Done) {
            return done.root
        }
        if (bar is InputBar.FollowUp) {
            return followUp.root
        }
        return message.root
    }

    // "Start over" asks first: the question is open while [asking] is true, and closed otherwise.
    private fun renderQuestion(asking: Boolean) {
        if (!asking) {
            closeQuestion()
            return
        }
        if (dialog != null) {
            return
        }
        dialog = Dialogs.confirm(
            context,
            context.getString(R.string.checkin_start_over_confirm),
            context.getString(R.string.action_yes),
            context.getString(R.string.action_no),
            {
                dialog = null
                actions.startOver()
            },
            {
                dialog = null
                actions.cancelStartOver()
            },
            true,
        )
    }

    // Closes the "Start over" question, if it is open.
    private fun closeQuestion() {
        val open = dialog
        if (open != null) {
            open.dismiss()
        }
        dialog = null
    }

    // The back gesture is the screen's while the reason question is open.
    override fun canGoBack(): Boolean {
        val shown = last
        return shown != null && shown.bar is InputBar.Reason
    }

    // The back gesture leaves the reason question first.
    override fun onBack(): Boolean {
        if (canGoBack()) {
            actions.cancelReason()
            return true
        }
        return false
    }

    // The screen is hidden for good: the counters stop, the question closes and Gallito's hints go.
    override fun onHidden() {
        thinking.stop()
        message.stop()
        closeQuestion()
        for (entry in hints) {
            entry.second.stop()
        }
    }

    // The page (one of pages) that holds [view].
    private fun pageOf(view: View): View? {
        var current: View? = view
        while (current != null) {
            if (current in pages) {
                return current
            }
            val parent = current.parent
            current = if (parent is View) parent else null
        }
        return null
    }

    // True when [view] and every parent up to its page are visible (not GONE or INVISIBLE).
    private fun shownChain(view: View): Boolean {
        var current: View? = view
        while (current != null) {
            if (current.visibility != View.VISIBLE) {
                return false
            }
            if (current in pages) {
                return true
            }
            val parent = current.parent
            current = if (parent is View) parent else null
        }
        return false
    }
}

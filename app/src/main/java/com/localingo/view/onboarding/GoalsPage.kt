package com.localingo.view.onboarding

// GoalsPage.kt
//
// What this file does: it draws the third page of the first launch, which is also the second page of "Add a
// language": the goals as chips (the suggested ones, then the learner's own; a chosen one has a check mark, and a tap
// chooses it or takes it off), a box for a goal of the learner's own, and the learner's role (with common roles as
// chips that fill its box) and where (asked once, so hidden when a language is added). It decides nothing.
//
// How it fits: OnboardingScreen makes it and gives it every state. Its views are in onboarding_goals.xml; the
// suggested goals are the word list onboarding_goals and the common roles role_choices, both in the learner's own
// language (OwnWords.kt).

import android.content.Context
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import com.localingo.R
import com.localingo.controller.onboarding.OnboardingActions
import com.localingo.controller.onboarding.OnboardingPage
import com.localingo.controller.onboarding.OnboardingState
import com.localingo.view.ui.AppHeader
import com.localingo.view.ui.ChipRow
import com.localingo.view.core.ownWords

/** The goals page of the first-launch screen [screen], in the window [context]. */
class GoalsPage(screen: View, private val context: Context, private val actions: OnboardingActions) {

    private val page: View = screen.findViewById(R.id.onboarding_goals)
    private val header: AppHeader = screen.findViewById(R.id.onboarding_goals_header)
    private val goalsBlock: View = screen.findViewById(R.id.onboarding_goals_block)
    private val roleBlock: View = screen.findViewById(R.id.onboarding_role_block)
    private val finish: Button = screen.findViewById(R.id.onboarding_finish)
    private val chips: ChipRow = screen.findViewById(R.id.onboarding_goal_chips)
    private val goalOwn: EditText = screen.findViewById(R.id.onboarding_goal_own)
    private val role: EditText = screen.findViewById(R.id.onboarding_role)
    private val roleChips: ChipRow = screen.findViewById(R.id.onboarding_role_chips)
    private val where: EditText = screen.findViewById(R.id.onboarding_where)
    private val goalError: TextView = screen.findViewById(R.id.onboarding_goal_error)
    private val roleError: TextView = screen.findViewById(R.id.onboarding_role_error)
    private val whereError: TextView = screen.findViewById(R.id.onboarding_where_error)

    // The state last drawn: the Add button needs to know whether the presenter refused the goal.
    private var last: OnboardingState? = null

    // The own language the role chips were last drawn in (null: not drawn yet).
    private var rolesLanguage: String? = null

    // Purely visual memory: the page asks one question at a time: true while it asks for the
    // learner's role, after the goals (the first launch only).
    private var askingRole: Boolean = false

    init {
        screen.findViewById<Button>(R.id.onboarding_goal_add).setOnClickListener({
            // The presenter draws the new state before addGoal returns, so "last" already says whether the goal was
            // accepted. An accepted goal is in the chips now, so the box is emptied; a refused one stays to be fixed.
            actions.addGoal(goalOwn.text.toString())
            val state = last
            if (state == null || state.goalError == null) {
                goalOwn.setText("")
            }
        })
        finish.setOnClickListener({
            val state = last
            if (state != null && !state.addingLanguage && !askingRole) {
                // The goals are chosen: the page asks for the role (the presenter checks everything at Finish).
                askingRole = true
                render(state)
            } else {
                actions.finish(goalOwn.text.toString(), role.text.toString(), where.text.toString())
            }
        })
        screen.findViewById<Button>(R.id.onboarding_goals_back).setOnClickListener({
            if (!back()) {
                actions.back()
            }
        })
    }

    /**
     * Goes back to the goals when the page asks for the role. Returns true when it did, false when the page has no
     * question before (the screen then goes to the page before).
     */
    fun back(): Boolean {
        val state = last
        if (state == null || state.page != OnboardingPage.GOALS || !askingRole) {
            return false
        }
        askingRole = false
        render(state)
        return true
    }

    /** Shows the page while the state is on it, draws the goal chips and says what is wrong. */
    fun render(state: OnboardingState) {
        last = state
        if (state.page == OnboardingPage.GOALS) {
            page.visibility = View.VISIBLE
        } else {
            page.visibility = View.GONE
        }
        // One question at a time: the goals, then the role (asked again when the presenter says the goal is wrong, the
        // goals). Adding a language asks no role (who the learner is stays). The main button says Next until the last
        // question, then Finish; the header's bar counts the questions (see LanguagesPage).
        if (state.page != OnboardingPage.GOALS || state.addingLanguage) {
            askingRole = false
        }
        if (state.goalError != null) {
            askingRole = false
        }
        if (askingRole) {
            goalsBlock.visibility = View.GONE
            roleBlock.visibility = View.VISIBLE
            header.show(null, context.getString(R.string.onboarding_role_title), null, 4, 4)
            finish.setText(R.string.onboarding_finish)
        } else {
            goalsBlock.visibility = View.VISIBLE
            roleBlock.visibility = View.GONE
            if (state.addingLanguage) {
                header.show(context.getString(R.string.addlanguage_title),
                    context.getString(R.string.onboarding_goals_title), null, 2, 2)
                finish.setText(R.string.onboarding_finish)
            } else {
                header.show(null, context.getString(R.string.onboarding_goals_title), null, 3, 4)
                finish.setText(R.string.onboarding_next)
            }
        }

        // Common roles over the role box, in the learner's own language: a tap chooses that role at once; it is saved with the
        // rest at Finish, and the learner can still change it in the box. Drawn again only when the language changes.
        if (rolesLanguage != state.own) {
            rolesLanguage = state.own
            val roles = ownWords(context, R.array.role_choices, state.own)
            roleChips.showChips(roles, null, { index ->
                role.setText(roles[index])
                role.setSelection(role.text.length)
            })
        }

        // The suggested goals in the learner's own language, then the goals the learner wrote, all as chips; a chosen
        // one is drawn as chosen.
        val suggestions = ownWords(context, R.array.onboarding_goals, state.own)
        val all = ArrayList<String>(suggestions)
        for (goal in state.goals) {
            if (!suggestions.contains(goal)) {
                all.add(goal)
            }
        }
        val chosen = LinkedHashSet<Int>()
        for (index in all.indices) {
            if (state.goals.contains(all[index])) {
                chosen.add(index)
            }
        }
        chips.showChoices(all, chosen, { index -> actions.toggleGoal(all[index]) })

        showProblem(goalError, state.goalError, goal = true)
        showProblem(roleError, state.roleError)
        showProblem(whereError, state.whereError)
    }
}

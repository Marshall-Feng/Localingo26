package com.localingo.view.core

// ScreenFactory.kt
//
// What this file does: it makes the screen for a route, paired with the route's presenter (shown, Screen.kt).
//
// How it fits: ScreenHost asks it for the screen of the navigator's current route; the presenter comes from the app
// services (AppServices.presenter, ScreenPresenters.kt). The "when" has no "else": a new route does not compile until
// it is given a screen here.

import android.content.Context
import com.localingo.controller.checkin.CheckInPresenter
import com.localingo.controller.core.AppServices
import com.localingo.controller.core.Route
import com.localingo.controller.dev.DevPresenter
import com.localingo.controller.mydata.MyDataPresenter
import com.localingo.controller.onboarding.OnboardingPresenter
import com.localingo.controller.place.PlacePracticePresenter
import com.localingo.controller.place.PlaceProfilePresenter
import com.localingo.controller.phrases.NewPhrasesPresenter
import com.localingo.controller.practice.PracticePresenter
import com.localingo.controller.review.ReviewPresenter
import com.localingo.controller.review.ReviewRoundPresenter
import com.localingo.controller.settings.SettingsPresenter
import com.localingo.controller.setup.SetupPresenter
import com.localingo.controller.today.TodayPresenter
import com.localingo.view.checkin.CheckInScreen
import com.localingo.view.dev.DeveloperScreen
import com.localingo.view.mydata.MyDataScreen
import com.localingo.view.onboarding.OnboardingScreen
import com.localingo.view.phrases.NewPhrasesScreen
import com.localingo.view.place.PlacePracticeScreen
import com.localingo.view.place.PlaceProfileScreen
import com.localingo.view.practice.PracticeScreen
import com.localingo.view.review.ReviewRoundScreen
import com.localingo.view.review.ReviewScreen
import com.localingo.view.settings.SettingsScreen
import com.localingo.view.setup.SetupScreen
import com.localingo.view.today.TodayScreen

/** Makes the screens of the window [context], with the presenters of [services]. */
class ScreenFactory(private val context: Context, private val services: AppServices) {

    /**
     * The screen for [route], not yet connected to its presenter (see ShownScreen.attach). Each presenter is the
     * route's own ("as" names its class, which the route table of ScreenPresenters.kt gives).
     */
    fun create(route: Route): ShownScreen {
        return when (route) {
            Route.Today -> {
                val presenter = services.presenter(route) as TodayPresenter
                shown(TodayScreen(context, presenter), presenter)
            }
            is Route.CheckIn -> {
                val presenter = services.presenter(route) as CheckInPresenter
                shown(CheckInScreen(context, presenter, route.mode), presenter)
            }
            is Route.NewPhrases -> {
                val presenter = services.presenter(route) as NewPhrasesPresenter
                shown(NewPhrasesScreen(context, presenter), presenter)
            }
            is Route.Practice -> {
                val presenter = services.presenter(route) as PracticePresenter
                shown(PracticeScreen(context, presenter), presenter)
            }
            // The places: one kind of place's phrases, and the place profile.
            is Route.PlacePractice -> {
                val presenter = services.presenter(route) as PlacePracticePresenter
                shown(PlacePracticeScreen(context, presenter), presenter)
            }
            Route.PlaceProfile -> {
                val presenter = services.presenter(route) as PlaceProfilePresenter
                shown(PlaceProfileScreen(context, presenter), presenter)
            }
            Route.Review -> {
                val presenter = services.presenter(route) as ReviewPresenter
                shown(ReviewScreen(context, presenter), presenter)
            }
            Route.ReviewRound -> {
                val presenter = services.presenter(route) as ReviewRoundPresenter
                shown(ReviewRoundScreen(context, presenter), presenter)
            }
            // The first launch, and the same pages to add a language.
            Route.Onboarding, Route.AddLanguage -> {
                val presenter = services.presenter(route) as OnboardingPresenter
                shown(OnboardingScreen(context, presenter), presenter)
            }
            Route.Settings -> {
                // Settings also switches the language the app follows, through the one LanguagesPresenter.
                val presenter = services.presenter(route) as SettingsPresenter
                shown(SettingsScreen(context, presenter, services.languages), presenter)
            }
            Route.Setup -> {
                val presenter = services.presenter(route) as SetupPresenter
                shown(SetupScreen(context, presenter), presenter)
            }
            Route.MyData -> {
                val presenter = services.presenter(route) as MyDataPresenter
                shown(MyDataScreen(context, presenter), presenter)
            }
            // Developer options: the route exists in every build, but only a debug build offers a way to it (the
            // Settings row and the debug link are debug only).
            Route.Developer -> {
                val presenter = services.presenter(route) as DevPresenter
                shown(DeveloperScreen(context, presenter), presenter)
            }
        }
    }
}

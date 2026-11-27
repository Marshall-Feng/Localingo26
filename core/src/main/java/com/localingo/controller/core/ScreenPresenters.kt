package com.localingo.controller.core

// ScreenPresenters.kt
//
// What this file does: it says which presenter each route has: newPresenterFor makes the presenter of a route the
// first time the route is shown.
//
// How it fits: the app services (AppServices.presenter) call it once for each route (the ways into the check-in share
// one presenter) and keep what it gives for the life of the process. The "when" has no "else": a new route does not
// compile until it is given a presenter here.

import com.localingo.controller.checkin.CheckInPresenter
import com.localingo.controller.dev.DevPresenter
import com.localingo.controller.mydata.MyDataPresenter
import com.localingo.controller.onboarding.OnboardingPresenter
import com.localingo.controller.phrases.NewPhrasesPresenter
import com.localingo.controller.place.PlacePracticePresenter
import com.localingo.controller.place.PlaceProfilePresenter
import com.localingo.controller.practice.PracticePresenter
import com.localingo.controller.review.ReviewPresenter
import com.localingo.controller.review.ReviewRoundPresenter
import com.localingo.controller.settings.SettingsPresenter
import com.localingo.controller.setup.SetupPresenter
import com.localingo.controller.today.TodayPresenter

/** Makes the presenter of [route], with the app's [services]. */
fun newPresenterFor(services: AppServices, route: Route): Presenter<*> {
    return when (route) {
        // The places: one kind of place's phrases, and the place profile.
        is Route.PlacePractice -> PlacePracticePresenter(services, route.type)
        Route.PlaceProfile -> PlaceProfilePresenter(services)
        Route.MyData -> MyDataPresenter(services)
        Route.Onboarding -> OnboardingPresenter(services)
        // The same pages add one more language: no welcome, no own language, no role.
        Route.AddLanguage -> OnboardingPresenter(services, addingLanguage = true)
        Route.Today -> TodayPresenter(services)
        is Route.CheckIn -> CheckInPresenter(services)
        is Route.NewPhrases -> NewPhrasesPresenter(services, route.checkInId)
        is Route.Practice -> PracticePresenter(services, route.checkInId)
        Route.Review -> ReviewPresenter(services)
        Route.ReviewRound -> ReviewRoundPresenter(services)
        Route.Settings -> SettingsPresenter(services)
        Route.Setup -> SetupPresenter(services)
        Route.Developer -> DevPresenter(services)
    }
}

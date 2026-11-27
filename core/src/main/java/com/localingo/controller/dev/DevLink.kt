package com.localingo.controller.dev

// DevLink.kt
//
// What this file does: it reads the debug link. In a debug build the app can be opened with a text such as
//   model=demo,sample=alex,onboarded=1,slow=5
// (the intent extra "dev") and a route key (the extra "route"), so a developer or a script reaches any screen with a
// given learner in one command. The text is a list of key=value pairs separated by commas. A release build ignores
// both extras.
//
// How it fits: the app's main window (MainActivity) calls applyDevLink in a debug build only, and writes the problems
// it gives back to the developer's log. It changes the app through the app services (AppServices): the model choices,
// the Developer flags, the store and the navigator.

import com.localingo.ai.framework.ModelId
import com.localingo.controller.core.AppServices
import com.localingo.controller.core.DemoFailure
import com.localingo.controller.core.Route

// The keys the debug link knows.
private val LINK_KEYS: Set<String> = setOf("model", "sample", "onboarded", "slow", "fail", "say")

/**
 * Applies the debug link [dev] (null or empty: nothing) and then opens [route] (a route key, or null). The keys:
 * - `model`: `demo`, or a model as the settings write it, such as `phone:gemma-4-e2b`; it becomes the writer of every
 *   writing step;
 * - `sample`: a sample learner's first name; that learner replaces the profile, and onboarding ends;
 * - `onboarded=1`: ends onboarding for the profile that is there;
 * - `slow`: the seconds each Demo call waits;
 * - `fail=1`: the next Demo call fails (the model cannot be reached); `fail=busy`: it fails as a busy free model, with a
 *   pause longer than a step waits by itself; `fail=wait`: it asks for a short pause, which the step waits out;
 * - `say`: the sentence the microphone gives in place of the phone's recognizer, as "Say this" in Developer options
 *   sets it (spaces written as %20 or _; empty turns it off).
 * There is no key for a provider's key: a key is typed by the learner in the app and never travels in a link.
 *
 * Gives back the problems found, in words, for the developer's log. Whatever was understood is applied. A route is
 * ignored while onboarding is not done.
 */
fun applyDevLink(services: AppServices, dev: String?, route: String?): List<String> {
    val problems = ArrayList<String>()

    // The pairs of the link, in order. A key that comes twice keeps its first place and its last value. Only the first
    // "=" splits, so a value may hold one (a URL with a query).
    val pairs = LinkedHashMap<String, String>()
    if (dev != null) {
        for (part in dev.split(',')) {
            val pair = part.trim()
            if (pair.isEmpty()) {
                continue
            }
            pairs[pair.substringBefore('=')] = pair.substringAfter('=', "")
        }
    }
    for (key in pairs.keys) {
        if (!LINK_KEYS.contains(key)) {
            problems.add("the debug link has no key \"$key\"")
        }
    }

    val model = pairs["model"]
    if (model != null) {
        applyModel(services, model, problems)
    }

    val sample = pairs["sample"]
    if (sample != null) {
        var learner: SampleLearner? = null
        for (candidate in sampleLearners(services)) {
            if (candidate.name.equals(sample, ignoreCase = true)) {
                learner = candidate
                break
            }
        }
        if (learner == null) {
            problems.add("sample=$sample: there is no such sample learner")
        } else {
            loadSample(services, learner)
        }
    }

    if (pairs["onboarded"] == "1") {
        if (services.store.profile == null) {
            problems.add("onboarded=1 needs a profile: add sample=<name>")
        } else if (!services.store.settings.onboarded) {
            services.store.updateSettings({ settings -> settings.copy(onboarded = true) })
            services.navigator.resetTo(Route.Today)
        }
    }

    val slow = pairs["slow"]
    if (slow != null) {
        // toIntOrNull gives null for a text that is not a whole number.
        val seconds = slow.toIntOrNull()
        if (seconds == null || seconds < 0) {
            problems.add("slow=$slow: it must be a number of seconds")
        } else {
            services.dev.slowSeconds = seconds
        }
    }

    // fail=1: the model cannot be reached; fail=busy: a busy free model; fail=wait: a short rate limit, waited out.
    val fail = pairs["fail"]
    if (fail == "1") {
        services.dev.failNextCallWith(DemoFailure.UNREACHABLE)
    } else if (fail == "busy") {
        services.dev.failNextCallWith(DemoFailure.BUSY)
    } else if (fail == "wait") {
        services.dev.failNextCallWith(DemoFailure.WAIT)
    } else if (fail != null) {
        problems.add("the debug link's fail is 1, busy or wait, not \"$fail\"")
    }

    val say = pairs["say"]
    if (say != null) {
        // "_" stands for a space (a link cannot hold one). An empty sentence turns "Say this" off.
        val sentence = say.replace('_', ' ').trim()
        if (sentence.isEmpty()) {
            services.dev.sayThis = null
        } else {
            services.dev.sayThis = sentence
        }
        // The screens that offer the microphone are told, as Developer options tell them.
        services.phoneChanged()
    }

    if (route != null && services.store.settings.onboarded) {
        val target = Route.fromKey(route)
        if (target == null) {
            problems.add("route=$route: there is no such route")
        } else {
            services.navigator.open(target)
        }
    }
    return problems
}

// The key "model": [name] becomes the writer of every writing step, or a problem is added to [problems].
private fun applyModel(services: AppServices, name: String, problems: MutableList<String>) {
    val model: ModelId?
    if (name.equals("demo", ignoreCase = true)) {
        model = ModelId.Demo
    } else {
        model = ModelId.parse(name)
    }
    // The small model cannot write, so it cannot be the writer.
    if (model == null || model is ModelId.Bert) {
        problems.add("model=$name: use demo or a model such as phone:gemma-4-e2b or online:groq:<model>")
    } else {
        services.models.setWriter(model)
    }
}

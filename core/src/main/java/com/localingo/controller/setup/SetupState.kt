package com.localingo.controller.setup

// SetupState.kt
//
// What this file does: it says what the setup screen ("How should Gallito think?") shows and what the learner can do
// there. The first launch asks, in this order:
//  1. which model to download: the small model that understands, Gemma that writes, or both (at least one, because the
//     app needs a model on the phone);
//  2. whether the app may use the internet (on by default in a debug build, off in a release build);
//  3. the key of a free online writer (only when the internet is on and Gemma was not chosen);
//  4. the download of the chosen models;
//  5. the end.
// The learner can skip at any page: Today then offers the setup again. The state holds meaning, never display text;
// the screen says every word, in the learner's language, and shows the privacy sentence of the online writer above
// the field where a key is typed. A key is given to the action when the learner presses the button and is never kept
// in the state.
//
// How it fits: SetupPresenter builds this state (with setupStateOf, SetupFacts.kt) and does the actions; the setup
// screen draws it. The model files and the providers are the Settings feature's ModelFileState and ProviderLine.

import com.localingo.ai.framework.KeyProblem
import com.localingo.controller.settings.ModelFileState
import com.localingo.controller.settings.ProviderLine

/** The two models of the phone the learner chooses from. */
enum class SetupModel {
    /** The small model: understands what the learner writes (it picks the situation and the issue), cannot write. */
    SMALL,

    /** Gemma: writes the practice on the phone, and understands too. */
    PHONE,
}

/** The pages: the models, the internet question, the key of the online writer, the downloads, and the end. */
enum class SetupPage { MODELS, INTERNET, KEY, DOWNLOADS, DONE }

/**
 * One model on the first page:
 * - [model]: which one; [selected]: the learner chose it; [recommended]: the one offered first;
 * - [sizeBytes]: what it downloads; [memoryNeededMb]: the memory the phone needs to run it (0: nothing special);
 * - [installed]: the file is on the phone already;
 * - [tooLittleMemory]: this phone cannot run it (it is listed, with the reason, and cannot be chosen).
 */
data class SetupModelOption(
    val model: SetupModel,
    val selected: Boolean,
    val recommended: Boolean,
    val sizeBytes: Long,
    val memoryNeededMb: Long,
    val installed: Boolean,
    val tooLittleMemory: Boolean,
)

/**
 * What the setup screen shows:
 * - [page]: where the learner is;
 * - [models]: the two models of the first page; [downloadBytes]: what the chosen ones still download (0 when none or
 *   all are installed);
 * - [internetChoice]: the answer on the internet page (not applied until the learner goes on); [writingNeedsInternet]:
 *   that answer is "off" and Gemma was not chosen, so nothing on the phone could write (the page says so plainly);
 * - [providers]: the online providers (the key page chooses one: [provider]); [keyProblem]: why the key that was typed
 *   was not accepted (the screen words each kind), null when there is no problem; [keyChecking]: the provider is being
 *   asked about it (the button waits); [keyNeedsInternet]: the switch "Use the internet" is off, and connecting a key
 *   sends a request;
 * - [files]: the model files of the chosen models, with their progress;
 * - [internetAllowed]: the switch "Use the internet" itself;
 * - [canContinue]: on the downloads page, the setup can end now (every chosen model that can be downloaded is
 *   installed);
 * - [writerReady]: every step of a check-in has a model that can run (the end page says whether Gallito can write
 *   yet).
 */
data class SetupState(
    val page: SetupPage,
    val models: List<SetupModelOption>,
    val downloadBytes: Long,
    val internetChoice: Boolean,
    val writingNeedsInternet: Boolean,
    val providers: List<ProviderLine>,
    val provider: String,
    val keyProblem: KeyProblem?,
    val keyChecking: Boolean,
    val keyNeedsInternet: Boolean,
    val files: List<ModelFileState>,
    val internetAllowed: Boolean,
    val canContinue: Boolean,
    val writerReady: Boolean,
)

/** What the learner can do in the setup. An action that does not fit the page does nothing. */
interface SetupActions {

    /** Models: choose or un-choose [model]. A model this phone is too small for cannot be chosen. */
    fun toggleModel(model: SetupModel)

    /** Models: go on to the internet question. Does nothing while no model is chosen (one is required). */
    fun modelsDone()

    /** Internet: the answer [on], "use the internet" or not. Nothing is applied until internetDone. */
    fun chooseInternet(on: Boolean)

    /**
     * Internet: apply the answer (the switch "Use the internet") and go on: to the key page when the internet is on and
     * Gemma was not chosen (the free online writer needs a key), else to the downloads.
     */
    fun internetDone()

    /** Key: turn the switch "Use the internet" on (connecting a key needs it). */
    fun allowInternet()

    /** Key: choose the online provider [id] (the id of a ProviderLine). */
    fun chooseProvider(id: String)

    /**
     * Key: connect the learner's own [key] for the chosen provider. Does nothing while the internet switch is off. Its
     * shape is checked, then the provider is asked once (off the main thread; the state's keyChecking is true
     * meanwhile) whether it accepts the key. A key that is not accepted stays on the page with the state's keyProblem
     * saying why and is kept nowhere; an accepted one is kept encrypted and the provider's first model becomes the
     * writer.
     */
    fun connectKey(key: String)

    /** Key: go on without a key (the downloads; a key page opened from Settings or a step is left). */
    fun skipKey()

    /**
     * Downloads: start the downloads of the chosen models, one after another (the learner pressed the button). The
     * download is part of the setup the learner asked for, so it does not need the internet switch.
     */
    fun download()

    /** Downloads: end the download that is under way. */
    fun cancelDownload()

    /** Downloads and Done: end the setup (the learner has what they need). */
    fun finish()

    /** Any page: leave without a setup. Today offers it again. */
    fun skip()

    /** Any page but the first: go back one page. The first page leaves. */
    fun back()
}

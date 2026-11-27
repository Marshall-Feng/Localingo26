package com.localingo.ai

// AiReadWrite.kt
//
// What this file does: it is the front door ("facade") of the AI module: the one object the app holds. It keeps which
// model and which prompt each step uses (the app sets them), starts runs of a workflow and resumes saved ones, and
// passes on what the first-launch setup and Settings need from the model registry (the downloads, the list of models,
// the learner's keys).
//
// How it fits: the app makes it once with AiReadWrite.create and keeps it for the whole process. The facade decides
// nothing: the app's controller says which model each step runs on (setModel) and which prompt variant (setPromptVariant),
// starts a run (start, resume), drives it with the events of Run and draws the states it gets. Model calls run on one
// worker thread; every new state reaches the app through the `deliver` function the app gave (which posts it to the main
// thread), so a screen never handles a thread. ModelRegistry.kt knows what can run; Run.kt is the run itself.

import com.localingo.ai.bert.UnderstandingData
import com.localingo.ai.bert.UnderstandingTemplates
import com.localingo.ai.framework.AiFiles
import com.localingo.ai.framework.CATALOG
import com.localingo.ai.framework.Catalog
import com.localingo.ai.framework.CatalogEntry
import com.localingo.ai.framework.Check
import com.localingo.ai.framework.KeyCheck
import com.localingo.ai.framework.Keys
import com.localingo.ai.framework.ModelException
import com.localingo.ai.framework.ModelId
import com.localingo.ai.framework.ModelInfo
import com.localingo.ai.framework.ProblemKind
import com.localingo.ai.framework.Profile
import com.localingo.ai.framework.ReadyContent
import com.localingo.ai.framework.readyContentFor
import com.localingo.ai.framework.PromptFolder
import com.localingo.ai.framework.PromptInfo
import com.localingo.ai.framework.Run
import com.localingo.ai.framework.RunEnvironment
import com.localingo.ai.framework.RunState
import com.localingo.ai.framework.SAFETY_REMINDER_ENGLISH
import com.localingo.ai.framework.StepData
import com.localingo.ai.framework.StepId
import com.localingo.ai.framework.StepModel
import com.localingo.ai.framework.StepSetup
import com.localingo.ai.framework.UserInput
import com.localingo.ai.framework.Worker
import com.localingo.ai.framework.Workflow
import com.localingo.ai.framework.WorkflowId
import com.localingo.ai.framework.defaultSetup
import com.localingo.ai.framework.resumeRun
import com.localingo.ai.framework.stepDefinition
import com.localingo.ai.framework.workflowOf
import com.localingo.ai.llm.PhoneWriterFactory
import com.localingo.ai.llm.Provider
import com.localingo.ai.llm.ProviderId
import com.localingo.ai.llm.Writer
import java.io.File
import java.time.LocalDate
import java.util.concurrent.ConcurrentHashMap

/**
 * The AI module. [files] says where the prompts and the data files are, [registry] knows what can run and opens it, and
 * [deliver] is how a new state reaches the app. Made by [create]. Every function may be called from any thread.
 */
class AiReadWrite private constructor(
    files: AiFiles,
    private val registry: ModelRegistry,
    private val deliver: (Runnable) -> Unit,
) : AutoCloseable {

    private val promptFolder: PromptFolder = PromptFolder(files.prompts)

    // The folder of labels.json and templates.json; the safety guard's reminder sentences are in templates.json.
    private val understandingFolder: File = files.understanding

    // The folder of the ready phrases and jokes offered when no model can write (ReadyContent.kt).
    private val fallbackFolder: File = files.fallback

    // templates.json, read the first time a reminder is needed; null until then. Guarded by "synchronized" below.
    private var templates: UnderstandingTemplates? = null

    // The one worker thread that runs every model call of every run.
    private val worker: Worker = Worker()

    // The model and the prompt setup of each step, as the app set them. These maps may be used by several threads at
    // once (the app changes them; a run reads them when a step starts), which a ConcurrentHashMap allows.
    private val models: ConcurrentHashMap<StepId, ModelId> = ConcurrentHashMap()
    private val setups: ConcurrentHashMap<StepId, StepSetup> = ConcurrentHashMap()

    // ----- What the app chooses -----

    /**
     * The model [step] runs on now: the one the app set, or else the one of the step it falls back on (the phrase set
     * runs on the translation step's model), or null when there is none.
     */
    fun modelOf(step: StepId): ModelId? {
        val chosen = models[step]
        if (chosen != null) {
            return chosen
        }
        val fallback = stepDefinition(step).fallback
        if (fallback == null) {
            return null
        }
        return modelOf(fallback)
    }

    /**
     * Sets the model of [step]; null goes back to the fallback. It applies from the next step that starts: a step that
     * is running keeps the model it started with, and a model call already running is never switched. Throws
     * IllegalArgumentException when the small model is given to a step that writes text.
     */
    fun setModel(step: StepId, model: ModelId?) {
        if (model is ModelId.Bert && !stepDefinition(step).understands) {
            throw IllegalArgumentException(
                "${step.key}: ${model.text} is an understanding model; ${step.key} writes text and needs a language model")
        }
        if (model == null) {
            models.remove(step)
        } else {
            models[step] = model
        }
    }

    /** The system prompt of [step] as it is sent, its file and the variants that exist. Prompts are read-only. */
    fun promptOf(step: StepId): PromptInfo {
        return promptFolder.info(stepDefinition(step), setupFor(step).promptFile)
    }

    /**
     * Chooses the prompt variant [variant] of [step] (null: the step's own file). A variant is a file written or
     * approved by the team, named `<step file>.<name>.md`. Throws IllegalArgumentException, naming the step, for a
     * file that is not a prompt of the step or is not there. It applies from the next step that starts.
     */
    fun setPromptVariant(step: StepId, variant: String?) {
        val definition = stepDefinition(step)
        var file = definition.promptFile
        if (variant != null) {
            file = "${definition.promptFile.removeSuffix(".md")}.$variant.md"
        }
        promptFolder.checkFile(definition, file)
        setups[step] = StepSetup(file, definition.defaultTemperature)
    }

    // The prompt setup of [step] now: the one the app chose, or the step's default.
    private fun setupFor(step: StepId): StepSetup {
        val chosen = setups[step]
        if (chosen != null) {
            return chosen
        }
        return defaultSetup(step)
    }

    // ----- What can run (passed on from the registry) -----

    /** The files the app can download (the BERT pack and the language models of the phone), with sizes and checksums. */
    fun catalog(): Catalog {
        return registry.catalog
    }

    /** Every model the app may choose, with whether it can run now and, when not, why in plain words. */
    fun models(): List<ModelInfo> {
        return registry.models()
    }

    /** The online providers (free tiers), with the page where the learner makes a free key. */
    fun providers(): List<Provider> {
        return registry.providers()
    }

    /** Where the file of [entry] is kept: the app downloads into this file, or registers a file from elsewhere. */
    fun modelFileFor(entry: CatalogEntry): File {
        return registry.modelFileFor(entry)
    }

    /** True when the file of [entry] was checked and is installed. */
    fun isInstalled(entry: CatalogEntry): Boolean {
        return registry.isInstalled(entry)
    }

    /**
     * Checks a downloaded [file] for [entry] (its size, then its SHA-256) and, when it is the one the catalog names,
     * installs it so the model can be used. It blocks while it reads the file (seconds for a large model), so call it
     * away from the main thread. It never downloads anything. [progress] hears the number of bytes read so far.
     */
    fun registerDownloaded(entry: CatalogEntry, file: File, progress: (Long) -> Unit = {}): Check {
        return registry.registerDownloaded(entry, file, progress)
    }

    /** Removes an installed model file. Gives back true when a file was removed. */
    fun uninstall(entry: CatalogEntry): Boolean {
        return registry.uninstall(entry)
    }

    /**
     * Connects the learner's own [key] for [provider]: checks its shape, asks the provider once whether it accepts the
     * key (one small request that sends nothing about the learner), and keeps it (in the app's encrypted store) only
     * when the provider accepted it. The answer says why a key was not accepted (KeyCheck.problem). It waits for the
     * network (at most 10 seconds), so call it away from the main thread.
     */
    fun connect(provider: ProviderId, key: String): KeyCheck {
        return registry.connect(provider, key)
    }

    /** Forgets the key of [provider]. */
    fun disconnect(provider: ProviderId) {
        registry.disconnect(provider)
    }

    /** True when a key of [provider] is stored. */
    fun isConnected(provider: ProviderId): Boolean {
        return registry.isConnected(provider)
    }

    // ----- Runs -----

    /**
     * Starts a run of [workflow] on [input] for the learner of [profile], and gives back the run. [id] names the run:
     * it is the id of the session in the profile (so the session can be removed later). [listener] hears every state
     * the run enters, first the Working state of the first step, each one through `deliver`. Throws
     * IllegalArgumentException when the input is not what the workflow starts from (the learner's words for a
     * check-in, a focus for a phrase set) or the id is blank.
     */
    fun start(workflow: Workflow, input: UserInput, profile: Profile, id: String, listener: (RunState) -> Unit): Run {
        if (id.isBlank()) {
            throw IllegalArgumentException("the id of a run is empty")
        }
        if (workflow.startsWith == StepData.INPUT) {
            if (input !is UserInput.Words) {
                throw IllegalArgumentException("the ${workflow.id.key} workflow starts from the learner's words")
            }
        } else {
            if (input !is UserInput.About) {
                throw IllegalArgumentException(
                    "the ${workflow.id.key} workflow starts from a focus (a goal, a role or a place)")
            }
        }
        val run = Run(id, workflow, input, profile, environment, worker, deliver, listener)
        run.begin(0)
        return run
    }

    /** Starts a run of the workflow [workflowId] as the workflow table has it (see the other start). */
    fun start(
        workflowId: WorkflowId,
        input: UserInput,
        profile: Profile,
        id: String,
        listener: (RunState) -> Unit,
    ): Run {
        return start(workflowOf(workflowId), input, profile, id, listener)
    }

    /**
     * Makes a saved run (the JSON text [json] of Run.toJson) live again, with the learner's [profile] as it is now. A
     * run that was working runs its step again. Throws JsonException, naming the field, for JSON that is not a run.
     */
    fun resume(json: String, profile: Profile, listener: (RunState) -> Unit): Run {
        return resumeRun(json, profile, environment, worker, deliver, listener)
    }

    /** Stops the worker thread and the small model's threads. A run that has not finished stays where it is. */
    override fun close() {
        worker.close()
        registry.close()
    }

    /**
     * The ready content for the learner of [profile] (ReadyContent.kt): three common phrases for [situation] (a key of
     * labels.json, or null for "general") and a joke chosen by [pick] (the same pick gives the same joke), or null when
     * the files have none for this learner. It needs no model. Quick (it reads two small files); any thread.
     */
    fun readyContent(profile: Profile, situation: String?, pick: Int): ReadyContent? {
        return readyContentFor(fallbackFolder, profile, situation, pick)
    }

    // ----- What the runs read -----

    // The one RunEnvironment every run of this module is given. "inner" lets it use the facade's own fields and
    // functions (the models, the setups, the registry).
    private inner class StepEnvironment : RunEnvironment {
        override val prompts: PromptFolder
            get() {
                return promptFolder
            }

        override fun currentModelOf(step: StepId): ModelId? {
            return modelOf(step)
        }

        override fun setupOf(step: StepId): StepSetup {
            return setupFor(step)
        }

        override fun today(): LocalDate {
            return LocalDate.now()
        }

        override fun pause(seconds: Int) {
            Thread.sleep(seconds * 1000L)
        }

        override fun safetyReminder(preferredLanguage: String): String {
            return reminderFor(preferredLanguage)
        }

        override fun readyContent(profile: Profile, situation: String?, pick: Int): ReadyContent? {
            return readyContentFor(fallbackFolder, profile, situation, pick)
        }

        override fun open(step: StepId, model: ModelId): StepModel {
            val opened = registry.open(model)
            val small = opened.understander
            if (small == null) {
                return StepModel.ofWriter(model.text, writerOf(opened.writer, model))
            }
            // The small model: the writer that takes over when it hands over is the writing steps' model (the
            // conversation step's), when that one can run. Without one, the small model must answer by itself.
            val conversationModel = modelOf(StepId.CONVERSATION)
            var handover: ModelId? = null
            if (conversationModel != null && conversationModel !is ModelId.Bert && registry.canRun(conversationModel)) {
                handover = conversationModel
            }
            if (handover == null) {
                return StepModel(model.text, small, false, "", {
                    // Never called: without a writer to take over, the step fails before it asks for one.
                    throw IllegalStateException("no writer is set to take over the understanding step")
                })
            }
            val handoverModel: ModelId = handover
            return StepModel(model.text, small, true, handoverModel.text, {
                // Opened only when the small model hands over.
                writerOf(registry.open(handoverModel).writer, handoverModel)
            })
        }
    }

    private val environment: RunEnvironment = StepEnvironment()

    // The safety guard's reminder in [preferredLanguage]: templates.json's "safety_reminder" in that language, else in
    // English, else (when the file cannot be read) the English sentence written in HarmfulWords.kt.
    @Synchronized
    private fun reminderFor(preferredLanguage: String): String {
        var loaded = templates
        if (loaded == null) {
            try {
                loaded = UnderstandingData.load(understandingFolder).templates
                templates = loaded
            } catch (problem: IllegalArgumentException) {
                return SAFETY_REMINDER_ENGLISH
            }
        }
        var code = loaded.codeOf(preferredLanguage)
        if (code == null) {
            code = "en"
        }
        try {
            return loaded.set(code).fill("safety_reminder")
        } catch (problem: RuntimeException) {
            // A language with no sentences, or a file without the sentence: the English one.
            return SAFETY_REMINDER_ENGLISH
        }
    }

    // [writer] when it is there. Throws ModelException (NOT_READY) when [model] is not a language model.
    private fun writerOf(writer: Writer?, model: ModelId): Writer {
        if (writer == null) {
            throw ModelException("${model.text} is not a language model and cannot write", null, ProblemKind.NOT_READY)
        }
        return writer
    }

    companion object {
        /**
         * Makes the module the app uses:
         * - [files]: where the files are.
         * - [phone]: opens a language model file on the phone (null: this build cannot).
         * - [keys]: the app's encrypted store of the learner's keys.
         * - [deliver]: how a new state reaches the app ("post to the main thread").
         * - [deviceMemoryMb]: the phone's memory in megabytes (null: not known).
         * - [demo]: the folder of scripted replies for the Demo (only a debug build gives one).
         * - [wrapDemo]: wraps the Demo's writer (a debug build uses it to make the Demo slow or fail on purpose).
         */
        fun create(
            files: AiFiles,
            phone: PhoneWriterFactory?,
            keys: Keys,
            deliver: (Runnable) -> Unit,
            deviceMemoryMb: () -> Long? = { null },
            demo: File? = null,
            wrapDemo: (Writer) -> Writer = { writer -> writer },
        ): AiReadWrite {
            val registry = ModelRegistry(files, keys, phone, CATALOG, deviceMemoryMb, demo, wrapDemo)
            return AiReadWrite(files, registry, deliver)
        }
    }
}

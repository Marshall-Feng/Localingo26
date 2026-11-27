package com.localingo.ai.framework

// StepTable.kt
//
// What this file does: it lists the steps of the AI module in one table (STEP_TABLE): for each step its prompt file,
// its temperature, what it reads and what it makes, and who confirms its result. It also names the data the steps pass
// on (StepData) and holds a step's current setup (StepSetup: the prompt file and temperature in use).
//
// How it fits: this table is the one list of steps. The workflows (WorkflowTable.kt), the run (Run.kt), the facade
// (AiReadWrite.kt) and the model registry all read it. A new step is one entry here, a function that runs it (like
// ConversationStep.kt), its prompt file (reviewed) and its scripted reply for the Demo.

/** The names of what the steps pass on. INPUT and FOCUS are where a workflow starts; the others are made by steps. */
enum class StepData { INPUT, FOCUS, SITUATION, CONVERSATION, TRANSLATION, PROFILE, PHRASES }

/** The steps of the module. [key] is the text used for the step in saved runs, in settings and in records. */
enum class StepId(val key: String) {
    UNDERSTAND("understand"),
    CONVERSATION("conversation"),
    TRANSLATE("translate"),
    PROFILE_UPDATE("profile_update"),
    PHRASE_SET("phrase_set"),
    ;

    companion object {
        /** The step whose key is [key], or null when no step has it. */
        fun fromKey(key: String): StepId? {
            for (step in entries) {
                if (step.key == key) {
                    return step
                }
            }
            return null
        }
    }
}

/**
 * The definition of one step:
 * - [promptFile]: the step's prompt file inside the prompts folder.
 * - [defaultTemperature]: how random the writer's answers are (low = predictable, high = creative).
 * - [needs]: the data the step reads; [makes]: the data it makes.
 * - [takesRejections]: the learner may reject the result with a reason, and the next call is sent the rejected results.
 * - [learnerConfirms]: the design has the learner confirm this step, so no workflow may let it go on by itself.
 * - [understands]: the step may run on the small understanding model instead of a writer.
 * - [fallback]: the step whose model this step uses when the app has set none for it; null means the app must set one.
 */
data class StepDefinition(
    val id: StepId,
    val promptFile: String,
    val defaultTemperature: Double,
    val needs: List<StepData>,
    val makes: StepData,
    val takesRejections: Boolean,
    val learnerConfirms: Boolean,
    val understands: Boolean = false,
    val fallback: StepId? = null,
) {
    /**
     * True when the file named [file] may be used as a prompt of this step: the step's own file, or a variant of it. A
     * variant is named `<step file without .md>.<variant>.md`, for example `llm2_generate_conversation.b.md`. The
     * variant name has only letters, digits, "_" and "-", so a file name can never point outside the prompts folder.
     */
    fun ownsPrompt(file: String): Boolean {
        if (file == promptFile) {
            return true
        }
        val baseName = promptFile.removeSuffix(".md")
        // Regex.escape makes the dots of the base name count as dots, not as "any character". The pattern is then:
        // the base name, a dot, one or more letters, digits, "_" or "-", and ".md".
        val variantPattern = Regex(Regex.escape(baseName) + "\\.[A-Za-z0-9_-]+\\.md")
        return variantPattern.matches(file)
    }
}

/**
 * The steps, in the order a check-in runs them. Writing the conversation has the highest temperature, because it
 * benefits from variety. The phrase set is not a step of a check-in; without a model of its own it runs on the
 * translation step's model, which is chosen for accuracy in the target language.
 */
val STEP_TABLE: List<StepDefinition> = listOf(
    StepDefinition(
        id = StepId.UNDERSTAND,
        promptFile = "llm1_infer_context_and_issue.md",
        defaultTemperature = 0.3,
        needs = listOf(StepData.INPUT),
        makes = StepData.SITUATION,
        takesRejections = true,
        learnerConfirms = true,
        understands = true,
    ),
    StepDefinition(
        id = StepId.CONVERSATION,
        promptFile = "llm2_generate_conversation.md",
        defaultTemperature = 0.8,
        needs = listOf(StepData.SITUATION),
        makes = StepData.CONVERSATION,
        takesRejections = true,
        learnerConfirms = true,
    ),
    StepDefinition(
        id = StepId.TRANSLATE,
        promptFile = "llm3_translate_conversation.md",
        defaultTemperature = 0.2,
        needs = listOf(StepData.CONVERSATION),
        makes = StepData.TRANSLATION,
        takesRejections = false,
        learnerConfirms = false,
    ),
    StepDefinition(
        id = StepId.PROFILE_UPDATE,
        promptFile = "llm4_merge_background.md",
        defaultTemperature = 0.2,
        needs = listOf(StepData.SITUATION, StepData.CONVERSATION, StepData.TRANSLATION),
        makes = StepData.PROFILE,
        takesRejections = false,
        learnerConfirms = false,
    ),
    StepDefinition(
        id = StepId.PHRASE_SET,
        promptFile = "llm5_phrase_set.md",
        defaultTemperature = 0.5,
        needs = listOf(StepData.FOCUS),
        makes = StepData.PHRASES,
        takesRejections = true,
        learnerConfirms = true,
        fallback = StepId.TRANSLATE,
    ),
)

/** The definition of the step [id] from STEP_TABLE. */
fun stepDefinition(id: StepId): StepDefinition {
    for (definition in STEP_TABLE) {
        if (definition.id == id) {
            return definition
        }
    }
    // Every StepId has an entry in the table, so this line is reached only after a mistake in the table itself.
    throw IllegalStateException("the step table has no entry for ${id.key}")
}

/**
 * How a step runs now: the [promptFile] (its own or one of its variants) and the [temperature]. A change is a new
 * StepSetup. A run reads the setup once when a step starts and keeps it to the end of that step.
 */
data class StepSetup(val promptFile: String, val temperature: Double)

/** The setup step [id] has until the app changes it: its own prompt file at its default temperature. */
fun defaultSetup(id: StepId): StepSetup {
    val definition = stepDefinition(id)
    return StepSetup(definition.promptFile, definition.defaultTemperature)
}

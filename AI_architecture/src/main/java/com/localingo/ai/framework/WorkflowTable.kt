package com.localingo.ai.framework

// WorkflowTable.kt
//
// What this file does: it describes the workflows. A workflow is data, not code: a list of steps, each with who
// confirms its result. The module has two: CHECK_IN (the daily check-in) and PHRASE_SET (three phrases for a goal, a
// role or a place). A workflow can also be written as text and read back (stepsText and Workflow.parse), which is how a
// saved run keeps it.
//
// How it fits: the app starts a run with CHECK_IN or PHRASE_SET (AiReadWrite.start); the run (Run.kt) walks through the
// workflow's steps. A future feature is a new entry here and, if it needs one, a new step in StepTable.kt with an
// reviewed prompt.

/** The workflows of the module. [key] is the text used for the workflow in saved runs and in records. */
enum class WorkflowId(val key: String) {
    CHECK_IN("check_in"),
    PHRASE_SET("phrase_set"),
    ;

    companion object {
        /** The workflow whose key is [key], or null when none has it. */
        fun fromKey(key: String): WorkflowId? {
            for (workflow in entries) {
                if (workflow.key == key) {
                    return workflow
                }
            }
            return null
        }
    }
}

/**
 * Who confirms the result of a step. LEARNER: the learner, every time. AUTO: nobody, unless the result has a safety
 * note or the learner has stepped in during this run (rejected a result, run a step again or gone back); then the
 * learner confirms it too.
 */
enum class WhoConfirms { LEARNER, AUTO }

/** One step of a workflow and who confirms its result. */
data class WorkflowStep(val step: StepId, val confirm: WhoConfirms)

/** How many follow-up questions a check-in may ask. */
const val CHECK_IN_FOLLOW_UPS: Int = 2

/** The most follow-up questions any workflow may ask. */
const val MAX_FOLLOW_UPS: Int = 3

/**
 * A workflow: which steps run, in which order, and who confirms each result. [startsWith] is the data the run is given
 * (the learner's words, or the thing a phrase set is for). [followUps] is how many follow-up questions the understanding
 * step may ask in one run (0: none; asking needs the understand step). Making a workflow that is not usable throws
 * IllegalArgumentException with a message naming the step, so a run never starts on a wrong one.
 */
data class Workflow(
    val id: WorkflowId,
    val startsWith: StepData,
    val steps: List<WorkflowStep>,
    val followUps: Int = 0,
) {
    // "init" runs when a Workflow is made: the workflow is checked at once.
    init {
        check()
    }

    /**
     * Throws IllegalArgumentException, naming the step, when the workflow is not usable: it has no step, a step twice,
     * a step whose input neither the start nor an earlier step makes, a step the design has the learner confirm set to
     * AUTO, or follow-up questions without the understand step. A step may be left out when nothing later needs it (a
     * check-in without the profile update records nothing in the profile).
     */
    fun check() {
        if (steps.isEmpty()) {
            throw IllegalArgumentException("the ${id.key} workflow has no step")
        }
        if (followUps < 0 || followUps > MAX_FOLLOW_UPS) {
            throw IllegalArgumentException("the ${id.key} workflow asks $followUps questions: write 0 to $MAX_FOLLOW_UPS")
        }
        if (followUps > 0 && !hasStep(StepId.UNDERSTAND)) {
            throw IllegalArgumentException("the ${id.key} workflow asks questions but has no understand step")
        }
        // The data that exists so far: what the run starts with, then what each step makes.
        val available = mutableSetOf(startsWith)
        val seen = mutableSetOf<StepId>()
        for (workflowStep in steps) {
            val stepId = workflowStep.step
            val definition = stepDefinition(stepId)
            // "add" gives false when the step was already in the set.
            if (!seen.add(stepId)) {
                throw IllegalArgumentException("${stepId.key} is in the ${id.key} workflow twice")
            }
            for (needed in definition.needs) {
                if (needed !in available) {
                    throw IllegalArgumentException("${stepId.key} needs the $needed, which no earlier step makes")
                }
            }
            // The design has the learner confirm this step in every workflow: a workflow may only add waiting.
            if (definition.learnerConfirms && workflowStep.confirm == WhoConfirms.AUTO) {
                throw IllegalArgumentException(
                    "${stepId.key} is confirmed by the learner in every workflow, so it cannot be auto")
            }
            available.add(definition.makes)
        }
    }

    /** True when the workflow has the step [step]. */
    fun hasStep(step: StepId): Boolean {
        for (workflowStep in steps) {
            if (workflowStep.step == step) {
                return true
            }
        }
        return false
    }

    /** The text form, for example `understand:learner, conversation:learner, translate:auto, profile_update:auto`. */
    fun stepsText(): String {
        val parts = ArrayList<String>()
        for (workflowStep in steps) {
            parts.add("${workflowStep.step.key}:${workflowStep.confirm.name.lowercase()}")
        }
        return parts.joinToString(", ")
    }

    override fun toString(): String {
        return "${id.key}(${stepsText()})"
    }

    companion object {
        /**
         * Reads the text form [text] of the steps of a workflow [id] that starts with [startsWith], and gives back the
         * workflow. Throws IllegalArgumentException, naming the part that is wrong, for text that is not
         * `<step>:learner` or `<step>:auto` separated by commas, and for a workflow that check() refuses.
         */
        fun parse(id: WorkflowId, startsWith: StepData, text: String): Workflow {
            // Split at the commas; empty parts are skipped, so a comma at the end does no harm.
            val parts = ArrayList<String>()
            for (piece in text.split(",")) {
                val trimmed = piece.trim()
                if (trimmed.isNotEmpty()) {
                    parts.add(trimmed)
                }
            }
            if (parts.isEmpty()) {
                throw IllegalArgumentException(
                    "the ${id.key} workflow has no step. Write it like ${CHECK_IN.stepsText()}")
            }
            val steps = ArrayList<WorkflowStep>()
            for (part in parts) {
                steps.add(parseStep(part))
            }
            // The number of questions is not part of the text form: a check-in asks (when it has the understand step),
            // other workflows do not.
            var followUps = 0
            if (id == WorkflowId.CHECK_IN && containsStep(steps, StepId.UNDERSTAND)) {
                followUps = CHECK_IN_FOLLOW_UPS
            }
            return Workflow(id, startsWith, steps, followUps)
        }

        // Reads one part of the text form, such as "translate:auto". Throws IllegalArgumentException when it is wrong.
        private fun parseStep(part: String): WorkflowStep {
            val pieces = ArrayList<String>()
            for (piece in part.split(":")) {
                pieces.add(piece.trim())
            }
            if (pieces.size != 2 || pieces[0].isEmpty()) {
                throw IllegalArgumentException("\"$part\" must be <step>:learner or <step>:auto")
            }
            val step = StepId.fromKey(pieces[0])
            if (step == null) {
                val stepKeys = ArrayList<String>()
                for (definition in STEP_TABLE) {
                    stepKeys.add(definition.id.key)
                }
                throw IllegalArgumentException(
                    "\"${pieces[0]}\" is not a step (steps: ${stepKeys.joinToString(", ")})")
            }
            val who = pieces[1].lowercase()
            if (who == "learner") {
                return WorkflowStep(step, WhoConfirms.LEARNER)
            }
            if (who == "auto") {
                return WorkflowStep(step, WhoConfirms.AUTO)
            }
            throw IllegalArgumentException("\"$part\": after the colon write learner or auto")
        }

        // True when [steps] has the step [step].
        private fun containsStep(steps: List<WorkflowStep>, step: StepId): Boolean {
            for (workflowStep in steps) {
                if (workflowStep.step == step) {
                    return true
                }
            }
            return false
        }
    }
}

/**
 * The check-in: the learner confirms the situation and the conversation; the translation and the profile update go on
 * by themselves, unless the translation has a safety note or the learner stepped in. The understanding step may first
 * ask up to CHECK_IN_FOLLOW_UPS follow-up questions.
 */
val CHECK_IN: Workflow = Workflow(
    id = WorkflowId.CHECK_IN,
    startsWith = StepData.INPUT,
    steps = listOf(
        WorkflowStep(StepId.UNDERSTAND, WhoConfirms.LEARNER),
        WorkflowStep(StepId.CONVERSATION, WhoConfirms.LEARNER),
        WorkflowStep(StepId.TRANSLATE, WhoConfirms.AUTO),
        WorkflowStep(StepId.PROFILE_UPDATE, WhoConfirms.AUTO),
    ),
    followUps = CHECK_IN_FOLLOW_UPS,
)

/** The phrase set for a goal, a role or a place: one step, which the learner keeps or asks to be written again. */
val PHRASE_SET: Workflow = Workflow(
    id = WorkflowId.PHRASE_SET,
    startsWith = StepData.FOCUS,
    steps = listOf(WorkflowStep(StepId.PHRASE_SET, WhoConfirms.LEARNER)),
)

/** The workflows of the module. */
val WORKFLOW_TABLE: List<Workflow> = listOf(CHECK_IN, PHRASE_SET)

/** The workflow with the id [id], as the table has it. */
fun workflowOf(id: WorkflowId): Workflow {
    for (workflow in WORKFLOW_TABLE) {
        if (workflow.id == id) {
            return workflow
        }
    }
    throw IllegalStateException("the workflow table has no entry for ${id.key}")
}

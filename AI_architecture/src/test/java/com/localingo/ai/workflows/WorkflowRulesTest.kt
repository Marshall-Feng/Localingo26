package com.localingo.ai.workflows

// WorkflowRulesTest.kt
//
// What this file does: it checks the rules that are written as tables rather than as runs: a workflow may never let the
// situation or the conversation go on without the learner, the small model never writes, a model name survives being
// saved as text, and the catalog names a default model for each step.
//
// How it fits: these rules hold before any run starts, so the tests need no model and no module.

import com.localingo.ai.framework.CATALOG
import com.localingo.ai.framework.CHECK_IN
import com.localingo.ai.framework.ModelId
import com.localingo.ai.framework.StepData
import com.localingo.ai.framework.StepId
import com.localingo.ai.framework.Workflow
import com.localingo.ai.framework.WorkflowId
import com.localingo.ai.framework.defaultModelFor
import com.localingo.ai.testkit.TestModules
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class WorkflowRulesTest {

    @Test
    fun `a workflow that lets the learner's steps go on by themselves is refused`() {
        val problem = assertFailsWith<IllegalArgumentException> {
            Workflow.parse(WorkflowId.CHECK_IN, StepData.INPUT,
                "understand:auto, conversation:learner, translate:auto, profile_update:auto")
        }
        assertTrue(assertNotNull(problem.message).contains("understand is confirmed by the learner"))
        // The check-in as the app runs it, written as text and read back, is the same workflow.
        assertEquals(CHECK_IN, Workflow.parse(WorkflowId.CHECK_IN, StepData.INPUT, CHECK_IN.stepsText()))
    }

    @Test
    fun `the small model may run only the understanding step`() {
        TestModules.demo().use { module ->
            val small = ModelId.Bert("multilingual-e5-small")
            module.setModel(StepId.UNDERSTAND, small)
            assertFailsWith<IllegalArgumentException> { module.setModel(StepId.CONVERSATION, small) }
            // Without a model of its own, the phrase set runs on the translation step's model.
            assertEquals(module.modelOf(StepId.TRANSLATE), module.modelOf(StepId.PHRASE_SET))
        }
    }

    @Test
    fun `a model name survives being saved as text`() {
        val models = listOf(
            ModelId.Bert("multilingual-e5-small"),
            ModelId.Online("openrouter", "meta-llama/llama-3.3-70b-instruct:free"),
            ModelId.Phone("gemma-4-e2b"),
            ModelId.Demo,
        )
        for (model in models) {
            assertEquals(model, ModelId.parse(model.text))
        }
    }

    @Test
    fun `the catalog names a default model for every step`() {
        for (step in StepId.entries) {
            val entry = assertNotNull(defaultModelFor(step), "no default model for ${step.key}")
            assertEquals(entry, CATALOG.entry(entry.id))
        }
        assertEquals("multilingual-e5-small", assertNotNull(defaultModelFor(StepId.UNDERSTAND)).id)
        assertEquals("gemma-4-e2b", assertNotNull(defaultModelFor(StepId.CONVERSATION)).id)
    }
}

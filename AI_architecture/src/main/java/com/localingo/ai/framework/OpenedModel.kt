package com.localingo.ai.framework

// OpenedModel.kt
//
// What this file does: it holds what a ModelId becomes when it is opened: a writer (a language model) or an
// understander (the small model).
//
// How it fits: ModelRegistry.open (in com.localingo.ai) opens a model and gives back an OpenedModel; the facade
// (AiReadWrite.kt) turns it into the StepModel a step runs on.

import com.localingo.ai.bert.Understander
import com.localingo.ai.llm.Writer

/**
 * What a ModelId opens into: a [writer] for a language model, or an [understander] for the small model. Exactly one
 * of the two is set; the other is null.
 */
class OpenedModel(val writer: Writer?, val understander: Understander?)

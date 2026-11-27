package com.localingo.ai.framework

// ModelInfo.kt
//
// What this file does: it describes a model the way the Settings screen and the first-launch setup show it: its name,
// what it is for, where it runs, whether it can run now and, when it cannot, why.
//
// How it fits: ModelRegistry.models() makes one ModelInfo for every model it knows; the facade passes the list on
// (AiReadWrite.models) and the app's presenters read it.

/** What a model is for: understanding (the small model) or writing (a language model, which can understand too). */
enum class ModelKind { UNDERSTANDING, WRITER }

/** Where a model runs: on the phone, at an online provider, or as the Demo (scripted replies). */
enum class ModelPlace { PHONE, ONLINE, DEMO }

/**
 * A model the app may choose, as a screen shows it:
 * - [id]: the model; [name]: what the learner reads.
 * - [kind] and [place]: what it is for and where it runs.
 * - [canRun]: true when it can run now; when not, [reason] says why in plain words (not downloaded yet, no key yet,
 *   too little memory).
 * - [sizeBytes]: the size of its file, for a model that is downloaded (null otherwise).
 * - [steps]: the steps it may be set for.
 * - [entry]: its catalog entry, for a model that is downloaded (null otherwise).
 */
data class ModelInfo(
    val id: ModelId,
    val name: String,
    val kind: ModelKind,
    val place: ModelPlace,
    val canRun: Boolean,
    val reason: String?,
    val sizeBytes: Long?,
    val steps: List<StepId>,
    val entry: CatalogEntry? = null,
)

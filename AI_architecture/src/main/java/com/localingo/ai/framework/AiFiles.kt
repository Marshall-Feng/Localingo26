package com.localingo.ai.framework

// AiFiles.kt
//
// What this file does: it names the four folders whose files the AI module reads.
//
// How it fits: the module never decides a path by itself. The app copies the prompts (`app/src/main/assets/ai/prompts/`)
// and the small model's data (`app/src/main/assets/ai/understanding/`) from its assets into its own storage on the
// phone, and gives the folders to the module when it creates it (AiReadWrite.create). PromptFolder reads the prompts
// folder; ModelRegistry reads the understanding and models folders; ReadyContent.kt reads the fallback folder
// (`app/src/main/assets/ai/fallback/`: the ready phrases and jokes offered when no model can write). A debug build also copies the Demo's scripted replies
// (`app/src/debug/assets/ai/demo/`) and the sample learners (`app/src/debug/assets/ai/samples/`).

import java.io.File

/**
 * The folders of the module's files. [prompts] holds the prompt files. [understanding] holds the
 * small model's labels.json and templates.json. [models] holds the downloaded models (the small model's pack and the
 * language model files), one file for each catalog entry, named by the entry's file name. [fallback] holds the ready
 * content (phrases.json, jokes.json); it is the "fallback" folder beside [understanding] unless another is given.
 */
class AiFiles(
    val prompts: File,
    val understanding: File,
    val models: File,
    val fallback: File = File(understanding.parentFile, "fallback"),
)

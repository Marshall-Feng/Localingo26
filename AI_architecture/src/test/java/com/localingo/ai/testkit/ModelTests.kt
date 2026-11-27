package com.localingo.ai.testkit

// ModelTests.kt
//
// What this file does: it prepares a test that runs a local model. It skips the test, with the reason, when the model's
// file is not in AI_models/; and it installs the file through the module's own check (its size and SHA-256 against the
// catalog), exactly as the app does after a download.
//
// How it fits: SmallModelTest and GemmaWorkflowTest call it first. The check of a large file takes a few seconds the
// first time; it then leaves a ".verified" note beside the file (git ignores both), so later runs start at once.

import com.localingo.ai.AiReadWrite
import com.localingo.ai.framework.CATALOG
import com.localingo.ai.framework.CatalogEntry
import org.junit.jupiter.api.Assumptions
import java.io.File
import kotlin.test.assertTrue

/** How long a model test waits for one step: a local model on a computer takes seconds to minutes. */
const val MODEL_TIMEOUT_SECONDS: Long = 900

/** Helpers for the tests that run a local model. */
object ModelTests {

    /**
     * The catalog entry [entryId] when its file is in AI_models/. Otherwise the test is skipped (not failed), with the
     * file's name and where the README says to get it.
     */
    fun requireFile(entryId: String): CatalogEntry {
        val entry = CATALOG.entry(entryId)
        if (entry == null) {
            throw IllegalStateException("the catalog has no entry $entryId")
        }
        val file = File(ProjectFiles.aiModels, entry.fileName)
        Assumptions.assumeTrue(file.isFile,
            "skipped: AI_models/${entry.fileName} is missing (AI_models/README.md says how to get it)")
        return entry
    }

    /** Installs the file of [entry] in [module] (checked by size and SHA-256), unless it is installed already. */
    fun install(module: AiReadWrite, entry: CatalogEntry) {
        if (module.isInstalled(entry)) {
            return
        }
        val check = module.registerDownloaded(entry, module.modelFileFor(entry))
        assertTrue(check.ok, "AI_models/${entry.fileName} is not the catalog's file: ${check.message}")
    }
}

package com.localingo.ai.models

// MemoryNeedTest.kt
//
// What this file does: it checks the memory rule for models: every model of the catalog declares the phone memory it
// needs (CatalogEntry.memoryNeededMb), and the app offers a model only on a phone with at least that much. A phone
// with less is told why at once ("needs about 3.5 GB of memory; this phone has 2.1 GB", in GB of 1,000,000,000 bytes
// like the setup page); a phone with enough is not stopped by memory. Just match that with phone memory the app is running on."
//
// How it fits: a fast test. It makes the module with a chosen phone memory and reads its list of models; no model is
// run and the model files need not be there.

import com.localingo.ai.AiReadWrite
import com.localingo.ai.framework.AiFiles
import com.localingo.ai.framework.CATALOG
import com.localingo.ai.framework.ModelInfo
import com.localingo.ai.testkit.MemoryKeys
import com.localingo.ai.testkit.ProjectFiles
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class MemoryNeedTest {

    @Test
    fun `every model of the catalog declares the memory it needs`() {
        for (entry in CATALOG.entries) {
            assertTrue(entry.memoryNeededMb > 0, entry.id)
        }
    }

    @Test
    fun `a phone with less memory than Gemma declares is told why`() {
        // The team's emulator had 2 GB (2,048 MB of 1024 x 1024 bytes): Gemma 4 E2B declares 3,300 MB.
        val gemma = infoOf(modelsOn(2048L), "gemma-4-e2b")
        assertFalse(gemma.canRun)
        assertEquals("needs about 3.5 GB of memory; this phone has 2.1 GB", gemma.reason)
    }

    @Test
    fun `a phone sold as 4 GB is not stopped by memory for Gemma 4 E2B, but is for E4B`() {
        // A phone sold as 4 GB: Android reports about 3.6 GB.
        val models = modelsOn(3686L)
        val e2b = infoOf(models, "gemma-4-e2b")
        assertFalse(assertNotNull(e2b.reason, "E2B has some other reason (not downloaded)").contains("memory"))
        val e4b = infoOf(models, "gemma-4-e4b")
        assertTrue(assertNotNull(e4b.reason).contains("needs about 5.1 GB of memory"), e4b.reason)
    }

    // The module's models on a phone with [memoryMb] megabytes of memory, with an empty models folder.
    private fun modelsOn(memoryMb: Long): List<ModelInfo> {
        val emptyModels = Files.createTempDirectory("ai-models").toFile()
        emptyModels.deleteOnExit()
        val module = AiReadWrite.create(
            files = AiFiles(ProjectFiles.prompts, ProjectFiles.understanding, emptyModels),
            phone = null,
            keys = MemoryKeys(),
            deliver = { job -> job.run() },
            deviceMemoryMb = { memoryMb },
        )
        module.use {
            return module.models()
        }
    }

    // The model of [models] whose catalog entry is [id].
    private fun infoOf(models: List<ModelInfo>, id: String): ModelInfo {
        for (info in models) {
            val entry = info.entry
            if (entry != null && entry.id == id) {
                return info
            }
        }
        throw AssertionError("no model $id")
    }
}

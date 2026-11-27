package com.localingo.ai.models

// ModelManifestTest.kt
//
// What this file does: it checks that AI_models/manifest.json (the list of the local models, for people and tests)
// agrees with the app's catalog (Catalog.kt): the same file names, addresses, sizes, checksums, licenses and declared
// memory needs. A change of a model in one place without the other fails here. It also checks the models measured for
// a review ("review_files", kept as a record after their files were removed): each is pinned to a commit on
// huggingface.co with its size, SHA-256 and license, and none is in the app's catalog.
//
// How it fits: a fast test (no model is run, and the model files need not be there).

import com.localingo.ai.framework.CATALOG
import com.localingo.ai.framework.Json
import com.localingo.ai.framework.asJsonObjectOrNull
import com.localingo.ai.framework.getList
import com.localingo.ai.framework.getString
import com.localingo.ai.testkit.ProjectFiles
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class ModelManifestTest {

    @Test
    fun `the manifest of AI_models agrees with the app's catalog`() {
        val manifest = Json.parseObject(File(ProjectFiles.aiModels, "manifest.json").readText(Charsets.UTF_8))
        val files = manifest.getList("files")
        assertEquals(3, files.size)
        for (item in files) {
            val file = assertNotNull(asJsonObjectOrNull(item))
            val entry = assertNotNull(CATALOG.entry(file.getString("catalog_id")), file.getString("catalog_id"))
            assertEquals(entry.fileName, file.getString("file"))
            assertEquals(entry.url, file.getString("source"))
            assertEquals(entry.sizeBytes, (file["size_bytes"] as Number).toLong())
            assertEquals(entry.sha256, file.getString("sha256"))
            assertEquals(entry.license, file.getString("license"))
            assertEquals(entry.memoryNeededMb, (file["memory_needed_mb"] as Number).toLong())
        }
    }

    @Test
    fun `the models measured for a review are pinned and stay out of the app's catalog`() {
        val manifest = Json.parseObject(File(ProjectFiles.aiModels, "manifest.json").readText(Charsets.UTF_8))
        for (item in manifest.getList("review_files")) {
            val file = assertNotNull(asJsonObjectOrNull(item))
            val name = file.getString("file")
            // Not a file of the catalog: the app never offers it.
            for (entry in CATALOG.entries) {
                assertTrue(entry.fileName != name, "$name is in the app's catalog")
            }
            // An address on huggingface.co that names a commit (40 hexadecimal characters) and ends with the file.
            val source = file.getString("source")
            assertTrue(source.startsWith("https://huggingface.co/"), source)
            assertTrue(source.endsWith("/" + name), source)
            val afterResolve = source.substringAfter("/resolve/")
            val commit = afterResolve.substringBefore("/")
            assertTrue(isHex(commit, 40), "$name is not pinned to a commit: $source")
            assertTrue((file["size_bytes"] as Number).toLong() > 0, name)
            assertTrue(isHex(file.getString("sha256"), 64), "$name has no SHA-256")
            assertTrue(file.getString("license").isNotBlank(), "$name has no license")
        }
    }

    // True when [text] has exactly [length] characters, each a lowercase hexadecimal digit.
    private fun isHex(text: String, length: Int): Boolean {
        if (text.length != length) {
            return false
        }
        for (character in text) {
            if (character !in '0'..'9' && character !in 'a'..'f') {
                return false
            }
        }
        return true
    }
}

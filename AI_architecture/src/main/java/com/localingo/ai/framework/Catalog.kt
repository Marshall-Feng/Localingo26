package com.localingo.ai.framework

// Catalog.kt
//
// What this file does: it lists, as data, the model files the app can download: the small understanding model and the two Gemma files that run on the phone. Each entry has its
// address, its exact size and its SHA-256 checksum. It also says which hosts a download may come from, and which entry
// is the default model of each step (DEFAULT_MODELS).
//
// How it fits: the app downloads with the phone's own download service, into the file AiReadWrite.modelFileFor(entry),
// and then calls registerDownloaded, which checks the size and the checksum before the model can be used
// (ModelRegistry.kt). The module itself never downloads anything, and the app bundles no model. The online providers
// are a table of their own (the writers part).

import java.net.URI
import java.net.URISyntaxException

/** What kind of file a catalog entry is: the small model's pack, or a language model file for the phone. */
enum class DownloadKind { BERT_PACK, PHONE_MODEL }

/** The number of bytes in a megabyte, as the app counts it (1024 x 1024). */
private const val BYTES_PER_MEGABYTE: Long = 1024L * 1024L

/**
 * One file the app can download:
 * - [id]: a short name for settings; [name]: what the learner reads; [kind]: what it is.
 * - [fileName]: the name the file is kept under.
 * - [url]: where it comes from (https, on a host of DOWNLOAD_HOSTS).
 * - [sizeBytes] and [sha256] (64 lower-case hexadecimal digits): what the finished file must be.
 * - [license]: the license it is published under; [attribution]: the credit its license asks for (may be empty).
 * - [memoryNeededMb]: the phone memory, in megabytes of 1024 x 1024 bytes, that the model needs in all while it runs
 * (its own peak and room for Android and the app). It is declared when the model is added to the catalog, from
 * published or measured numbers, and the app offers the model only on a phone with at least this much memory
 * (ModelRegistry). Just match that with phone memory the app is running on."
 */
data class CatalogEntry(
    val id: String,
    val name: String,
    val kind: DownloadKind,
    val fileName: String,
    val url: String,
    val sizeBytes: Long,
    val sha256: String,
    val license: String,
    val memoryNeededMb: Long,
    val attribution: String = "",
) {
    /** The size in megabytes (of 1024 x 1024 bytes), rounded up. */
    val megabytes: Int
        get() {
            // Adding one megabyte less one byte before dividing rounds up instead of down.
            return ((sizeBytes + BYTES_PER_MEGABYTE - 1) / BYTES_PER_MEGABYTE).toInt()
        }

    /** The size in gigabytes of 1,000,000,000 bytes (the unit Hugging Face shows), for "about 2.6 GB". */
    val gigabytes: Double
        get() {
            return sizeBytes / 1_000_000_000.0
        }

    /**
     * False while the address is a marked placeholder: the app must not offer a
     * download for it. Every entry of the catalog has its address now; the rule stays as a safe default for a new one.
     */
    val addressIsSet: Boolean
        get() {
            return !url.contains("PLACEHOLDER")
        }

    /** The model this entry becomes when it is installed. */
    val modelId: ModelId
        get() {
            if (kind == DownloadKind.BERT_PACK) {
                return ModelId.Bert(id)
            }
            return ModelId.Phone(id)
        }
}

/** The hosts a download may come from, by exact name (a subdomain is another host). A new host is a product decision. */
val DOWNLOAD_HOSTS: Set<String> = setOf("huggingface.co")

/**
 * The host of [url] when a download may come from it: an https address on a host of DOWNLOAD_HOSTS, on the usual port
 * (443), with no user name in it. Null for anything else, also for text that is not an address. The host is compared
 * in lower case.
 */
fun downloadHostOf(url: String): String? {
    val address: URI
    try {
        address = URI(url)
    } catch (problem: URISyntaxException) {
        return null
    }
    // An address with no host (a relative one, or "https:///x") is refused.
    val rawHost = address.host
    if (rawHost == null) {
        return null
    }
    val host = rawHost.lowercase()
    val scheme = address.scheme
    if (scheme == null || scheme.lowercase() != "https") {
        return null
    }
    if (address.userInfo != null) {
        return null
    }
    // -1 means the address names no port, so the usual https port is used.
    if (address.port != -1 && address.port != 443) {
        return null
    }
    if (host !in DOWNLOAD_HOSTS) {
        return null
    }
    return host
}

/** The files the app can download. */
data class Catalog(val entries: List<CatalogEntry>) {
    /** The entry whose id is [id], or null. */
    fun entry(id: String): CatalogEntry? {
        for (entry in entries) {
            if (entry.id == id) {
                return entry
            }
        }
        return null
    }
}

/**
 * The address of the BERT pack in the team's Hugging Face repository (mdfeng/localingo-multilingual-e5-small-lpack).
 * It names a revision (a commit), not "main", so the file behind it can never change under its SHA-256. Hugging Face
 * answers a request for it with a redirect to its own download servers; the phone's download service follows it, and
 * the finished file is checked by size and SHA-256 before the module accepts it.
 */
const val BERT_PACK_URL: String =
    "https://huggingface.co/mdfeng/localingo-multilingual-e5-small-lpack/resolve/" +
        "96b975209f2d093eac24d9d6efba02a33981cbaa/model.lpack"

/** The catalog: the BERT pack first (the default for understanding), then the language models of the phone (E2B first). */
val CATALOG: Catalog = Catalog(
    listOf(
        CatalogEntry(
            id = "multilingual-e5-small",
            name = "Small understanding model",
            kind = DownloadKind.BERT_PACK,
            fileName = "model.lpack",
            url = BERT_PACK_URL,
            sizeBytes = 123_382_784L,
            sha256 = "7f9d05c39bc58f5497bfa3ebae68e4e63aa04a4af8564586f763f79cc91673e6",
            license = "MIT",
            // The 118 MB pack is read by the module's own engine, with a small working memory: well under 0.3 GB.
            memoryNeededMb = 300L,
            attribution = "Based on intfloat/multilingual-e5-small (MIT license). Packed for Localingo.",
        ),
        CatalogEntry(
            id = "gemma-4-e2b",
            name = "Gemma 4 E2B",
            kind = DownloadKind.PHONE_MODEL,
            fileName = "gemma-4-E2B-it.litertlm",
            url = "https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm/resolve/" +
                "1caa527c1e88b55f046fcd8d2b4265606680663d/gemma-4-E2B-it.litertlm",
            sizeBytes = 2_588_147_712L,
            sha256 = "181938105e0eefd105961417e8da75903eacda102c4fce9ce90f50b97139a63c",
            license = "Apache-2.0",
            // Published peak while it writes on a phone's CPU: about 1.7 GB (0.7 GB on its GPU), plus 1.5 GB for
            // Android and the app. A phone sold as 4 GB (Android reports about 3.6 GB) runs it.
            memoryNeededMb = 3_300L,
        ),
        CatalogEntry(
            id = "gemma-4-e4b",
            name = "Gemma 4 E4B",
            kind = DownloadKind.PHONE_MODEL,
            fileName = "gemma-4-E4B-it.litertlm",
            url = "https://huggingface.co/litert-community/gemma-4-E4B-it-litert-lm/resolve/" +
                "e6a3892a8c22cf87ff99583996149cf3cb32452b/gemma-4-E4B-it.litertlm",
            sizeBytes = 3_659_530_240L,
            sha256 = "0b2a8980ce155fd97673d8e820b4d29d9c7d99b8fa6806f425d969b145bd52e0",
            license = "Apache-2.0",
            // Published peak while it writes on a phone's CPU: about 3.3 GB, plus 1.5 GB for Android and the app. A
            // phone sold as 6 GB (Android reports about 5.5 GB) runs it.
            memoryNeededMb = 4_900L,
        ),
    ),
)

/**
 * The default model of each step when the learner works offline, as the id of a catalog entry: the small model
 * understands, and Gemma 4 E2B writes. These are also the files the local tests run on (AI_models/README.md). It is a
 * statement for people and tests: which model a step really runs on is still the app's rule (ModelChoices in the
 * controller), applied from what the learner chose.
 */
val DEFAULT_MODELS: Map<StepId, String> = linkedMapOf(
    StepId.UNDERSTAND to "multilingual-e5-small",
    StepId.CONVERSATION to "gemma-4-e2b",
    StepId.TRANSLATE to "gemma-4-e2b",
    StepId.PROFILE_UPDATE to "gemma-4-e2b",
    StepId.PHRASE_SET to "gemma-4-e2b",
)

/** The catalog entry of the default model of [step] (see DEFAULT_MODELS), or null when the step has none. */
fun defaultModelFor(step: StepId): CatalogEntry? {
    val id = DEFAULT_MODELS[step]
    if (id == null) {
        return null
    }
    return CATALOG.entry(id)
}


package com.localingo.ai.llm

// Providers.kt
//
// What this file does: it lists, as ONE table of data, the online providers the AI module may send a prompt to, and
// the rules a provider must pass before a prompt is sent to it (checkProvider). Free tiers only, for now: Groq, Google
// Gemini and OpenRouter (only its models whose id ends with ":free"), each used with the learner's own free key.
//
// How it fits: ModelRegistry lists every model of every provider for Settings and the setup; OnlineWriter sends a step's
// request to the chosen provider; askProviderAboutKey (KeyRequest.kt) checks a key with it. A paid provider (OpenAI,
// Anthropic) would be one more entry here, added only with approval. The module's network addresses are these
// and the catalog's (huggingface.co) only. The model ids are starting values that cannot be confirmed offline.

import java.net.URI
import java.net.URISyntaxException

/** The providers of the table. [key] is the text used for the provider in settings, in records and in the keys store. */
enum class ProviderId(val key: String) {
    GEMINI("gemini"),
    GROQ("groq"),
    OPENROUTER("openrouter"),
    ;

    companion object {
        /** The provider whose key is [key], or null when none has it. */
        fun fromKey(key: String): ProviderId? {
            for (provider in entries) {
                if (provider.key == key) {
                    return provider
                }
            }
            return null
        }
    }
}

/**
 * One online provider:
 * - [id] and [name]: who it is, for the code and for the learner.
 * - [baseUrl]: the address of its OpenAI-compatible API (https).
 * - [models]: the model ids it offers; the first one is the default.
 * - [keyUrl]: the page where the learner makes a free key.
 * - [checkUrl]: the address of the one GET that checks a key when the learner connects it (a list of models, or the
 * key's own record; no learner data is in it; on the provider's own host). The key goes in the header [keyHeader],
 * after [keyPrefix].
 * - [freeModelsOnly]: the provider also hosts paid models, so only ids ending with ":free" are accepted.
 * - [answerTokens]: the most tokens an answer may use, thinking included, sent as "max_completion_tokens" (null: the
 * provider's own limit). Groq's own limit is 1024, which cut every translation off in the live run of.
 * - [reasoningEffort]: sent as "reasoning_effort" to the models that think first (the open gpt-oss models), so their
 * thinking leaves room for the answer inside the free tier's tokens a minute (null: not sent).
 */
data class Provider(
    val id: ProviderId,
    val name: String,
    val baseUrl: String,
    val models: List<String>,
    val keyUrl: String,
    val checkUrl: String,
    val freeModelsOnly: Boolean = false,
    val keyHeader: String = "Authorization",
    val keyPrefix: String = "Bearer ",
    val answerTokens: Int? = null,
    val reasoningEffort: String? = null,
) {
    /** The host of [baseUrl], in lower case: the only host a prompt is sent to for this provider. */
    val host: String
        get() {
            return URI(baseUrl).host.lowercase()
        }

    /** The model used when the learner chooses none. */
    val defaultModel: String
        get() {
            return models[0]
        }

    /** The address of the chat call. */
    val chatUrl: String
        get() {
            return baseUrl.trimEnd('/') + "/chat/completions"
        }

    /** True when [model] may be used with this provider: not blank, and ending with ":free" when that is required. */
    fun allows(model: String): Boolean {
        if (model.isBlank()) {
            return false
        }
        if (freeModelsOnly && !model.endsWith(":free")) {
            return false
        }
        return true
    }
}

/** The hosts a prompt may be sent to, by exact name (a subdomain is another host). A new host is a product decision. */
val PROVIDER_HOSTS: Set<String> = setOf("generativelanguage.googleapis.com", "api.groq.com", "openrouter.ai")

/** The free providers. */
val PROVIDERS: List<Provider> = listOf(
    Provider(
        id = ProviderId.GROQ,
        name = "Groq",
        baseUrl = "https://api.groq.com/openai/v1",
        models = listOf("openai/gpt-oss-120b", "openai/gpt-oss-20b"),
        keyUrl = "https://console.groq.com/keys",
        checkUrl = "https://api.groq.com/openai/v1/models",
        answerTokens = 2048,
        reasoningEffort = "low",
    ),
    Provider(
        id = ProviderId.GEMINI,
        name = "Google Gemini",
        baseUrl = "https://generativelanguage.googleapis.com/v1beta/openai",
        models = listOf("gemini-2.5-flash", "gemini-2.0-flash"),
        keyUrl = "https://aistudio.google.com/apikey",
        // The native list of models, which takes the key in its own header (the OpenAI-style list has been unreliable).
        checkUrl = "https://generativelanguage.googleapis.com/v1beta/models",
        keyHeader = "x-goog-api-key",
        keyPrefix = "",
    ),
    Provider(
        id = ProviderId.OPENROUTER,
        name = "OpenRouter",
        baseUrl = "https://openrouter.ai/api/v1",
        models = listOf("meta-llama/llama-3.3-70b-instruct:free", "google/gemma-3-27b-it:free"),
        keyUrl = "https://openrouter.ai/keys",
        // The record of the key itself: OpenRouter's list of models is public and says nothing about a key.
        checkUrl = "https://openrouter.ai/api/v1/key",
        freeModelsOnly = true,
    ),
)

/** The provider with the id [id]. */
fun providerOf(id: ProviderId): Provider {
    for (provider in PROVIDERS) {
        if (provider.id == id) {
            return provider
        }
    }
    // Every ProviderId has an entry in the table, so this is reached only after a mistake in the table itself.
    throw IllegalStateException("the providers table has no entry for ${id.key}")
}

/**
 * Throws IllegalArgumentException, naming the provider, unless [provider] may receive a prompt: its address is https
 * with no user name and no port, its host is one of PROVIDER_HOSTS, its page for a key is https, its key check is an
 * https address on its own host, it offers a model, and every model it offers is allowed. A provider that fails this is
 * never made into a writer.
 */
fun checkProvider(provider: Provider) {
    val name = provider.name
    val address: URI
    try {
        address = URI(provider.baseUrl)
    } catch (problem: URISyntaxException) {
        throw IllegalArgumentException("$name: \"${provider.baseUrl}\" is not an address")
    }
    val scheme = address.scheme
    if (scheme == null || scheme.lowercase() != "https") {
        throw IllegalArgumentException("$name: the address must be https (a key is sent to it)")
    }
    // -1 means the address names no port, so the usual https port (443) is used.
    if (address.userInfo != null || (address.port != -1 && address.port != 443)) {
        throw IllegalArgumentException("$name: the address must have no user name and no port")
    }
    if (provider.host !in PROVIDER_HOSTS) {
        val allowed = PROVIDER_HOSTS.sorted().joinToString(", ")
        throw IllegalArgumentException("$name: ${provider.host} is not a provider of the module. Allowed: $allowed")
    }
    if (!provider.keyUrl.startsWith("https://")) {
        throw IllegalArgumentException("$name: the page for a key must be https")
    }
    // The request that checks a key goes to the provider's own host, over https, and never anywhere else.
    if (!provider.checkUrl.startsWith("https://") || hostOf(provider.checkUrl) != provider.host) {
        throw IllegalArgumentException("$name: the key check must be an https address on ${provider.host}")
    }
    if (provider.models.isEmpty()) {
        throw IllegalArgumentException("$name: it offers no model")
    }
    for (model in provider.models) {
        if (!provider.allows(model)) {
            throw IllegalArgumentException(
                "$name: the model \"$model\" is not free (only ids ending with :free are accepted)")
        }
    }
}

// The host of [url] in lower case, or null when the text is not an address or has no host.
private fun hostOf(url: String): String? {
    try {
        val host = URI(url).host
        if (host == null) {
            return null
        }
        return host.lowercase()
    } catch (problem: Exception) {
        return null
    }
}

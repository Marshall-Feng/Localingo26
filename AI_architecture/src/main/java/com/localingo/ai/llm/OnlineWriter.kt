package com.localingo.ai.llm

// OnlineWriter.kt
//
// What this file does: it is a writer that calls an online provider of the table (Providers.kt) with the learner's own
// key. All the providers speak the OpenAI-compatible chat API: one POST with the model, the temperature and two
// messages (the system prompt and the user message), and the answer comes back in choices[0].message.content.
//
// How it fits: ModelRegistry makes one OnlineWriter for each online model a step runs on. This is the one place where a
// prompt leaves the phone: it goes to the provider the learner chose and nowhere else, through UrlTransport. The key is
// sent in one header, is never written into a message, a log or a record, and is cut out of any text a server sends
// back.

import com.localingo.ai.framework.Json
import com.localingo.ai.framework.JsonException
import com.localingo.ai.framework.JsonObject
import com.localingo.ai.framework.ModelException
import com.localingo.ai.framework.ProblemKind
import com.localingo.ai.framework.RateLimitException
import com.localingo.ai.framework.StoppedException
import com.localingo.ai.framework.asJsonObjectOrNull

/** How long to wait for a connection, and then for the answer, in seconds. The answer arrives all at once. */
const val ONLINE_TIMEOUT_SECONDS: Int = 60

// At most this many characters of a server's text are put into a message.
private const val SHOWN_CHARACTERS: Int = 300

/**
 * A writer that writes with [model] of [provider], authorized by the learner's [apiKey]. Making one throws
 * IllegalArgumentException when the provider is not allowed (checkProvider), the model is not allowed for it, or the key
 * is blank.
 */
class OnlineWriter(
    private val provider: Provider,
    private val model: String,
    private val apiKey: String,
) : Writer {

    // Sends the requests of this writer.
    private val transport: UrlTransport = UrlTransport()

    // True from a stop() until the next request starts. "@Volatile": stop() and the request run on different threads.
    @Volatile
    private var stopped: Boolean = false

    // "init" runs when the writer is made: the provider, the model and the key are checked at once.
    init {
        checkProvider(provider)
        if (!provider.allows(model)) {
            throw IllegalArgumentException("${provider.name}: the model \"$model\" is not allowed (it must be a free one)")
        }
        if (apiKey.isBlank()) {
            throw IllegalArgumentException("${provider.name}: there is no key")
        }
    }

    override fun write(system: String, user: String, temperature: Double): String {
        // A stop() from before this request started does not count.
        stopped = false

        // The request body, in the provider's JSON shape. The order of the keys is kept as it always was.
        val systemMessage: JsonObject = LinkedHashMap()
        systemMessage["role"] = "system"
        systemMessage["content"] = system
        val userMessage: JsonObject = LinkedHashMap()
        userMessage["role"] = "user"
        userMessage["content"] = user
        val request: JsonObject = LinkedHashMap()
        request["model"] = model
        request["temperature"] = temperature
        request["messages"] = listOf(systemMessage, userMessage)
        // The answer budget, and the effort of the models that think first: both are about the room left for the
        // answer.
        val answerTokens = provider.answerTokens
        if (answerTokens != null) {
            request["max_completion_tokens"] = answerTokens
        }
        val reasoningEffort = provider.reasoningEffort
        if (reasoningEffort != null && model.contains("gpt-oss")) {
            request["reasoning_effort"] = reasoningEffort
        }
        val headers = linkedMapOf(
            "Authorization" to "Bearer $apiKey",
            "Content-Type" to "application/json; charset=utf-8",
            "Accept" to "application/json",
        )

        // Send it. Whatever a failure looked like, a request that ended after a stop() was stopped.
        val reply: HttpReply
        try {
            reply = transport.post(provider.chatUrl, headers, Json.stringify(request), ONLINE_TIMEOUT_SECONDS)
        } catch (problem: ModelException) {
            if (stopped && problem !is StoppedException) {
                throw StoppedException()
            }
            throw withoutKey(problem)
        }
        if (stopped) {
            throw StoppedException()
        }
        if (reply.status < 200 || reply.status > 299) {
            throw failureOf(reply)
        }
        return answerOf(reply.body)
    }

    override fun stop() {
        stopped = true
        transport.cancel()
    }

    // The text of the model's answer: choices[0].message.content. Each level is checked, so a reply of another shape is
    // reported in plain words instead of crashing.
    private fun answerOf(body: String): String {
        val reply: JsonObject
        try {
            reply = Json.parseObject(body)
        } catch (problem: JsonException) {
            throw ModelException("the provider did not return JSON (${problem.message}): ${shortened(body)}")
        }
        var content: Any? = null
        val choices = reply["choices"]
        if (choices is List<*> && choices.isNotEmpty()) {
            val choice = asJsonObjectOrNull(choices[0])
            if (choice != null) {
                val message = asJsonObjectOrNull(choice["message"])
                if (message != null) {
                    content = message["content"]
                }
            }
        }
        if (content !is String) {
            throw ModelException("the provider's reply had no message text: ${shortened(body)}")
        }
        return content
    }

    // Turns an HTTP error status of [reply] into a problem a learner can act on.
    private fun failureOf(reply: HttpReply): ModelException {
        val status = reply.status
        if (status == 401 || status == 403) {
            return ModelException("the API key was rejected by ${provider.name}", null, ProblemKind.KEY_REJECTED)
        }
        if (status == 404) {
            return ModelException("${provider.name} does not know the model \"$model\" or the address", null,
                ProblemKind.NOT_FOUND)
        }
        if (status == 429) {
            // The Retry-After header is null when it is missing, and is not a plain number when it is a date.
            var waitSeconds: Int? = null
            val retryAfter = reply.retryAfter
            if (retryAfter != null) {
                waitSeconds = retryAfter.trim().toIntOrNull()
            }
            return RateLimitException(
                "the free tier of ${provider.name} is full for now. Wait a minute and try again", waitSeconds)
        }
        return ModelException("${provider.name} answered $status: ${shortened(reply.body)}")
    }

    // [text] with the key cut out (see withoutKey), and at most SHOWN_CHARACTERS long.
    private fun shortened(text: String): String {
        val cleaned = text.replace(apiKey, "***")
        return cleaned.take(SHOWN_CHARACTERS)
    }

    // The key is never part of a message: a problem whose message holds it is given again with the key cut out.
    private fun withoutKey(problem: ModelException): ModelException {
        val message = problem.message
        if (message != null && message.contains(apiKey)) {
            return ModelException(message.replace(apiKey, "***"), problem.rawOutput, problem.kind)
        }
        return problem
    }
}

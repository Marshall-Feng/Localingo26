package com.localingo.ai.llm

// KeyRequest.kt
//
// What this file does: it sends the one small request that checks a learner's key when they connect a provider. It is
// a GET of the provider's check address (a list of models, or the key's own record) with the key in a header, and
// nothing else: no body, no word of the learner, no profile. Only the status of the answer is read; the body is never
// put into a message, so a server that echoed the key back could never put it on a screen.
//
// How it fits: ModelRegistry.connect calls askProviderAboutKey after checking the key's shape, and stores the key only
// when the answer says it was accepted. The check address is on the provider's own host (checkProvider refuses a
// provider where it is not). The request goes through UrlTransport.

import com.localingo.ai.framework.KeyCheck
import com.localingo.ai.framework.KeyProblem
import com.localingo.ai.framework.ModelException
import com.localingo.ai.framework.StoppedException

/** How long the check waits for the connection, and again for the answer, in seconds. */
const val KEY_CHECK_TIMEOUT_SECONDS: Int = 10

/**
 * Asks [provider] whether it accepts [key] (already trimmed and of the right shape), with one GET through [transport].
 * Never throws for a problem of the network or of the provider: each one is a KeyCheck with its KeyProblem. The
 * messages name the provider and never hold the key. Throws IllegalArgumentException only for a provider the table
 * rules refuse (see checkProvider).
 */
fun askProviderAboutKey(provider: Provider, key: String, transport: UrlTransport): KeyCheck {
    checkProvider(provider)
    val reply: HttpReply
    try {
        val headers = mapOf(provider.keyHeader to provider.keyPrefix + key)
        reply = transport.get(provider.checkUrl, headers, KEY_CHECK_TIMEOUT_SECONDS)
    } catch (stopped: StoppedException) {
        // Nobody stops a key check; if the transport says it was stopped, the key was not checked.
        return KeyCheck.refused(KeyProblem.OTHER, "the check of the key was stopped")
    } catch (problem: ModelException) {
        // The transport's own words (no connection, a host that was not found) never hold the key: the key is only in
        // the header, which no message repeats.
        return KeyCheck.refused(KeyProblem.NO_CONNECTION, "${provider.name} could not be reached: ${problem.message}")
    }
    val status = reply.status
    if (status >= 200 && status <= 299) {
        return KeyCheck.ok("${provider.name} accepted the key")
    }
    if (status == 401 || status == 403) {
        return KeyCheck.refused(KeyProblem.REFUSED, "${provider.name} did not accept this key")
    }
    if (status == 429) {
        return KeyCheck.refused(KeyProblem.RATE_LIMIT, "${provider.name} is busy right now: try again in a moment")
    }
    return KeyCheck.refused(KeyProblem.OTHER, "${provider.name} answered $status: the key could not be checked now")
}

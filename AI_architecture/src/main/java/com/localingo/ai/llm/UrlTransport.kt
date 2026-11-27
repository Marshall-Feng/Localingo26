package com.localingo.ai.llm

// UrlTransport.kt
//
// What this file does: it sends one HTTPS request to an online provider and gives back the answer (HttpReply). It uses
// Java's own HttpURLConnection (no library). It refuses any address that is not https, never follows a redirect (so a
// key is never passed on to another address), and a request can be cancelled from another thread.
//
// How it fits: this is the ONLY file of the AI module that opens a network connection. OnlineWriter sends each
// writing step's request through it, and askProviderAboutKey (KeyRequest.kt) sends the one request that checks a key
// when the learner connects it. Which addresses may be used is decided by the providers table (Providers.kt).

import com.localingo.ai.framework.ModelException
import com.localingo.ai.framework.ProblemKind
import com.localingo.ai.framework.StoppedException
import java.io.IOException
import java.net.ConnectException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URI
import java.net.UnknownHostException

/**
 * What a server answered: the [status] code (200 means OK), the [body] text, and the Retry-After header ([retryAfter],
 * how long to wait after "too many requests") when the server sent one.
 */
data class HttpReply(val status: Int, val body: String, val retryAfter: String?)

/**
 * The words for a connection that failed ([problem]), for a learner: what happened and what to check. The host of
 * [url] is named, never the key. Gives back a ModelException of kind UNREACHABLE.
 */
internal fun describeFailure(problem: IOException, url: String, timeoutSeconds: Int): ModelException {
    // The host of the address, or the whole address when it cannot be read.
    var host = url
    try {
        val parsedHost = URI(url).host
        if (parsedHost != null) {
            host = parsedHost
        }
    } catch (ignored: Exception) {
        // Not an address that can be read: the whole text is named instead.
    }
    val text: String
    if (problem is ConnectException) {
        text = "could not connect to $host (check your internet connection)"
    } else if (problem is SocketTimeoutException) {
        text = "no reply from $host within $timeoutSeconds s"
    } else if (problem is UnknownHostException) {
        text = "could not find $host (check your internet connection)"
    } else {
        text = "could not talk to $host: ${problem.message}"
    }
    return ModelException(text, null, ProblemKind.UNREACHABLE)
}

/** Sends requests with HttpURLConnection, one at a time. */
class UrlTransport {

    // The request in progress, so that cancel() (called from another thread) can close it. Null between requests.
    // "@Volatile" makes a change made on one thread seen at once by the other.
    @Volatile
    private var inFlight: HttpURLConnection? = null

    // True from a cancel() until the next request starts.
    @Volatile
    private var cancelled: Boolean = false

    /** Ends the request in progress at once, so that post() or get() throws StoppedException. Nothing when none runs. */
    fun cancel() {
        // First the flag, then the connection. A request does the opposite (it stores its connection first, then reads
        // the flag), so a cancel() too early to find the connection has set the flag by the time the request reads
        // it, and a later cancel() finds the connection. Either way the request stops.
        cancelled = true
        val connection = inFlight
        if (connection == null) {
            return
        }
        // disconnect() can wait for the server when its answer has begun, and cancel() is called from a thread that
        // must never wait, so a short-lived thread of its own closes the connection. It is a "daemon" thread, so it
        // never keeps the program alive.
        val closer = Thread(Runnable {
            try {
                connection.disconnect()
            } catch (ignored: Throwable) {
                // The connection is being closed anyway; nothing more can be done.
            }
        })
        closer.isDaemon = true
        closer.start()
    }

    /**
     * Sends [body] to the https address [url] with [headers], waits at most [timeoutSeconds] for the connection and again
     * for the answer, and gives back what the server answered, whatever its status. Throws ModelException in plain words
     * (kind UNREACHABLE for no connection, an unknown host or a wait that ran out), and StoppedException when cancel()
     * ended the request.
     */
    fun post(url: String, headers: Map<String, String>, body: String, timeoutSeconds: Int): HttpReply {
        return request("POST", url, headers, body, timeoutSeconds)
    }

    /** Sends a GET with no body (the check of a key). It waits and answers as post() does. */
    fun get(url: String, headers: Map<String, String>, timeoutSeconds: Int): HttpReply {
        return request("GET", url, headers, null, timeoutSeconds)
    }

    // One request of either [method]; a null [body] sends none.
    private fun request(
        method: String,
        url: String,
        headers: Map<String, String>,
        body: String?,
        timeoutSeconds: Int,
    ): HttpReply {
        // A cancel() from before this request started does not count.
        cancelled = false
        try {
            return send(method, url, headers, body, timeoutSeconds)
        } catch (failure: Exception) {
            // cancel() closes the connection while the request waits, and how that fails is up to Java (an IO error,
            // or even an error from inside HttpURLConnection). Whatever it looked like, it was a cancel.
            if (cancelled) {
                throw StoppedException()
            }
            throw failure
        }
    }

    // The request itself. Every failure of the connection becomes a ModelException with a message in plain words.
    private fun send(
        method: String,
        url: String,
        headers: Map<String, String>,
        body: String?,
        timeoutSeconds: Int,
    ): HttpReply {
        if (!url.startsWith("https://")) {
            throw IllegalArgumentException("not an https address: $url")
        }
        val opened = URI.create(url).toURL().openConnection()
        if (opened !is HttpURLConnection) {
            throw ModelException("not an https address: $url")
        }
        val connection: HttpURLConnection = opened
        try {
            // Let cancel() find this request, then read the flag (see cancel() for why in this order).
            inFlight = connection
            if (cancelled) {
                throw StoppedException()
            }
            connection.requestMethod = method
            // The timeouts are in milliseconds.
            connection.connectTimeout = timeoutSeconds * 1000
            connection.readTimeout = timeoutSeconds * 1000
            // Never pass the key on to another address.
            connection.instanceFollowRedirects = false
            // Some hosts refuse Java's default agent name; this one says nothing about the learner.
            connection.setRequestProperty("User-Agent", "localingo")
            for (header in headers.entries) {
                connection.setRequestProperty(header.key, header.value)
            }
            if (body != null) {
                // doOutput = true turns on sending a request body.
                connection.doOutput = true
                val output = connection.outputStream
                try {
                    output.write(body.toByteArray(Charsets.UTF_8))
                } finally {
                    output.close()
                }
            }
            // Opening the output stream is what connects. A cancel() before that found nothing to close, so read the
            // flag again.
            if (cancelled) {
                throw StoppedException()
            }
            // Reading the status is what really sends the request and waits for the answer.
            val status = connection.responseCode
            // A success has its body in inputStream. An error has it in errorStream, which may be null.
            val stream = if (status >= 200 && status <= 299) connection.inputStream else connection.errorStream
            var text = ""
            if (stream != null) {
                try {
                    text = String(stream.readBytes(), Charsets.UTF_8)
                } finally {
                    stream.close()
                }
            }
            return HttpReply(status, text, connection.getHeaderField("Retry-After"))
        } catch (problem: IOException) {
            throw describeFailure(problem, url, timeoutSeconds)
        } finally {
            // This always runs: forget the request, then release the connection.
            inFlight = null
            connection.disconnect()
        }
    }
}

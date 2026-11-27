package com.localingo.ai.bert

// Workers.kt
//
// What this file does: it holds a small fixed set of threads that share the work of one big calculation (a matrix
// product, or the heads of attention), so the small model answers faster on a phone with several processor cores.
//
// How it fits: ModelRegistry makes one Workers (at most 4 threads) the first time the small model is opened and gives it
// to the TransformerEncoder; the encoder and the matrix product (MathKernels.kt) call forBlocks.

import java.util.concurrent.ExecutionException
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.Future
import java.util.concurrent.ThreadFactory

/**
 * A fixed set of [threads] threads (at least 1). The calling thread is one of them: with 1 thread nothing is started
 * and the calling thread does all the work. The helper threads are "daemons", so a program that forgets close() still
 * ends. Use it from one calling thread at a time.
 */
class Workers(threads: Int) : AutoCloseable {

    /** How many threads share a job (at least 1; the calling thread is one of them). */
    val threads: Int = maxOf(1, threads)

    // The helper threads: one fewer than [threads], because the calling thread takes a block itself. Null when there
    // is only one thread.
    private val pool: ExecutorService?

    init {
        if (this.threads > 1) {
            val factory = object : ThreadFactory {
                override fun newThread(job: Runnable): Thread {
                    val thread = Thread(job, "encoder-worker")
                    thread.isDaemon = true
                    return thread
                }
            }
            pool = Executors.newFixedThreadPool(this.threads - 1, factory)
        } else {
            pool = null
        }
    }

    /**
     * Splits the numbers 0 until [count] into at most `threads` blocks of numbers in a row, and calls [body] once for
     * each block with the block's first number and its end (the number after its last), one block on each thread. It
     * returns when every block is done. When a block throws, the first such exception is thrown again here (any others
     * are dropped).
     */
    fun forBlocks(count: Int, body: (from: Int, to: Int) -> Unit) {
        if (count <= 0) {
            return
        }
        // The size of a block, rounded up, so every number is in exactly one block and no block is longer than the
        // first.
        val size = (count + threads - 1) / threads
        val helpers = pool
        if (helpers == null || size >= count) {
            body(0, count)
            return
        }
        // Give every block but the first to the helper threads.
        val futures = ArrayList<Future<*>>()
        var from = size
        while (from < count) {
            val start = from
            val end = minOf(count, from + size)
            futures.add(helpers.submit(Runnable { body(start, end) }))
            from = end
        }
        // The calling thread takes the first block while the helpers take the others.
        var failure: Throwable? = null
        try {
            body(0, size)
        } catch (problem: Throwable) {
            failure = problem
        }
        // Wait for every helper. A helper's exception arrives wrapped in an ExecutionException.
        for (future in futures) {
            try {
                future.get()
            } catch (wrapped: ExecutionException) {
                if (failure == null) {
                    val cause = wrapped.cause
                    if (cause != null) {
                        failure = cause
                    } else {
                        failure = wrapped
                    }
                }
            }
        }
        if (failure != null) {
            throw failure
        }
    }

    /** Stops the helper threads. Calling it twice does nothing. */
    override fun close() {
        val helpers = pool
        if (helpers != null) {
            helpers.shutdownNow()
        }
    }
}

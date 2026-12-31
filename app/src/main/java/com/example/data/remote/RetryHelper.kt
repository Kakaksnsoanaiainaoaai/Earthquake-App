package com.example.data.remote

import com.example.data.config.EndpointConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import java.io.IOException

/**
 * Executes a suspending network operation with bounded exponential backoff.
 * Never retries infinitely and always preserves coroutine cancellation.
 */
suspend fun <T> withExponentialBackoff(
    maxAttempts: Int = EndpointConfig.MAX_RETRY_ATTEMPTS,
    initialDelayMs: Long = EndpointConfig.INITIAL_BACKOFF_MS,
    factor: Double = 2.0,
    block: suspend () -> T
): T {
    var currentDelay = initialDelayMs
    var lastError: Throwable? = null
    repeat(maxAttempts) { attempt ->
        try {
            return block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            lastError = e
            if (attempt < maxAttempts - 1) {
                delay(currentDelay)
                currentDelay = (currentDelay * factor).toLong()
            }
        } catch (e: Exception) {
            lastError = e
            if (attempt < maxAttempts - 1) {
                delay(currentDelay)
                currentDelay = (currentDelay * factor).toLong()
            }
        }
    }
    throw lastError ?: IOException("Unknown network failure after $maxAttempts attempts")
}

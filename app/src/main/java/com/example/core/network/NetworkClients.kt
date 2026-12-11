package com.example.core.network

import com.example.BuildConfig
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.delay
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import java.util.concurrent.TimeUnit

/**
 * Throttles outbound requests per provider host to respect public OSM/Nominatim/Overpass
 * rate limits and protect quotas.
 */
class RequestThrottler(private val minIntervalMs: Long = 1_100L) {
    private val mutex = Mutex()
    private var lastRequestEpochMs: Long = 0L

    suspend fun <T> throttle(block: suspend () -> T): T {
        mutex.withLock {
            val now = System.currentTimeMillis()
            val elapsed = now - lastRequestEpochMs
            if (elapsed < minIntervalMs) {
                delay(minIntervalMs - elapsed)
            }
            lastRequestEpochMs = System.currentTimeMillis()
        }
        return block()
    }
}

class ProviderHttpException(
    val statusCode: Int,
    val provider: String,
    message: String = when (statusCode) {
        429 -> "$provider rate limit reached (HTTP 429). Please retry shortly."
        in 500..599 -> "$provider service temporarily unavailable (HTTP $statusCode)."
        else -> "$provider HTTP $statusCode error."
    }
) : IllegalStateException(message)

class MalformedProviderResponseException(
    val provider: String,
    cause: Throwable? = null
) : IllegalStateException("$provider returned an invalid response payload.", cause)

object NetworkClients {
    internal const val USER_AGENT = "WhatAroundMe-Android/1.0 (https://github.com/sardeeena/Whataroundme; travel-assistant)"

    private val userAgentInterceptor = Interceptor { chain ->
        val request = chain.request().newBuilder()
            .header("User-Agent", USER_AGENT)
            .header("Accept", "application/json")
            .build()
        chain.proceed(request)
    }

    private val httpsOnlyInterceptor = Interceptor { chain ->
        val req = chain.request()
        if (!req.url.isHttps) {
            throw SecurityException("Insecure non-HTTPS request blocked: ${req.url.host}")
        }
        chain.proceed(req)
    }

    val okHttpClient: OkHttpClient by lazy {
        val builder = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .callTimeout(35, TimeUnit.SECONDS)
            .addInterceptor(httpsOnlyInterceptor)
            .addInterceptor(userAgentInterceptor)

        if (BuildConfig.DEBUG) {
            val logger = HttpLoggingInterceptor().apply {
                level = HttpLoggingInterceptor.Level.BASIC
            }
            builder.addInterceptor(logger)
        }
        builder.build()
    }
}

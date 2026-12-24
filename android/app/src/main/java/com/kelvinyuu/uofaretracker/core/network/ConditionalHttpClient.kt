package com.kelvinyuu.uofaretracker.core.network

import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

sealed interface HttpFetchResult {
    data class Modified(
        val body: String,
        val etag: String?,
        val lastModified: String?,
        val finalUrl: String,
    ) : HttpFetchResult

    data object NotModified : HttpFetchResult

    data class HttpError(
        val code: Int,
        val message: String,
    ) : HttpFetchResult
}

/**
 * Polite OkHttp wrapper supporting conditional GET (`If-None-Match` / `If-Modified-Since`)
 * to minimize bandwidth and server load when polling official HK Express pages and feeds.
 */
@Singleton
class ConditionalHttpClient @Inject constructor(
    private val okHttpClient: OkHttpClient,
) {
    suspend fun fetch(
        url: String,
        etag: String? = null,
        lastModified: String? = null,
        extraHeaders: Map<String, String> = emptyMap(),
    ): HttpFetchResult = withContext(Dispatchers.IO) {
        try {
            val requestBuilder = Request.Builder()
                .url(url)
                .get()
                .header("User-Agent", DEFAULT_USER_AGENT)
                .header("Accept", DEFAULT_ACCEPT)
                .header("Accept-Language", "zh-HK,zh-CN;q=0.9,zh;q=0.8,en;q=0.7")

            if (!etag.isNullOrBlank()) {
                requestBuilder.header("If-None-Match", etag)
            }
            if (!lastModified.isNullOrBlank()) {
                requestBuilder.header("If-Modified-Since", lastModified)
            }
            extraHeaders.forEach { (name, value) ->
                requestBuilder.header(name, value)
            }

            okHttpClient.newCall(requestBuilder.build()).execute().use { response ->
                when (response.code) {
                    304 -> HttpFetchResult.NotModified
                    in 200..299 -> {
                        val body = response.body?.string().orEmpty()
                        HttpFetchResult.Modified(
                            body = body,
                            etag = response.header("ETag"),
                            lastModified = response.header("Last-Modified"),
                            finalUrl = response.request.url.toString(),
                        )
                    }
                    else -> HttpFetchResult.HttpError(
                        code = response.code,
                        message = response.message.ifBlank { "HTTP ${response.code}" },
                    )
                }
            }
        } catch (e: IOException) {
            HttpFetchResult.HttpError(
                code = -1,
                message = e.message ?: "Network I/O error",
            )
        } catch (e: IllegalArgumentException) {
            HttpFetchResult.HttpError(
                code = -2,
                message = e.message ?: "Invalid URL: $url",
            )
        }
    }

    companion object {
        const val DEFAULT_USER_AGENT =
            "UoFareTracker/1.0 (+https://github.com/Kelvin-Yuu/uo-fare-tracker; personal flight alert client)"
        private const val DEFAULT_ACCEPT =
            "text/html,application/xhtml+xml,application/xml;q=0.9,application/json;q=0.8,*/*;q=0.7"
    }
}

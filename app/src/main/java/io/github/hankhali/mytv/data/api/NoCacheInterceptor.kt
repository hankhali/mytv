package io.github.hankhali.mytv.data.api

import okhttp3.Interceptor
import okhttp3.Response

/**
 * Asks every server and proxy on the way for a fresh answer. Together with the unique "_" query
 * value added in [XtreamApi], this stops stale lists being served from somebody's cache.
 */
class NoCacheInterceptor(private val userAgent: String) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request().newBuilder()
            .header("Cache-Control", "no-cache, no-store")
            .header("Pragma", "no-cache")
            .header("User-Agent", userAgent)
            .build()
        return chain.proceed(request)
    }
}

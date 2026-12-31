package io.github.hankhali.mytv.data.api

import okhttp3.Interceptor
import okhttp3.Response

/**
 * Asks every server and proxy on the way for a fresh answer. Together with the unique "_" query
 * value added in [XtreamApi], this stops stale lists being served from somebody's cache.
 */
class NoCacheInterceptor : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val original = chain.request()
        val request = original.newBuilder()
            .header("Cache-Control", "no-cache, no-store")
            .header("Pragma", "no-cache")
            // XtreamApi names the agent per request while it looks for one the provider accepts.
            .header("User-Agent", original.header("User-Agent") ?: UserAgents.current)
            .build()
        return chain.proceed(request)
    }
}

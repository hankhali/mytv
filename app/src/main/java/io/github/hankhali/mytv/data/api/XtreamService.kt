package io.github.hankhali.mytv.data.api

import okhttp3.ResponseBody
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.QueryMap
import retrofit2.http.Url

/** Raw access to a provider. Bodies are parsed by [XtreamApi] so bad JSON can be handled gently. */
@JvmSuppressWildcards
interface XtreamService {
    @GET
    suspend fun get(
        @Header("User-Agent") userAgent: String,
        @Url url: String,
        @QueryMap params: Map<String, String>,
    ): ResponseBody
}

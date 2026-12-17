package com.example.mas_cake1.data.remote

import com.example.mas_cake1.BuildConfig
import okhttp3.HttpUrl.Companion.toHttpUrl
import retrofit2.Retrofit

class ApiClient(sessions: SessionStore) {
    private val baseUrl = BuildConfig.BASE_URL.toHttpUrl().also {
        require(it.isHttps) { "Release BASE_URL must use HTTPS" }
        require(it.encodedUsername.isEmpty() && it.encodedPassword.isEmpty()) { "BASE_URL cannot contain credentials" }
    }
    private class Credentials(val token: String?)

    private val client = bakeryHttp { chain ->
        val request = chain.request()
        val path = request.url.encodedPath
        val protected = path == "/api/v1/me" || path.startsWith("/api/v1/shop/admin/") ||
            path.startsWith("/api/v1/shop/orders")
        val token = if (protected) request.tag(Credentials::class.java)?.token else null
        if (protected && (token == null || token != sessions.session.value?.accessToken)) {
            throw java.io.IOException("Session changed")
        }
        val authorized = request.newBuilder().header("Accept", "application/json").apply {
            if (token != null) header("Authorization", "Bearer $token")
        }.build()
        chain.proceed(authorized).also { response ->
            if (response.code == 401 && token != null) sessions.clearIfToken(token)
        }
    }.build()

    val retrofit: Retrofit = Retrofit.Builder()
        .baseUrl(baseUrl)
        // Bind before OkHttp queues the request, so it cannot run as the next account.
        .callFactory { request ->
            val credentials = Credentials(sessions.session.value?.accessToken)
            client.newCall(request.newBuilder().tag(Credentials::class.java, credentials).build())
        }
        .addConverterFactory(ApiJsonConverterFactory())
        .build()
}

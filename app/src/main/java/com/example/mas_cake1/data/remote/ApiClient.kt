package com.example.mas_cake1.data.remote

import com.example.mas_cake1.BuildConfig
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import java.util.concurrent.TimeUnit

class ApiClient(sessions: SessionStore) {
    private val baseUrl = BuildConfig.BASE_URL.toHttpUrl().also {
        require(BuildConfig.DEBUG || it.isHttps) { "Release BASE_URL must use HTTPS" }
        require(it.encodedUsername.isEmpty() && it.encodedPassword.isEmpty()) { "BASE_URL cannot contain credentials" }
    }
    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .callTimeout(45, TimeUnit.SECONDS)
        .retryOnConnectionFailure(false)
        .followRedirects(false)
        .followSslRedirects(false)
        .addInterceptor { chain ->
            val request = chain.request()
            val isAuth = request.url.encodedPath.endsWith("/auth/login") || request.url.encodedPath.endsWith("/auth/register")
            val token = sessions.session.value?.accessToken.takeUnless { isAuth }
            val authorized = request.newBuilder().header("Accept", "application/json").apply {
                if (token != null) header("Authorization", "Bearer $token")
            }.build()
            chain.proceed(authorized).also { response ->
                if (response.code == 401 && token != null) sessions.clearIfToken(token)
            }
        }
        .build()

    val retrofit: Retrofit = Retrofit.Builder()
        .baseUrl(baseUrl)
        .client(client)
        .addConverterFactory(ApiJsonConverterFactory())
        .build()
}

package com.example.mas_cake1.data.remote

import okhttp3.ConnectionPool
import okhttp3.OkHttpClient
import okhttp3.Protocol
import java.io.IOException
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLException

// Separate pools for images and API traffic. HTTP/2 stream resets on this origin can stall a whole grid.
internal fun bakeryHttp(session: okhttp3.Interceptor? = null) = OkHttpClient.Builder()
    .apply { if (session != null) addInterceptor(session) }
    .protocols(listOf(Protocol.HTTP_1_1))
    .connectionPool(ConnectionPool(5, 10, TimeUnit.SECONDS))
    .connectTimeout(8, TimeUnit.SECONDS)
    .readTimeout(12, TimeUnit.SECONDS)
    .writeTimeout(30, TimeUnit.SECONDS)
    .callTimeout(45, TimeUnit.SECONDS)
    .retryOnConnectionFailure(false)
    .followRedirects(false)
    .addInterceptor { chain ->
        val request = chain.request()
        try {
            chain.proceed(request)
        } catch (error: IOException) {
            if (request.method != "GET" || chain.call().isCanceled() || error is SSLException) throw error
            chain.proceed(request)
        }
    }
    .addInterceptor(HttpTrace)

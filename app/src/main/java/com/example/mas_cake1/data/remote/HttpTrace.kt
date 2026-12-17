package com.example.mas_cake1.data.remote

import android.util.Log
import okhttp3.Interceptor
import okhttp3.Response
import java.io.IOException

/** Opt in with adb setprop log.tag.MasHttp DEBUG. Never log headers, bodies or arbitrary queries. */
internal object HttpTrace : Interceptor {
    private const val TAG = "MasHttp"

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        if (!Log.isLoggable(TAG, Log.DEBUG)) return chain.proceed(request)
        val url = request.url.newBuilder().query(null).fragment(null).apply {
            for (name in listOf("limit", "offset")) {
                request.url.queryParameter(name)?.toIntOrNull()?.let { addQueryParameter(name, it.toString()) }
            }
        }.build()
        val keyed = if (request.header("Idempotency-Key") != null) " keyed" else ""
        val label = "${request.method} $url$keyed"
        return try {
            chain.proceed(request).also { Log.d(TAG, "$label HTTP ${it.code}") }
        } catch (error: IOException) {
            val outcome = if (chain.call().isCanceled()) "cancelled" else error.javaClass.simpleName
            Log.d(TAG, "$label $outcome")
            throw error
        }
    }
}

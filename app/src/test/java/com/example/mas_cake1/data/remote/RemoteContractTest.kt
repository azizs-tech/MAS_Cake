package com.example.mas_cake1.data.remote

import com.example.mas_cake1.BuildConfig
import org.junit.Assert.*
import org.junit.Test
import retrofit2.http.Header
import java.net.SocketTimeoutException
import javax.net.ssl.SSLException

class RemoteContractTest {
    @Test fun bakeryOrigin() {
        assertEquals("https://2.26.125.3/", BuildConfig.BASE_URL)
    }

    @Test fun onlyCreationRequiresIdempotency() {
        val keyed = ShopApi::class.java.declaredMethods.filter { method ->
            method.parameterAnnotations.flatten().filterIsInstance<Header>().any { it.value == "Idempotency-Key" }
        }
        assertEquals(setOf("createCake", "checkout"), keyed.map { it.name }.toSet())
    }

    @Test fun transportFailuresAreDistinguishable() {
        assertEquals("TLS", SSLException("").toUiError().reason)
        assertEquals("TIMEOUT", SocketTimeoutException().toUiError().reason)
    }
}

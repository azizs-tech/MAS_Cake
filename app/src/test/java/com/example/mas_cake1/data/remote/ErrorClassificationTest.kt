package com.example.mas_cake1.data.remote

import com.example.mas_cake1.data.AppSettings
import com.google.gson.JsonNull
import com.google.gson.JsonParser
import com.google.gson.JsonPrimitive
import com.google.gson.stream.MalformedJsonException
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.Call
import retrofit2.HttpException
import retrofit2.Retrofit
import retrofit2.http.GET
import java.io.EOFException
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.util.concurrent.TimeUnit

class ErrorClassificationTest {
    private val server = MockWebServer()
    private lateinit var api: SettingsApi

    interface SettingsApi {
        @GET("api/v1/shop/settings")
        fun settings(): Call<SettingsDto>
    }

    @Before
    fun setUp() {
        server.start()
        api = Retrofit.Builder()
            .baseUrl(server.url("/"))
            .client(OkHttpClient.Builder().retryOnConnectionFailure(false).readTimeout(2, TimeUnit.SECONDS).build())
            .addConverterFactory(ApiJsonConverterFactory())
            .build()
            .create(SettingsApi::class.java)
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun malformedJsonIOExceptionIsAContractError() {
        assertContractError(MalformedJsonException(SECRET))
    }

    @Test
    fun http200InvalidJsonIsAContractErrorAndTheNextRequestRecovers() {
        server.enqueue(jsonResponse("{invalid json"))
        assertContractError(requestFailure())

        server.enqueue(jsonResponse(VALID_SETTINGS))
        assertEquals("09:00", api.settings().execute().body()?.openTime)
        assertEquals(2, server.requestCount)
    }

    @Test
    fun completeResponseWithUnfinishedJsonIsAContractError() {
        server.enqueue(jsonResponse("{\"discountPercent\":"))
        assertContractError(requestFailure())
    }

    @Test
    fun incompatibleJsonShapeIsAContractError() {
        server.enqueue(jsonResponse("{\"discountPercent\":{}}"))
        assertContractError(requestFailure())
    }

    @Test
    fun nullResponseIsAContractError() {
        server.enqueue(jsonResponse("null"))
        assertContractError(requestFailure())
    }

    @Test
    fun emptySettingsObjectIsAContractError() {
        server.enqueue(jsonResponse("{}"))
        assertContractError(requestFailure())
    }

    @Test
    fun missingSettingsFieldsAreContractErrors() {
        for (field in JsonParser.parseString(VALID_SETTINGS).asJsonObject.keySet()) {
            val body = JsonParser.parseString(VALID_SETTINGS).asJsonObject.apply { remove(field) }
            server.enqueue(jsonResponse(body.toString()))
            assertContractError(requestFailure())
        }
    }

    @Test
    fun nullSettingsFieldsAreContractErrors() {
        for (field in JsonParser.parseString(VALID_SETTINGS).asJsonObject.keySet()) {
            val body = JsonParser.parseString(VALID_SETTINGS).asJsonObject.apply { add(field, JsonNull.INSTANCE) }
            server.enqueue(jsonResponse(body.toString()))
            assertContractError(requestFailure())
        }
    }

    @Test
    fun coercedSettingsFieldTypesAreContractErrors() {
        for ((field, value) in listOf(
            "promoEnabled" to JsonPrimitive("true"),
            "discountPercent" to JsonPrimitive("15"),
            "deliveryFee" to JsonPrimitive(1.5),
            "freeDeliveryFrom" to JsonPrimitive("7000"),
            "openTime" to JsonPrimitive(900),
            "closeTime" to JsonPrimitive(2100),
            "contactPhone" to JsonPrimitive(70000000000L)
        )) {
            val body = JsonParser.parseString(VALID_SETTINGS).asJsonObject.apply { add(field, value) }
            server.enqueue(jsonResponse(body.toString()))
            assertContractError(requestFailure())
        }
    }

    @Test
    fun invalidSettingsValuesAreContractErrorsBeforeInstallation() {
        for ((field, value) in listOf(
            "discountPercent" to JsonPrimitive(-1),
            "discountPercent" to JsonPrimitive(101),
            "deliveryFee" to JsonPrimitive(-1),
            "deliveryFee" to JsonPrimitive(1_000_001),
            "freeDeliveryFrom" to JsonPrimitive(-1),
            "freeDeliveryFrom" to JsonPrimitive(1_000_000_001),
            "openTime" to JsonPrimitive("25:00"),
            "openTime" to JsonPrimitive("22:00"),
            "closeTime" to JsonPrimitive("09:00"),
            "contactPhone" to JsonPrimitive("invalid")
        )) {
            val body = JsonParser.parseString(VALID_SETTINGS).asJsonObject.apply { add(field, value) }
            server.enqueue(jsonResponse(body.toString()))
            assertContractError(requestFailure(installSettings = true))
        }
    }

    @Test
    fun validSettingsPreserveLocalPreferencesAndProfile() {
        val current = AppSettings(isEnglish = false, darkMode = true, userName = "Saved name", userPhone = "+71111111111", userEmail = "saved@example.test")
        server.enqueue(jsonResponse(VALID_SETTINGS))

        val updated = requireNotNull(api.settings().execute().body()).applyTo(current)
        assertEquals(current.copy(promoEnabled = true, discountPercent = 15, deliveryFee = 300, freeDeliveryFrom = 7000,
            openTime = "09:00", closeTime = "21:00", contactPhone = "+70000000000"), updated)
    }

    @Test
    fun interruptedHttpBodyIsAConnectionError() {
        server.enqueue(jsonResponse(VALID_SETTINGS.dropLast(1) + ",\"padding\":\"" + "x".repeat(8192) + "\"}")
            .setSocketPolicy(SocketPolicy.DISCONNECT_DURING_RESPONSE_BODY))

        val failure = requestFailure()
        assertTrue(failure is IOException)
        assertConnectionError(failure)
    }

    @Test
    fun transportErrorsIncludingAnUnprovenEofRemainConnectionErrors() {
        listOf(ConnectException(SECRET), SocketTimeoutException(SECRET), EOFException(SECRET), IOException(SECRET))
            .forEach(::assertConnectionError)
    }

    @Test
    fun http500IsAServerErrorWithoutRawServerText() {
        server.enqueue(jsonResponse("{\"message\":\"$SECRET\"}").setResponseCode(500))

        val error = requestFailure().toUiError()
        assertEquals("Server error (500). Please retry.", error.text(true))
        assertEquals("Ошибка сервера (500). Повторите попытку.", error.text(false))
        assertNoSecrets(error)
    }

    @Test
    fun http429RemainsARateLimitError() {
        server.enqueue(jsonResponse("{\"message\":\"$SECRET\"}").setResponseCode(429))

        val error = requestFailure().toUiError()
        assertEquals("Too many requests. Please try later.", error.text(true))
        assertEquals("Слишком много запросов. Повторите позже.", error.text(false))
        assertNoSecrets(error)
    }

    private fun requestFailure(installSettings: Boolean = false): Throwable {
        try {
            val response = api.settings().execute()
            if (!response.isSuccessful) return HttpException(response)
            if (installSettings) response.body()?.applyTo(AppSettings())
        } catch (failure: Exception) {
            return failure
        }
        throw AssertionError("Expected an unsuccessful API request")
    }

    private fun assertContractError(failure: Throwable) {
        val error = failure.toUiError()
        assertEquals("The server response does not match the API contract.", error.text(true))
        assertEquals("Ответ сервера не соответствует контракту API.", error.text(false))
        assertNoSecrets(error)
    }

    private fun assertConnectionError(failure: Throwable) {
        val error = failure.toUiError()
        assertEquals("Cannot connect to the server. Check your connection and server address.", error.text(true))
        assertEquals("Нет связи с сервером. Проверьте сеть и адрес сервера.", error.text(false))
        assertNoSecrets(error)
    }

    private fun assertNoSecrets(error: UiError) {
        listOf(error.text(true), error.text(false)).forEach { message ->
            assertFalse(message.contains(SECRET))
            assertFalse(message.contains("Exception"))
        }
    }

    private fun jsonResponse(body: String) = MockResponse().setHeader("Content-Type", "application/json").setBody(body)

    companion object {
        private const val SECRET = "private-token-and-exception-details"
        private const val VALID_SETTINGS = """{"promoEnabled":true,"discountPercent":15,"deliveryFee":300,"freeDeliveryFrom":7000,"openTime":"09:00","closeTime":"21:00","contactPhone":"+70000000000"}"""
    }
}

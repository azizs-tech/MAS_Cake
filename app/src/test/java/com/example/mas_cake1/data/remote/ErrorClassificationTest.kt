package com.example.mas_cake1.data.remote

import com.example.mas_cake1.data.AppSettings
import com.google.gson.JsonNull
import com.google.gson.JsonParser
import com.google.gson.JsonPrimitive
import com.google.gson.stream.MalformedJsonException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import com.example.mas_cake1.BuildConfig
import okhttp3.ResponseBody.Companion.asResponseBody
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import retrofit2.Response
import retrofit2.HttpException
import retrofit2.Retrofit
import java.io.EOFException
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException

class ErrorClassificationTest {
    private val converter = Retrofit.Builder()
        .baseUrl(BuildConfig.BASE_URL)
        .addConverterFactory(ApiJsonConverterFactory())
        .build()
        .responseBodyConverter<SettingsDto>(SettingsDto::class.java, emptyArray())

    private fun settings(json: String) = requireNotNull(converter.convert(json.toResponseBody()))

    private fun invalidSettings(json: String) {
        val failure = runCatching { settings(json).applyTo(AppSettings()) }.exceptionOrNull()
        assertContractError(requireNotNull(failure))
    }

    @Test
    fun malformedJsonIOExceptionIsAContractError() {
        assertContractError(MalformedJsonException(SECRET))
    }

    @Test
    fun http200InvalidJsonIsAContractErrorAndTheNextRequestRecovers() {
        invalidSettings("{invalid json")

        assertEquals("09:00", settings(VALID_SETTINGS).openTime)
    }

    @Test
    fun completeResponseWithUnfinishedJsonIsAContractError() {
        invalidSettings("{\"discountPercent\":")
    }

    @Test
    fun incompatibleJsonShapeIsAContractError() {
        invalidSettings("{\"discountPercent\":{}}")
    }

    @Test
    fun nullResponseIsAContractError() {
        invalidSettings("null")
    }

    @Test
    fun emptySettingsObjectIsAContractError() {
        invalidSettings("{}")
    }

    @Test
    fun missingSettingsFieldsAreContractErrors() {
        for (field in JsonParser.parseString(VALID_SETTINGS).asJsonObject.keySet()) {
            val body = JsonParser.parseString(VALID_SETTINGS).asJsonObject.apply { remove(field) }
            invalidSettings(body.toString())
        }
    }

    @Test
    fun nullSettingsFieldsAreContractErrors() {
        for (field in JsonParser.parseString(VALID_SETTINGS).asJsonObject.keySet()) {
            val body = JsonParser.parseString(VALID_SETTINGS).asJsonObject.apply { add(field, JsonNull.INSTANCE) }
            invalidSettings(body.toString())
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
            invalidSettings(body.toString())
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
            invalidSettings(body.toString())
        }
    }

    @Test
    fun validSettingsPreserveLocalPreferencesAndProfile() {
        val current = AppSettings(isEnglish = false, darkMode = true, userName = "Saved name", userPhone = "+71111111111", userEmail = "saved@example.test")

        val updated = settings(VALID_SETTINGS).applyTo(current)
        assertEquals(current.copy(promoEnabled = true, discountPercent = 15, deliveryFee = 300, freeDeliveryFrom = 7000,
            openTime = "09:00", closeTime = "21:00", contactPhone = "+70000000000"), updated)
    }

    @Test
    fun interruptedHttpBodyIsAConnectionError() {
        val bytes = Buffer().writeUtf8(VALID_SETTINGS)
        val incomplete = bytes.asResponseBody(contentLength = bytes.size + 1)
        val failure = runCatching { converter.convert(incomplete) }.exceptionOrNull()
        assertTrue(failure is IOException)
        assertConnectionError(requireNotNull(failure))
    }

    @Test
    fun transportErrorsIncludingAnUnprovenEofRemainConnectionErrors() {
        listOf(ConnectException(SECRET), EOFException(SECRET), IOException(SECRET))
            .forEach(::assertConnectionError)
        val timeout = SocketTimeoutException(SECRET).toUiError()
        assertEquals("TIMEOUT", timeout.reason)
        assertNoSecrets(timeout)
    }

    @Test
    fun http500IsAServerErrorWithoutRawServerText() {
        val error = HttpException(Response.error<Unit>(500, "{\"message\":\"$SECRET\"}".toResponseBody())).toUiError()
        assertEquals("Server error (500). Please retry.", error.text(true))
        assertEquals("Ошибка сервера (500). Повторите попытку.", error.text(false))
        assertNoSecrets(error)
    }

    @Test
    fun http429RemainsARateLimitError() {
        val error = HttpException(Response.error<Unit>(429, "{\"message\":\"$SECRET\"}".toResponseBody())).toUiError()
        assertEquals("Too many requests. Please try later.", error.text(true))
        assertEquals("Слишком много запросов. Повторите позже.", error.text(false))
        assertNoSecrets(error)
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

    companion object {
        private const val SECRET = "private-token-and-exception-details"
        private const val VALID_SETTINGS = """{"promoEnabled":true,"discountPercent":15,"deliveryFee":300,"freeDeliveryFrom":7000,"openTime":"09:00","closeTime":"21:00","contactPhone":"+70000000000"}"""
    }
}

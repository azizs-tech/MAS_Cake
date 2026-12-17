package com.example.mas_cake1.data.remote

import com.google.gson.Gson
import com.google.gson.JsonParser
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.*
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response

class CheckoutContractTest {
    private val id = "55555555-5555-4555-8555-555555555555"

    @Test fun journalPreservesQuoteOnRetryWithoutAddingItToLegacyRequests() {
        val gson = Gson()
        val legacy = CheckoutRequest("Anna", "+79991234567", false, "", "2026-12-20T14:00:00+03:00",
            "", listOf(CartItemDto("cake", 1.5, 1)))
        val request = gson.toJsonTree(legacy).asJsonObject
        assertFalse(request.has("quoteId"))
        request.addProperty("quoteId", id)
        val restored = gson.fromJson(request, CheckoutRequest::class.java)
        assertEquals(request, JsonParser.parseString(gson.toJson(restored)))
    }

    @Test fun dateErrorsExplainWhichTimeToChange() {
        for (code in listOf("INVALID_DATETIME", "DATETIME_NOT_FUTURE", "OUTSIDE_BUSINESS_HOURS")) {
            val body = """{"code":"VALIDATION_ERROR","fieldErrors":[{"field":"dateTime","code":"$code"}]}"""
            val issue = HttpException(Response.error<Unit>(400, body.toResponseBody())).toUiError()
            assertEquals(code, issue.reason)
            assertNotEquals("Проверьте введённые данные.", issue.russian)
        }
    }

    @Test fun rejectedQuotesRequireNewConfirmation() {
        for (code in listOf("QUOTE_CHANGED", "QUOTE_EXPIRED", "QUOTE_MISMATCH", "QUOTE_REQUIRED", "QUOTE_NOT_FOUND")) {
            val status = when (code) { "QUOTE_REQUIRED" -> 400; "QUOTE_NOT_FOUND" -> 404; else -> 409 }
            val body = """{"code":"$code"}"""
            val issue = HttpException(Response.error<Unit>(status, body.toResponseBody())).toUiError()
            assertEquals(code, issue.reason)
        }
    }
}

package com.example.mas_cake1.data.remote

import com.google.gson.GsonBuilder
import com.google.gson.JsonObject
import com.google.gson.JsonParseException
import com.google.gson.Strictness
import com.google.gson.stream.MalformedJsonException
import okhttp3.RequestBody
import okhttp3.ResponseBody
import okhttp3.ResponseBody.Companion.toResponseBody
import retrofit2.Converter
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.io.EOFException
import java.lang.reflect.Type

/** A complete HTTP body with invalid JSON, distinct from an interrupted body read. */
internal class ApiResponseFormatException(cause: Exception) :
    JsonParseException("Invalid JSON server response", cause)

internal class ApiJsonConverterFactory : Converter.Factory() {
    private val gson = GsonBuilder().setStrictness(Strictness.STRICT).create()
    private val delegate = GsonConverterFactory.create(gson)

    override fun responseBodyConverter(
        type: Type,
        annotations: Array<Annotation>,
        retrofit: Retrofit
    ): Converter<ResponseBody, *>? {
        val converter = delegate.responseBodyConverter(type, annotations, retrofit) ?: return null
        return Converter<ResponseBody, Any?> { body ->
            val contentType = body.contentType()
            // Finish the transport read first. A disconnect or timeout must retain its IOException.
            val bytes = body.bytes()
            try {
                val converted = converter.convert(bytes.toResponseBody(contentType))
                    ?: throw JsonParseException("Missing JSON response")
                if (type == SettingsDto::class.java) validateSettings(bytes.toResponseBody(contentType))
                converted
            } catch (error: Exception) {
                when (error) {
                    is JsonParseException, is MalformedJsonException, is EOFException,
                    is IllegalStateException, is NumberFormatException -> throw ApiResponseFormatException(error)
                    else -> throw error
                }
            }
        }
    }

    override fun requestBodyConverter(
        type: Type,
        parameterAnnotations: Array<Annotation>,
        methodAnnotations: Array<Annotation>,
        retrofit: Retrofit
    ): Converter<*, RequestBody>? = delegate.requestBodyConverter(type, parameterAnnotations, methodAnnotations, retrofit)

    private fun validateSettings(body: ResponseBody) {
        val data = body.use { gson.fromJson(it.charStream(), JsonObject::class.java) }
        fun field(name: String) = data?.get(name)?.takeIf { it.isJsonPrimitive }?.asJsonPrimitive

        // Gson defaults missing primitives and coerces strings/numbers; the API requires these fields and types.
        val valid = field("promoEnabled")?.isBoolean == true &&
            listOf("openTime", "closeTime", "contactPhone").all { field(it)?.isString == true } &&
            listOf("discountPercent", "deliveryFee", "freeDeliveryFrom").all { name ->
                field(name)?.let { value ->
                    value.isNumber && runCatching { value.asBigDecimal.longValueExact() }.isSuccess
                } == true
            }
        if (!valid) throw JsonParseException("Invalid settings response")
    }
}

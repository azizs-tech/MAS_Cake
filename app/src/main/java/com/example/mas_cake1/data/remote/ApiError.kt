package com.example.mas_cake1.data.remote

import com.google.gson.JsonParseException
import com.google.gson.stream.MalformedJsonException
import org.json.JSONObject
import retrofit2.HttpException
import java.io.IOException

data class UiError(val english: String, val russian: String, val reason: String? = null) {
    fun text(english: Boolean) = if (english) this.english else russian
}

data class LoadState(val loading: Boolean = false, val loaded: Boolean = false, val error: UiError? = null)
class DisplayException(val error: UiError) : Exception(error.english)

fun Throwable.toUiError(): UiError = when (this) {
    is DisplayException -> error
    is HttpException -> {
        val body = runCatching { JSONObject(response()?.errorBody()?.string().orEmpty()) }.getOrNull()
        val message = body?.optString("message").orEmpty()
        val reason = body?.optString("code")
        val dateError = body?.optJSONArray("fieldErrors")?.let { fields ->
            (0 until fields.length()).firstNotNullOfOrNull { index ->
                fields.optJSONObject(index)?.takeIf { it.optString("field") == "dateTime" }?.optString("code")
            }
        }
        val checkoutIssue = when (reason) {
            "VALIDATION_ERROR" -> when (dateError) {
                "INVALID_DATETIME" -> UiError("Select a date and time.", "Выберите дату и время получения.", dateError)
                "DATETIME_NOT_FUTURE" -> UiError("Select a time in the future.", "Выберите дату и время в будущем.", dateError)
                "OUTSIDE_BUSINESS_HOURS" -> UiError("Choose a time during opening hours (Moscow time).",
                    "Выберите время в часы работы кондитерской по Москве.", dateError)
                else -> null
            }
            "QUOTE_CHANGED" -> UiError("The order changed. Review the new total.", "Стоимость или состав заказа изменились. Проверьте сумму ещё раз.", reason)
            "QUOTE_EXPIRED" -> UiError("The total expired. Calculate it again.", "Срок расчёта истёк. Рассчитайте сумму заново.", reason)
            "QUOTE_MISMATCH", "QUOTE_REQUIRED", "QUOTE_NOT_FOUND" -> UiError("Review the order total again.", "Проверьте итоговую сумму ещё раз.", reason)
            "INVALID_STATUS_TRANSITION" -> UiError("Order status has changed. Check the updated order.",
                "Статус изменился. Проверьте обновлённый заказ.", reason)
            "OUT_OF_STOCK" -> UiError("Check item availability and quantities in the cart.", "Проверьте наличие и количество тортов в корзине.", reason)
            "IDEMPOTENCY_CONFLICT" -> UiError("Check My orders before retrying.", "Проверьте «Мои заказы» перед повторной отправкой.", reason)
            else -> null
        }
        checkoutIssue ?: when (code()) {
            401 -> if (message == "invalid email or password") UiError("Incorrect email or password.", "Неверный email или пароль.")
                else UiError("Please sign in again.", "Войдите в аккаунт повторно.")
            403 -> UiError("Your account cannot perform this action.", "Для этого действия недостаточно прав.")
            404 -> UiError("The server resource was not found. Refresh and retry.", "Данные или функция не найдены на сервере. Обновите и повторите.")
            409 -> when {
                reason == "EMAIL_ALREADY_EXISTS" || message.contains("email") -> UiError("This email is already registered.", "Этот email уже зарегистрирован.")
                message.contains("insufficient stock") -> UiError("A cake is unavailable or there is not enough stock. Check your cart.", "Торт недоступен или недостаточно остатка. Проверьте корзину.", "OUT_OF_STOCK")
                message.contains("idempotency") -> UiError("This submission key belongs to another request. Check My orders.", "Ключ отправки уже связан с другим запросом. Проверьте «Мои заказы».", "IDEMPOTENCY_CONFLICT")
                else -> UiError("The data has changed. Refresh and retry.", "Данные изменились. Обновите и повторите.")
            }
            400, 422 -> if (message.contains("JPEG") || message.contains("image")) UiError("Choose a JPEG or PNG up to 5 MiB and 25 megapixels.", "Выберите JPEG или PNG до 5 МиБ и 25 мегапикселей.")
                else UiError("Check the entered data.", "Проверьте введённые данные.")
            413 -> UiError("The image is too large.", "Изображение слишком большое.")
            429 -> UiError("Too many requests. Please try later.", "Слишком много запросов. Повторите позже.")
            else -> UiError("Server error (${code()}). Please retry.", "Ошибка сервера (${code()}). Повторите попытку.")
        }
    }
    is JsonParseException, is MalformedJsonException, is IllegalArgumentException, is NullPointerException ->
        UiError("The server response does not match the API contract.", "Ответ сервера не соответствует контракту API.")
    is javax.net.ssl.SSLException -> UiError("Secure connection failed. Check the device date and time.",
        "Не удалось установить защищённое соединение. Проверьте дату и время устройства.", "TLS")
    is java.io.InterruptedIOException -> UiError("The server took too long to respond. Please retry.",
        "Сервер не ответил вовремя. Повторите попытку.", "TIMEOUT")
    is IOException -> UiError("Cannot connect to the server. Check your connection and server address.", "Нет связи с сервером. Проверьте сеть и адрес сервера.")
    else -> UiError("Could not complete the operation. Please retry.", "Не удалось выполнить операцию. Повторите попытку.")
}

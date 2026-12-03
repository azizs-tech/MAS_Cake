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
        val message = runCatching { JSONObject(response()?.errorBody()?.string().orEmpty()).optString("message") }.getOrDefault("")
        when (code()) {
            401 -> if (message == "invalid email or password") UiError("Incorrect email or password.", "Неверный email или пароль.")
                else UiError("Please sign in again.", "Войдите в аккаунт повторно.")
            403 -> UiError("Your account cannot perform this action.", "Для этого действия недостаточно прав.")
            404 -> UiError("The server resource was not found. Refresh and retry.", "Данные или функция не найдены на сервере. Обновите и повторите.")
            409 -> when {
                message.contains("email") -> UiError("This email is already registered.", "Этот email уже зарегистрирован.")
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
    is IOException -> UiError("Cannot connect to the server. Check your connection and server address.", "Нет связи с сервером. Проверьте сеть и адрес сервера.")
    else -> UiError("Could not complete the operation. Please retry.", "Не удалось выполнить операцию. Повторите попытку.")
}

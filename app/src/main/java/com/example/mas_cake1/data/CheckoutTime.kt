package com.example.mas_cake1.data

import com.example.mas_cake1.data.remote.UiError
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** The bakery's calendar uses Moscow time even if the device is in another time zone. */
object CheckoutTime {
    private const val DISPLAY = "dd.MM.yyyy HH:mm"
    private const val WIRE = "yyyy-MM-dd'T'HH:mm:ssXXX"
    private fun format(pattern: String) = SimpleDateFormat(pattern, Locale.ROOT).apply {
        timeZone = TimeZone.getTimeZone("Europe/Moscow")
        isLenient = false
    }

    fun calendar(time: Date) = Calendar.getInstance(TimeZone.getTimeZone("Europe/Moscow")).apply { this.time = time }
    fun display(time: Date): String = format(DISPLAY).format(time)
    fun wire(time: Date): String = format(WIRE).format(time)

    // Preserve unstructured dates from historical orders and old drafts.
    fun display(value: String): String {
        if (!value.matches(Regex("""\d{4}-\d\d-\d\dT\d\d:\d\d:\d\d(\.\d+)?(Z|[+-]\d\d:\d\d)"""))) return value
        val time = runCatching { format(WIRE).parse(value.replace(Regex("""\.\d+"""), "")) }.getOrNull()
        return time?.let { display(it) } ?: value
    }

    fun parse(text: String): Date? {
        val value = text.trim()
        val pattern = when {
            value.matches(Regex("""\d\d\.\d\d\.\d{4} \d\d:\d\d""")) -> DISPLAY
            value.matches(Regex("""\d{4}-\d\d-\d\d \d\d:\d\d""")) -> "yyyy-MM-dd HH:mm"
            else -> return null
        }
        return runCatching { format(pattern).parse(value) }.getOrNull()
    }

    fun error(time: Date?, settings: AppSettings, now: Long = System.currentTimeMillis()): UiError? {
        if (time == null) return UiError("Use DD.MM.YYYY HH:MM or select a date on the calendar.",
            "Введите ДД.ММ.ГГГГ ЧЧ:ММ или выберите дату в календаре.", "INVALID_DATETIME")
        if (time.time <= now) return UiError("Select a time in the future.", "Выберите дату и время в будущем.", "DATETIME_NOT_FUTURE")
        val clock = format("HH:mm").format(time)
        if (clock < settings.openTime || clock >= settings.closeTime) {
            return UiError("Select a time from ${settings.openTime} to before ${settings.closeTime} (Moscow time).",
                "Выберите время с ${settings.openTime} до ${settings.closeTime}, не включая закрытие (МСК).", "OUTSIDE_BUSINESS_HOURS")
        }
        return null
    }

    fun suggestedTime(settings: AppSettings, now: Date = Date()): Calendar {
        val result = calendar(now)
        result.add(Calendar.MINUTE, 30)
        val clock = format("HH:mm").format(result.time)
        if (clock >= settings.closeTime) result.add(Calendar.DATE, 1)
        if (clock < settings.openTime || clock >= settings.closeTime) {
            result.set(Calendar.HOUR_OF_DAY, settings.openTime.substringBefore(':').toIntOrNull() ?: 9)
            result.set(Calendar.MINUTE, settings.openTime.substringAfter(':').toIntOrNull() ?: 0)
        }
        return result
    }
}

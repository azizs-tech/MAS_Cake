package com.example.mas_cake1.data.remote

import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.util.UUID

/** A displayed price is valid only for this exact snapshot, including the order of items. */
class CheckoutReview(val request: CheckoutRequest, val quote: QuoteDto) {
    private val expiresAtMillis: Long

    init {
        require(request.quoteId == null && request.items.isNotEmpty())
        val id = UUID.fromString(quote.quoteId)
        require(id != UUID(0, 0) && id.toString() == quote.quoteId)
        require(quote.items.size == request.items.size)
        quote.items.zip(request.items).forEach { (item, expected) ->
            require(item.cakeId == expected.cakeId && item.quantity == expected.quantity)
            require(item.weightKg == expected.weightKg && item.saleUnit in setOf("KG", "PIECE"))
            require(item.unitPrice in 1..2_000_000L && item.name.isNotBlank())
        }
        require(quote.subtotal == quote.items.sumOf { it.unitPrice * it.quantity })
        require(quote.discount in 0..quote.subtotal && quote.deliveryFee in 0..1_000_000L)
        require(request.isDelivery || quote.deliveryFee == 0L)
        require(quote.total == quote.subtotal + quote.deliveryFee - quote.discount)
        // Go serializes UTC timestamps with optional fractional seconds (up to nanoseconds).
        val expiry = requireNotNull(Regex("""(\d{4}-\d\d-\d\dT\d\d:\d\d:\d\d)(?:\.(\d{1,9}))?Z""").matchEntire(quote.expiresAt))
        val format = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.ROOT).apply {
            timeZone = TimeZone.getTimeZone("UTC")
            isLenient = false
        }
        val seconds = requireNotNull(runCatching { format.parse(expiry.groupValues[1]) }.getOrNull())
        expiresAtMillis = seconds.time + expiry.groupValues[2].take(3).padEnd(3, '0').toLong()
    }

    fun confirm(current: CheckoutRequest, now: Long = System.currentTimeMillis()): CheckoutRequest? =
        if (current == request && now < expiresAtMillis) request.copy(quoteId = quote.quoteId) else null
}

package com.example.mas_cake1.data.remote

import com.example.mas_cake1.data.AppSettings
import com.example.mas_cake1.data.CheckoutTime
import org.junit.Assert.*
import org.junit.Test
import java.time.Instant
import java.util.TimeZone

class CheckoutReviewTest {
    private val request = CheckoutRequest("Anna", "+79991234567", false, "", "2030-12-20T14:00:00+03:00",
        "", listOf(CartItemDto("cake", 1.5, 1)))
    private val quote = QuoteDto("55555555-5555-4555-8555-555555555555", "2030-12-19T13:15:00.123456Z",
        listOf(OrderItemDto("cake", "Honey", "Медовик", 1.5, 1, 4950, "KG")), 4950, 0, 743, 4207)
    private val hours = AppSettings(openTime = "09:00", closeTime = "21:00")
    private val now = Instant.parse("2030-12-19T13:00:00Z").toEpochMilli()

    @Test fun moscowTimeIsIndependentOfDeviceZone() {
        val original = TimeZone.getDefault()
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("America/Los_Angeles"))
            val time = CheckoutTime.parse("20.12.2030 14:00")!!
            assertEquals(request.dateTime, CheckoutTime.wire(time))
            assertEquals("20.12.2030 14:00", CheckoutTime.display(request.dateTime))
            assertEquals("legacy text", CheckoutTime.display("legacy text"))
            assertNull(CheckoutTime.parse("29.02.2030 14:00"))
            assertNull(CheckoutTime.parse("20.12.2030 14:00 extra"))
        } finally { TimeZone.setDefault(original) }
    }

    @Test fun onlyFutureTimesWithinTheHalfOpenWindowAreAllowed() {
        fun error(text: String) = CheckoutTime.error(CheckoutTime.parse(text), hours, now)?.reason
        assertEquals("DATETIME_NOT_FUTURE", error("19.12.2030 16:00"))
        assertEquals("OUTSIDE_BUSINESS_HOURS", error("20.12.2030 08:59"))
        assertNull(error("20.12.2030 09:00"))
        assertNull(error("20.12.2030 20:59"))
        assertEquals("OUTSIDE_BUSINESS_HOURS", error("20.12.2030 21:00"))
    }

    @Test fun onlyTheReviewedBodyCanBeConfirmedUntilExpiry() {
        val review = CheckoutReview(request, quote)
        assertEquals(request.copy(quoteId = quote.quoteId), review.confirm(request, now))
        assertNull(review.confirm(request.copy(address = "different"), now))
        assertNull(review.confirm(request.copy(items = emptyList()), now))
        assertNull(review.confirm(request, Instant.parse("2030-12-19T13:15:00.123Z").toEpochMilli()))
    }

    @Test fun receiptUsesTheUnitRecordedAtCheckout() {
        val item = quote.items.single().copy(weightKg = 1.0, quantity = 2)
        assertEquals("1 кг × 2", item.toModel().quantityLabel(false))
        assertEquals("2 шт.", item.copy(saleUnit = "PIECE").toModel().quantityLabel(false))
        assertEquals("× 2", item.copy(saleUnit = null).toModel().quantityLabel(false))
    }

    @Test fun neverPresentAnInvalidOrUnrelatedCalculation() {
        for (invalid in listOf(quote.copy(total = 0), quote.copy(quoteId = "invalid"), quote.copy(expiresAt = "yesterday"),
            quote.copy(items = listOf(quote.items.single().copy(cakeId = "other"))))) {
            assertThrows(IllegalArgumentException::class.java) { CheckoutReview(request, invalid) }
        }
    }
}

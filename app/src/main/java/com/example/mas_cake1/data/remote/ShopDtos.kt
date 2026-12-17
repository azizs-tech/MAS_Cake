package com.example.mas_cake1.data.remote

import com.example.mas_cake1.data.*
import com.google.gson.annotations.SerializedName
import java.text.SimpleDateFormat
import java.util.Locale

/** Exact JSON names from backend internal/domain/shop (not the legacy marketplace DTO). */
data class CakeDto(
    @SerializedName("id") val id: String,
    @SerializedName("nameEn") val nameEn: String,
    @SerializedName("nameRu") val nameRu: String,
    @SerializedName("descEn") val descEn: String,
    @SerializedName("descRu") val descRu: String,
    @SerializedName("category") val category: String,
    @SerializedName("tags") val tags: List<String>?,
    @SerializedName("pricePerKg") val pricePerKg: Long,
    @SerializedName("isPerPiece") val isPerPiece: Boolean,
    @SerializedName("stock") val stock: Int,
    @SerializedName("available") val available: Boolean,
    @SerializedName("onPromo") val onPromo: Boolean,
    @SerializedName("imageKey") val imageKey: String?,
    @SerializedName("imageUrl") val imageUrl: String?
)

data class CakeRequest(
    @SerializedName("nameEn") val nameEn: String,
    @SerializedName("nameRu") val nameRu: String,
    @SerializedName("descEn") val descEn: String,
    @SerializedName("descRu") val descRu: String,
    @SerializedName("category") val category: String,
    @SerializedName("tags") val tags: List<String>,
    @SerializedName("pricePerKg") val pricePerKg: Long,
    @SerializedName("isPerPiece") val isPerPiece: Boolean,
    @SerializedName("stock") val stock: Int,
    @SerializedName("available") val available: Boolean,
    @SerializedName("onPromo") val onPromo: Boolean,
    @SerializedName("imageKey") val imageKey: String,
    @SerializedName("imageUrl") val imageUrl: String
)

data class SettingsDto(
    @SerializedName("promoEnabled") val promoEnabled: Boolean,
    @SerializedName("discountPercent") val discountPercent: Int,
    @SerializedName("deliveryFee") val deliveryFee: Long,
    @SerializedName("freeDeliveryFrom") val freeDeliveryFrom: Long,
    @SerializedName("openTime") val openTime: String,
    @SerializedName("closeTime") val closeTime: String,
    @SerializedName("contactPhone") val contactPhone: String
)

data class CartItemDto(
    @SerializedName("cakeId") val cakeId: String,
    @SerializedName("weightKg") val weightKg: Double,
    @SerializedName("quantity") val quantity: Int
)

data class CheckoutRequest(
    @SerializedName("customerName") val customerName: String,
    @SerializedName("phone") val phone: String,
    @SerializedName("isDelivery") val isDelivery: Boolean,
    @SerializedName("address") val address: String,
    @SerializedName("dateTime") val dateTime: String,
    @SerializedName("specialRequest") val specialRequest: String,
    @SerializedName("items") val items: List<CartItemDto>,
    // Omit this on quote requests and retries of orders created by older clients.
    @SerializedName("quoteId") val quoteId: String? = null
)

data class QuoteDto(
    @SerializedName("quoteId") val quoteId: String,
    @SerializedName("expiresAt") val expiresAt: String,
    @SerializedName("items") val items: List<OrderItemDto>,
    @SerializedName("subtotal") val subtotal: Long,
    @SerializedName("deliveryFee") val deliveryFee: Long,
    @SerializedName("discount") val discount: Long,
    @SerializedName("total") val total: Long
)

data class OrderItemDto(
    @SerializedName("cakeId") val cakeId: String,
    @SerializedName("name") val name: String,
    @SerializedName("nameRu") val nameRu: String?,
    @SerializedName("weightKg") val weightKg: Double,
    @SerializedName("quantity") val quantity: Int,
    @SerializedName("unitPrice") val unitPrice: Long,
    @SerializedName("saleUnit") val saleUnit: String? = null
)

data class OrderDto(
    @SerializedName("id") val id: Long,
    @SerializedName("customerName") val customerName: String,
    @SerializedName("phone") val phone: String,
    @SerializedName("isDelivery") val isDelivery: Boolean,
    @SerializedName("address") val address: String,
    @SerializedName("dateTime") val dateTime: String,
    @SerializedName("specialRequest") val specialRequest: String,
    @SerializedName("items") val items: List<OrderItemDto>,
    @SerializedName("subtotal") val subtotal: Long,
    @SerializedName("deliveryFee") val deliveryFee: Long,
    @SerializedName("discount") val discount: Long,
    @SerializedName("total") val total: Long,
    @SerializedName("status") val status: String,
    @SerializedName("createdAt") val createdAt: Long
)

data class StatusRequest(@SerializedName("status") val status: String)
data class CakePatchRequest(
    @SerializedName("available") val available: Boolean? = null,
    @SerializedName("onPromo") val onPromo: Boolean? = null,
    @SerializedName("stock") val stock: Int? = null
)
data class ImageUploadDto(@SerializedName("imageUrl") val imageUrl: String)

data class CustomerDto(
    @SerializedName("id") val id: String,
    @SerializedName("name") val name: String,
    @SerializedName("phone") val phone: String,
    @SerializedName("ordersCount") val ordersCount: Long,
    @SerializedName("totalSpent") val totalSpent: Long
)

data class RevenueDayDto(@SerializedName("date") val date: String, @SerializedName("revenue") val revenue: Long)
data class BestSellerDto(
    @SerializedName("cakeId") val cakeId: String,
    @SerializedName("nameEn") val nameEn: String,
    @SerializedName("nameRu") val nameRu: String,
    @SerializedName("quantity") val quantity: Long
)

data class AnalyticsDto(
    @SerializedName("todayRevenue") val todayRevenue: Long,
    @SerializedName("weekRevenue") val weekRevenue: Long,
    @SerializedName("ordersByStatus") val ordersByStatus: Map<String, Long>,
    @SerializedName("revenueLast7Days") val revenueLast7Days: List<RevenueDayDto>,
    @SerializedName("bestSellers") val bestSellers: List<BestSellerDto>,
    @SerializedName("customersCount") val customersCount: Long,
    @SerializedName("lowStockCount") val lowStockCount: Long
)

fun CakeDto.toModel(): Cake {
    require(id.isNotBlank() && nameEn.isNotBlank() && nameRu.isNotBlank() && pricePerKg > 0 && stock >= 0)
    return Cake(
        id = id, nameEn = nameEn, nameRu = nameRu, category = CakeCategory.valueOf(category),
        pricePerKg = pricePerKg, imageKey = imageKey.orEmpty(), imageUrl = imageUrl.orEmpty(),
        descEn = descEn, descRu = descRu, tags = tags.orEmpty().map { CakeTag.valueOf(it) }.toSet(),
        isPerPiece = isPerPiece, available = available, stock = stock, onPromo = onPromo
    )
}

fun Cake.toRequest() = CakeRequest(
    nameEn, nameRu, descEn, descRu, category.name, tags.map { it.name }, pricePerKg,
    isPerPiece, stock, available, onPromo, imageKey, imageUrl
)

fun SettingsDto.applyTo(current: AppSettings): AppSettings {
    val opens = requireNotNull(openTime)
    val closes = requireNotNull(closeTime)
    val contact = requireNotNull(contactPhone)
    val time = Regex("^([01]\\d|2[0-3]):[0-5]\\d$")
    require(discountPercent in 0..100 && deliveryFee in 0L..1_000_000L && freeDeliveryFrom in 0L..1_000_000_000L)
    require(time.matches(opens) && time.matches(closes) && opens < closes && validPhone(contact))
    return current.copy(
        promoEnabled = promoEnabled, discountPercent = discountPercent, deliveryFee = deliveryFee,
        freeDeliveryFrom = freeDeliveryFrom, openTime = opens, closeTime = closes, contactPhone = contact
    )
}

fun AppSettings.toRequest() = SettingsDto(promoEnabled, discountPercent, deliveryFee, freeDeliveryFrom, openTime, closeTime, contactPhone)

fun OrderItemDto.toModel() = OrderItem(cakeId, name, weightKg, quantity, unitPrice, nameRu ?: name, saleUnit)

fun OrderDto.toModel(): Order {
    require(id > 0 && createdAt > 0 && items.isNotEmpty() && total >= 0)
    return Order(
        id, customerName, phone, isDelivery, address, dateTime, specialRequest,
        items.map { it.toModel() },
        subtotal, deliveryFee, discount, total, OrderStatus.valueOf(status), createdAt
    )
}

fun CustomerDto.toModel() = Customer(name, phone, ordersCount, totalSpent, id)

fun AnalyticsDto.toModel(): Analytics {
    val dateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).apply { isLenient = false }
    return Analytics(todayRevenue, weekRevenue, ordersByStatus.mapKeys { OrderStatus.valueOf(it.key) },
        revenueLast7Days.map { require(it.date.length == 10); requireNotNull(dateFormat.parse(it.date)).time to it.revenue },
        bestSellers.map { BestSeller(it.cakeId, it.nameEn, it.nameRu, it.quantity) }, customersCount, lowStockCount)
}

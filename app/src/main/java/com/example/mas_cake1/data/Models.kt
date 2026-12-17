package com.example.mas_cake1.data

import kotlin.math.roundToLong

enum class CakeCategory(val titleEn: String, val titleRu: String) {
    WEDDING("Wedding", "Свадебные"),
    BIRTHDAY("Birthday", "Детские"),
    USUAL("Usual", "Обычные");

    fun title(english: Boolean) = if (english) titleEn else titleRu
    fun longTitle(english: Boolean) = if (english) "$titleEn Cakes" else "$titleRu торты"
}

enum class CakeTag(val titleEn: String, val titleRu: String) {
    CHOCOLATE("Chocolate", "Шоколадные"),
    FRUIT("Fruit", "Фруктовые"),
    BESTSELLER("Bestsellers", "Хиты продаж");

    fun title(english: Boolean) = if (english) titleEn else titleRu
}

data class Cake(
    val id: String,
    val nameEn: String,
    val nameRu: String,
    val category: CakeCategory,
    /** Price for 1 kg, or for one piece when [isPerPiece] is true. */
    val pricePerKg: Long,
    /** Key of a built-in drawable (see CakeCatalog.drawableFor). Empty for admin-added cakes. */
    val imageKey: String = "",
    val imageUrl: String = "",
    val descEn: String = "",
    val descRu: String = "",
    val tags: Set<CakeTag> = emptySet(),
    val isPerPiece: Boolean = false,
    val available: Boolean = true,
    val stock: Int = 10,
    val onPromo: Boolean = false
) {
    fun name(english: Boolean) = if (english) nameEn else nameRu
    fun description(english: Boolean) = if (english) descEn else descRu
    fun priceFor(weightKg: Double): Long =
        if (isPerPiece) pricePerKg else (pricePerKg * weightKg).roundToLong()

    fun hasDiscount(settings: AppSettings) = onPromo && settings.promoEnabled && settings.discountPercent > 0

    /** Estimate for one cake. The cart rounds the discount once for all eligible items. */
    fun salePrice(settings: AppSettings, weightKg: Double = 1.0): Long {
        val price = priceFor(weightKg)
        return if (onPromo) price - settings.promoDiscount(price) else price
    }

    val isLowStock get() = available && stock in 1..3
    val canOrder get() = available && stock > 0
}

data class CartItem(
    val cakeId: String,
    val weightKg: Double,
    val quantity: Int = 1,
    val snapshot: CartProductSnapshot? = null
)

/** Last known product details remain readable when a product leaves the catalog. */
data class CartProductSnapshot(
    val nameEn: String,
    val nameRu: String,
    val isPerPiece: Boolean?,
    val pricePerUnit: Long?
) {
    fun name(english: Boolean): String =
        (if (english) nameEn.ifBlank { nameRu } else nameRu.ifBlank { nameEn })
            .ifBlank { if (english) "Unavailable cake" else "Недоступный торт" }

    fun unitLabel(weightKg: Double, english: Boolean): String = when (isPerPiece) {
        true -> if (english) "1 piece" else "1 шт"
        false -> formatKg(weightKg, english)
        null -> if (english) "Unit unknown" else "Единица неизвестна"
    }

    fun priceFor(weightKg: Double): Long? {
        val price = pricePerUnit ?: return null
        return when (isPerPiece) {
            true -> price
            false -> (price * weightKg).roundToLong()
            null -> null
        }
    }

    companion object {
        fun from(cake: Cake) = CartProductSnapshot(cake.nameEn, cake.nameRu, cake.isPerPiece, cake.pricePerKg)
    }
}

enum class OrderStatus(val titleEn: String, val titleRu: String) {
    NEW("New", "Новый"),
    PREPARING("Preparing", "Готовится"),
    OUT_FOR_DELIVERY("Out for delivery", "В пути"),
    COMPLETED("Completed", "Выполнен"),
    CANCELLED("Cancelled", "Отменён");

    fun title(english: Boolean) = if (english) titleEn else titleRu

    val next: OrderStatus?
        get() = when (this) {
            NEW -> PREPARING
            PREPARING -> OUT_FOR_DELIVERY
            OUT_FOR_DELIVERY -> COMPLETED
            else -> null
        }

    val isActive get() = this == NEW || this == PREPARING || this == OUT_FOR_DELIVERY
}

data class OrderItem(
    val cakeId: String,
    val name: String,
    val weightKg: Double,
    val quantity: Int,
    val unitPrice: Long,
    val nameRu: String = name,
    val saleUnit: String? = null
) {
    fun title(english: Boolean) = if (english) name else nameRu.ifBlank { name }

    fun quantityLabel(english: Boolean) = when (saleUnit) {
        "KG" -> "${formatKg(weightKg, english)} × $quantity"
        "PIECE" -> when {
            !english -> "$quantity шт."
            quantity == 1 -> "1 piece"
            else -> "$quantity pieces"
        }
        // Historical orders may lack a unit, even when weightKg is 1.
        else -> "× $quantity"
    }
}

data class Order(
    val id: Long,
    val customerName: String,
    val phone: String,
    val isDelivery: Boolean,
    val address: String,
    val dateTime: String,
    val specialRequest: String,
    val items: List<OrderItem>,
    val subtotal: Long,
    val deliveryFee: Long,
    val discount: Long,
    val total: Long,
    val status: OrderStatus,
    val createdAt: Long
) {
    val nextStatus: OrderStatus? get() = if (!isDelivery && status == OrderStatus.PREPARING) OrderStatus.COMPLETED else status.next
}

data class Customer(
    val name: String,
    val phone: String,
    val ordersCount: Long = 0,
    val totalSpent: Long = 0,
    val id: String = ""
)

data class AppSettings(
    val isEnglish: Boolean = true,
    val darkMode: Boolean = false,
    // Server profile (only language/theme are local settings).
    val userName: String = "",
    val userPhone: String = "",
    val userEmail: String = "",
    // Business settings (edited by the admin)
    val promoEnabled: Boolean = false,
    val discountPercent: Int = 0,
    val deliveryFee: Long = 0,
    val freeDeliveryFrom: Long = 0,
    val openTime: String = "",
    val closeTime: String = "",
    val contactPhone: String = ""
) {
    // Match shop.BuildOrder: round the discount (not the resulting price) to whole rubles.
    fun promoDiscount(eligibleAmount: Long): Long =
        if (promoEnabled) (eligibleAmount * discountPercent + 50) / 100 else 0

    val alwaysFreeDelivery get() = deliveryFee == 0L || freeDeliveryFrom == 0L
}

/** "1 kg", "1,5 кг" ... */
fun formatKg(kg: Double, english: Boolean): String {
    val number = if (kg % 1.0 == 0.0) kg.toInt().toString() else kg.toString()
    return if (english) "$number kg" else "${number.replace('.', ',')} кг"
}

/** 12500 -> "12 500 ₽" */
fun formatRub(amount: Long): String {
    val digits = kotlin.math.abs(amount).toString().reversed().chunked(3).joinToString(" ").reversed()
    return (if (amount < 0) "-" else "") + digits + " ₽"
}

fun formatRub(amount: Int): String = formatRub(amount.toLong())

data class Analytics(
    val todayRevenue: Long,
    val weekRevenue: Long,
    val ordersByStatus: Map<OrderStatus, Long>,
    val revenueDays: List<Pair<Long, Long>>,
    val bestSellers: List<BestSeller>,
    val customersCount: Long,
    val lowStockCount: Long
)

data class BestSeller(val cakeId: String, val nameEn: String, val nameRu: String, val quantity: Long)

val WEIGHT_OPTIONS = listOf(1.0, 1.5, 2.0)

fun validPhone(value: String): Boolean = value.count { it in '0'..'9' } in 10..15 && value.all { it in '0'..'9' || it in "+()- ." }

fun validPassword(value: String): Boolean = value.codePointCount(0, value.length) >= 8 && value.toByteArray(Charsets.UTF_8).size <= 72

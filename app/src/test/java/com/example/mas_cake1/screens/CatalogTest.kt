package com.example.mas_cake1.screens

import com.example.mas_cake1.data.AppSettings
import com.example.mas_cake1.data.Cake
import com.example.mas_cake1.data.CakeCategory
import com.example.mas_cake1.data.CakeTag
import com.example.mas_cake1.data.formatKg
import com.example.mas_cake1.ui.screens.SearchFilters
import com.example.mas_cake1.ui.screens.SortOrder
import com.example.mas_cake1.ui.screens.cakeCount
import com.example.mas_cake1.ui.screens.searchCakes
import com.example.mas_cake1.ui.screens.sortCakes
import org.junit.Assert.*
import org.junit.Test

class CatalogTest {
    private val promo = AppSettings(promoEnabled = true, discountPercent = 15)
    private val forest = Cake("a", "Black Forest", "Чёрный лес", CakeCategory.USUAL, 2100,
        tags = setOf(CakeTag.CHOCOLATE, CakeTag.FRUIT), onPromo = true)
    private val honey = Cake("b", "Honey Cake", "Медовик", CakeCategory.BIRTHDAY, 1900)
    private val cakes = listOf(honey, forest)

    @Test fun discountIsRoundedAfterChoosingWeight() {
        val cake = honey.copy(pricePerKg = 3300, onPromo = true)
        assertEquals(2805L, cake.salePrice(promo))
        assertEquals(4207L, cake.salePrice(promo, 1.5))
        assertEquals(4950L, cake.salePrice(promo.copy(promoEnabled = false), 1.5))
        assertEquals(2805L, cake.copy(isPerPiece = true).salePrice(promo, 1.5))
        assertFalse(cake.hasDiscount(promo.copy(discountPercent = 0)))
        assertEquals(1900L, honey.salePrice(promo))
    }

    @Test fun cartRoundsOnceForTheEntirePromoAmount() {
        assertEquals(1485L, promo.promoDiscount(4950L * 2))
        assertEquals(0L, promo.copy(promoEnabled = false).promoDiscount(9900))
    }

    @Test fun filtersAndSortingUseTheDisplayedUnitPrice() {
        val filters = listOf(SearchFilters.UNDER_2000, SearchFilters.CHOCOLATE)
        assertEquals(listOf(forest), searchCakes(cakes, "", filters, promo))
        assertTrue(searchCakes(cakes, "", filters, AppSettings()).isEmpty())
        assertEquals(listOf(forest, honey), sortCakes(cakes, SortOrder.PRICE_LOW_HIGH, promo))
        assertEquals(cakes, sortCakes(cakes, SortOrder.PRICE_HIGH_LOW, promo))
        assertEquals(cakes, sortCakes(cakes, SortOrder.PRICE_LOW_HIGH, AppSettings()))
        assertTrue(searchCakes(listOf(honey.copy(pricePerKg = 2000)), "", listOf(SearchFilters.UNDER_2000), promo).isEmpty())
    }

    @Test fun searchAcceptsBothLanguagesAndCombinesTags() {
        val filters = listOf(SearchFilters.CHOCOLATE, SearchFilters.FRUIT)
        for (query in listOf("  ЧЕРНЫЙ   лЕс  ", "чёрн", "BLACK fore")) {
            assertEquals(listOf(forest), searchCakes(cakes, query, filters, promo))
        }
        assertTrue(searchCakes(cakes, "honey", filters, promo).isEmpty())
        assertEquals(cakes, searchCakes(cakes, "  ", emptyList(), promo))
    }

    @Test fun unitsAndCountsFollowTheSelectedLanguage() {
        assertEquals("1,5 кг", formatKg(1.5, false))
        assertEquals("1.5 kg", formatKg(1.5, true))
        assertEquals("1 cake", cakeCount(1, true))
        assertEquals("2 cakes", cakeCount(2, true))
        for (label in listOf("0 тортов", "1 торт", "2 торта", "11 тортов", "14 тортов", "21 торт", "23 торта", "112 тортов")) {
            assertEquals(label, cakeCount(label.substringBefore(' ').toInt(), false))
        }
    }
}

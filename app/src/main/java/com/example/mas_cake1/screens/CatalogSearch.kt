package com.example.mas_cake1.ui.screens

import com.example.mas_cake1.data.AppSettings
import com.example.mas_cake1.data.Cake
import com.example.mas_cake1.data.CakeTag

object SearchFilters {
    const val UNDER_2000 = "under2000"
    const val CHOCOLATE = "CHOCOLATE"
    const val FRUIT = "FRUIT"
    const val BESTSELLER = "BESTSELLER"
    val all = listOf(UNDER_2000, CHOCOLATE, FRUIT, BESTSELLER)
}

private val whitespace = Regex("\\s+")
private fun String.searchKey() = lowercase().replace('ё', 'е').trim().replace(whitespace, " ")

internal fun searchCakes(
    cakes: List<Cake>,
    query: String,
    filters: List<String>,
    settings: AppSettings
): List<Cake> {
    val term = query.searchKey()
    return cakes.filter { cake ->
        (term.isEmpty() || term in cake.nameEn.searchKey() || term in cake.nameRu.searchKey()) &&
            filters.all { key ->
                when (key) {
                    SearchFilters.UNDER_2000 -> cake.salePrice(settings) < 2000
                    SearchFilters.CHOCOLATE -> CakeTag.CHOCOLATE in cake.tags
                    SearchFilters.FRUIT -> CakeTag.FRUIT in cake.tags
                    SearchFilters.BESTSELLER -> CakeTag.BESTSELLER in cake.tags
                    else -> true
                }
            }
    }
}

internal fun cakeCount(count: Int, english: Boolean): String {
    val unit = when {
        english -> if (count == 1) "cake" else "cakes"
        count % 100 in 11..14 -> "тортов"
        count % 10 == 1 -> "торт"
        count % 10 in 2..4 -> "торта"
        else -> "тортов"
    }
    return "$count $unit"
}

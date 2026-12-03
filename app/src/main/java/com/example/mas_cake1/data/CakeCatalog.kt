package com.example.mas_cake1.data

import com.example.mas_cake1.R
import com.example.mas_cake1.data.CakeCategory.BIRTHDAY
import com.example.mas_cake1.data.CakeCategory.USUAL
import com.example.mas_cake1.data.CakeCategory.WEDDING

/** Bundled drawable keys and category artwork. Product data comes from the API. */
object CakeCatalog {

    private val drawables = mapOf(
        "cake_1wed" to R.drawable.cake_1wed,
        "cake_2wed" to R.drawable.cake_2wed,
        "cake_3wed" to R.drawable.cake_3wed,
        "cake_4wed" to R.drawable.cake_4wed,
        "cake_5wed" to R.drawable.cake_5wed,
        "cake_1birth" to R.drawable.cake_1birth,
        "cake_2birth" to R.drawable.cake_2birth,
        "cake_3birth" to R.drawable.cake_3birth,
        "cake_4birth" to R.drawable.cake_4birth,
        "cake_5birth" to R.drawable.cake_5birth,
        "cake_usual1" to R.drawable.cake_usual1,
        "cake_usual2" to R.drawable.cake_usual2,
        "cake_usual3" to R.drawable.cake_usual3,
        "cake_usual4" to R.drawable.cake_usual4,
        "cake_usual5" to R.drawable.cake_usual5,
        "cake_usual6" to R.drawable.cake_usual6,
        "cake_usual7" to R.drawable.cake_usual7,
        "cake_usual8" to R.drawable.cake_usual8,
        "cake_usual9" to R.drawable.cake_usual9,
        "cake_usual10" to R.drawable.cake_usual10
    )

    fun drawableFor(key: String): Int? = drawables[key]

    fun categoryImage(category: CakeCategory): Int = when (category) {
        WEDDING -> R.drawable.wedding_main_page
        BIRTHDAY -> R.drawable.birthday_main_page
        USUAL -> R.drawable.usualcake_main_page
    }

}

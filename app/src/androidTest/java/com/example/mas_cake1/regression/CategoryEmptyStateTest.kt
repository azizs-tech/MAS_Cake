package com.example.mas_cake1.regression

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.mas_cake1.data.AppStore
import com.example.mas_cake1.data.Cake
import com.example.mas_cake1.data.CakeCategory
import com.example.mas_cake1.data.CartItem
import com.example.mas_cake1.data.remote.LoadState
import com.example.mas_cake1.ui.screens.CategoryCakesScreen
import com.example.mas_cake1.ui.theme.LocalEnglish
import com.example.mas_cake1.ui.theme.MAS_CAKE1Theme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CategoryEmptyStateTest {
    @get:Rule val compose = createComposeRule()

    private var savedCakes = emptyList<Cake>()
    private var savedCart = emptyList<CartItem>()
    private var savedFavorites = emptyList<String>()

    @Before
    fun saveLocalState() {
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            savedCakes = AppStore.cakes.toList()
            savedCart = AppStore.cart.toList()
            savedFavorites = AppStore.favorites.toList()
            AppStore.cakes.clear()
            AppStore.cart.apply { clear(); add(CartItem("saved-cake", 1.5, 2)) }
            AppStore.favorites.apply { clear(); add("saved-cake") }
        }
    }

    @After
    fun restoreLocalState() {
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            AppStore.cakes.apply { clear(); addAll(savedCakes) }
            AppStore.cart.apply { clear(); addAll(savedCart) }
            AppStore.favorites.apply { clear(); addAll(savedFavorites) }
        }
    }

    @Test fun englishLightTheme() = assertEmptyCategory(english = true, dark = false)
    @Test fun englishDarkTheme() = assertEmptyCategory(english = true, dark = true)
    @Test fun russianLightTheme() = assertEmptyCategory(english = false, dark = false)
    @Test fun russianDarkTheme() = assertEmptyCategory(english = false, dark = true)

    private fun assertEmptyCategory(english: Boolean, dark: Boolean) {
        var backClicks = 0
        var refreshClicks = 0
        compose.setContent {
            MAS_CAKE1Theme(darkTheme = dark) {
                CompositionLocalProvider(LocalEnglish provides english) {
                    CategoryCakesScreen(
                        CakeCategory.WEDDING,
                        onBackClicked = { backClicks++ },
                        onCakeSelected = {},
                        cakes = emptyList(),
                        catalogState = LoadState(loaded = true),
                        onRefresh = { refreshClicks++ }
                    )
                }
            }
        }

        compose.onNodeWithText(if (english) "No cakes in this category yet" else "В этой категории пока нет тортов").assertIsDisplayed()
        compose.onNodeWithText(if (english) "Go back" else "Вернуться назад").performScrollTo().performClick()
        compose.onNodeWithContentDescription(if (english) "Back" else "Назад").performClick()
        compose.onNodeWithText(if (english) "Refresh" else "Обновить").performScrollTo().assertIsDisplayed().performClick()
        compose.runOnIdle {
            assertEquals(2, backClicks)
            assertEquals(1, refreshClicks)
            assertEquals(listOf(CartItem("saved-cake", 1.5, 2)), AppStore.cart.toList())
            assertEquals(listOf("saved-cake"), AppStore.favorites.toList())
        }
    }
}

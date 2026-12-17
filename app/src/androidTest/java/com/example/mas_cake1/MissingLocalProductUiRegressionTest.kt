package com.example.mas_cake1

import android.content.Context
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.MutableState
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.mas_cake1.data.AppSettings
import com.example.mas_cake1.data.AppStore
import com.example.mas_cake1.data.CakeCategory
import com.example.mas_cake1.data.Cake
import com.example.mas_cake1.data.CartItem
import com.example.mas_cake1.data.CartProductSnapshot
import com.example.mas_cake1.data.remote.LoadState
import com.example.mas_cake1.data.remote.UiError
import com.example.mas_cake1.ui.screens.CartScreen
import com.example.mas_cake1.ui.screens.FavoritesScreen
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MissingLocalProductUiRegressionTest {
    @get:Rule val compose = createComposeRule()
    private val preferences = InstrumentationRegistry.getInstrumentation().targetContext
        .getSharedPreferences("missing_local_product_regression", Context.MODE_PRIVATE)
    private var originalPreferences: Any? = null
    private var originalRevision = 0L
    private var originalCart = emptyList<CartItem>()
    private var originalCakes = emptyList<Cake>()
    private var originalFavorites = emptyList<String>()
    private val originalStates = mutableMapOf<String, Any?>()

    @Before
    fun prepareStore() {
        originalPreferences = storeField("prefs").get(AppStore)
        originalRevision = storeField("cartRevision").getLong(AppStore)
        originalCart = AppStore.cart.toList()
        originalCakes = AppStore.cakes.toList()
        originalFavorites = AppStore.favorites.toList()
        listOf("catalogState", "settingsState", "settings", "checkoutState", "pendingCheckout").forEach { originalStates[it] = state(it).value }
        preferences.edit().clear().commit()
        AppStore.cart.clear()
        AppStore.cakes.clear()
        AppStore.favorites.clear()
        storeField("prefs").set(AppStore, preferences)
        storeField("cartRevision").setLong(AppStore, 0L)
        setState("catalogState", LoadState(loaded = true))
        setState("settingsState", LoadState(loaded = true))
        setState("checkoutState", LoadState())
        setState("pendingCheckout", null)
    }

    @After
    fun clearStore() {
        compose.runOnIdle {
            AppStore.cart.clear(); AppStore.cart.addAll(originalCart)
            AppStore.cakes.clear(); AppStore.cakes.addAll(originalCakes)
            AppStore.favorites.clear(); AppStore.favorites.addAll(originalFavorites)
            storeField("prefs").set(AppStore, originalPreferences)
            storeField("cartRevision").setLong(AppStore, originalRevision)
            originalStates.forEach { (name, value) -> setState(name, value) }
        }
    }

    @Test
    fun missingFavoriteHasAnExplicitPersistedRemoveAction() {
        AppStore.favorites.add("deleted-favorite-id")
        compose.setContent { MaterialTheme { FavoritesScreen({}, {}) } }

        compose.onNodeWithText("Saved cake unavailable").assertExists()
        compose.onNodeWithText("Remove from favorites").performClick()

        compose.onNodeWithText("No favorites yet").assertExists()
        compose.runOnIdle {
            assertTrue(AppStore.favorites.isEmpty())
            assertEquals("[]", preferences.getString("favorites", null))
        }
    }

    @Test
    fun notYetLoadedCatalogKeepsFavoriteAndItsRemoveAction() {
        AppStore.favorites.add("temporarily-unresolved-id")
        setState("catalogState", LoadState(loading = true))
        compose.setContent { MaterialTheme { FavoritesScreen({}, {}) } }

        compose.onNodeWithText("Availability not confirmed").assertExists()
        compose.onNodeWithText("Remove from favorites").assertExists()
        compose.runOnIdle { assertEquals(1, AppStore.favorites.size) }
    }

    @Test
    fun deletedPieceKeepsDescriptionBlocksCheckoutAndCanBeRemovedDirectly() {
        AppStore.cart.add(CartItem("secret-deleted-uuid", 1.5, 2, CartProductSnapshot("Bento", "Бенто", true, 2700)))
        compose.setContent { MaterialTheme { CartScreen({}, {}) } }

        compose.onNodeWithText("Bento").assertExists()
        compose.onNodeWithText("1 piece · ×2").assertExists()
        compose.onNodeWithText("Unavailable").assertExists()
        compose.onNodeWithText("Last known price: 5 400 ₽").assertExists()
        compose.onNodeWithText("secret-deleted-uuid").assertDoesNotExist()
        compose.onNodeWithText("Proceed to Checkout").assertIsNotEnabled()
        compose.onNodeWithContentDescription("Remove from cart").performClick()

        compose.onNodeWithText("Your cart is empty").assertExists()
        compose.runOnIdle { assertEquals("[]", preferences.getString("cart_v3", null)) }
    }

    @Test
    fun missingLegacyMetadataShowsAnUnknownPriceAndTotal() {
        AppStore.cart.add(CartItem("secret-legacy-uuid", 2.0, 3))
        compose.setContent { MaterialTheme { CartScreen({}, {}) } }

        compose.onNodeWithText("Unavailable cake").assertExists()
        compose.onNodeWithText("Unit unknown · ×3").assertExists()
        compose.onNodeWithText("Price unavailable").assertExists()
        compose.onNodeWithText("Total unavailable until all prices are known.").assertExists()
        compose.onNodeWithText("0 ₽").assertDoesNotExist()
        compose.onNodeWithText("secret-legacy-uuid").assertDoesNotExist()
        compose.onNodeWithText("Proceed to Checkout").assertIsNotEnabled()
    }

    @Test
    fun settingsFailureHidesStaleTotalsUntilBothSourcesAreReady() {
        AppStore.cakes.add(Cake("honey", "Honey", "Медовик", CakeCategory.BIRTHDAY, 3300, onPromo = true))
        AppStore.cart.add(CartItem("honey", 1.5))
        setState("settings", AppSettings(promoEnabled = true, discountPercent = 15, deliveryFee = 300, freeDeliveryFrom = 7000))
        setState("settingsState", LoadState(error = UiError("Offline", "Нет связи")))
        compose.setContent { MaterialTheme { CartScreen({}, {}) } }

        compose.onNodeWithText("Refresh prices and availability").assertExists()
        compose.onNodeWithText("Total").assertDoesNotExist()
        compose.onNodeWithText("Proceed to Checkout").assertIsNotEnabled()

        compose.runOnIdle { setState("settingsState", LoadState(loaded = true)) }
        compose.onNodeWithText("2 050 ₽ more for free delivery").assertExists()
        compose.onNodeWithText("4 507 ₽").assertExists()
        compose.onNodeWithText("Proceed to Checkout").assertIsEnabled()

        compose.onNodeWithContentDescription("Increase").performClick()
        compose.onNodeWithText("Free").assertExists()
        compose.onNodeWithText("8 415 ₽").assertExists()
    }

    private fun setState(name: String, value: Any?) {
        state(name).value = value
    }

    private fun state(name: String): MutableState<Any?> {
        @Suppress("UNCHECKED_CAST")
        return storeField("${name}\$delegate").get(AppStore) as MutableState<Any?>
    }

    private fun storeField(name: String) = AppStore::class.java.getDeclaredField(name).apply { isAccessible = true }
}

package com.example.mas_cake1.data

import android.content.SharedPreferences
import androidx.compose.runtime.MutableState
import com.example.mas_cake1.data.remote.LoadState
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class LocalCartFavoritesRegressionTest {
    private val preferences = MemoryPreferences()
    private var originalPreferences: Any? = null
    private var originalRevision = 0L
    private var originalCart = emptyList<CartItem>()
    private var originalCakes = emptyList<Cake>()
    private var originalFavorites = emptyList<String>()
    private var originalRecentlyViewed = emptyList<String>()
    private val originalStates = mutableMapOf<String, Any?>()

    @Before
    fun prepareLocalStore() {
        originalPreferences = storeField("prefs").get(AppStore)
        originalRevision = storeField("cartRevision").getLong(AppStore)
        originalCart = AppStore.cart.toList()
        originalCakes = AppStore.cakes.toList()
        originalFavorites = AppStore.favorites.toList()
        originalRecentlyViewed = AppStore.recentlyViewed.toList()
        listOf("catalogState", "checkoutState", "pendingCheckout").forEach { originalStates[it] = state(it).value }
        AppStore.cart.clear()
        AppStore.cakes.clear()
        AppStore.favorites.clear()
        setStoreField("prefs", preferences)
        setStoreField("cartRevision", 0L)
        setStateField("catalogState", LoadState())
        setStateField("checkoutState", LoadState())
        setStateField("pendingCheckout", null)
    }

    @After
    fun clearLocalStore() {
        AppStore.cart.clear(); AppStore.cart.addAll(originalCart)
        AppStore.cakes.clear(); AppStore.cakes.addAll(originalCakes)
        AppStore.favorites.clear(); AppStore.favorites.addAll(originalFavorites)
        AppStore.recentlyViewed.clear(); AppStore.recentlyViewed.addAll(originalRecentlyViewed)
        setStoreField("prefs", originalPreferences)
        setStoreField("cartRevision", originalRevision)
        originalStates.forEach { (name, value) -> setStateField(name, value) }
    }

    @Test
    fun deletedCartProductRetainsItsLastKnownLinePrice() {
        AppStore.cakes.add(bento())
        AppStore.addToCart("deleted-bento", 1.0, 2)

        AppStore.cakes.clear()

        assertEquals(5_400L, AppStore.linePrice(AppStore.cart.single()))
    }

    @Test
    fun newlyAddedCartProductPersistsLocalizedNameAndSellingUnit() {
        AppStore.cakes.add(bento())
        AppStore.addToCart("deleted-bento", 1.5, 3)

        val stored = preferences.getString("cart_v3", null)
        assertNotNull("The cart needs its own durable product snapshot", stored)
        val row = org.json.JSONArray(stored).getJSONObject(0)
        val snapshot = row.getJSONObject("snapshot")
        assertEquals("Bento", snapshot.getString("nameEn"))
        assertEquals("Бенто", snapshot.getString("nameRu"))
        assertEquals(true, snapshot.getBoolean("isPerPiece"))
        assertEquals(2_700L, snapshot.getLong("pricePerUnit"))
        assertEquals(1.5, row.getDouble("weightKg"), 0.0)
        assertEquals(3, row.getInt("quantity"))
    }

    @Test
    fun legacyCartMigrationKeepsExactBackupQuantitiesAndRevision() {
        val oldCart = """[{"cakeId":"deleted-bento","weightKg":1.5,"quantity":4}]"""
        preferences.edit().putString("cart_v2", oldCart).putLong("cart_revision", 42L).commit()
        setStoreField("cartRevision", 42L)
        val legacyCatalog = JSONArray().put(JSONObject().put("id", "deleted-bento")
            .put("nameEn", "Bento").put("nameRu", "Бенто").put("isPerPiece", true).put("pricePerKg", 2700))

        restoreCart(legacyCatalog)

        val row = AppStore.cart.single()
        assertEquals(1.5, row.weightKg, 0.0)
        assertEquals(4, row.quantity)
        assertEquals("Bento", AppStore.cartItemName(row, true))
        assertEquals("1 шт", AppStore.cartItemUnit(row, false))
        assertEquals(10_800L, AppStore.linePrice(row))
        assertEquals(oldCart, preferences.getString("cart_v2", null))
        assertEquals(oldCart, preferences.getString("cart_v2_backup", null))
        assertEquals(42L, preferences.getLong("cart_revision", -1))
    }

    @Test
    fun legacyCartWithoutMetadataRemainsRemovableWithHonestUnknownLabels() {
        preferences.edit().putString("cart_v2", """[{"cakeId":"secret-uuid","weightKg":2.0,"quantity":3}]""").commit()

        restoreCart(JSONArray())

        val row = AppStore.cart.single()
        assertEquals("Unavailable cake", AppStore.cartItemName(row, true))
        assertEquals("Unit unknown", AppStore.cartItemUnit(row, true))
        assertNull(AppStore.linePriceOrNull(row))
        assertFalse(AppStore.canCheckoutCart())
        AppStore.removeCartItem(0)
        assertTrue(AppStore.cart.isEmpty())
        assertEquals("[]", preferences.getString("cart_v3", null))
    }

    @Test
    fun snapshotBackfillWhileCheckoutLockedPreservesThePendingCartRevision() {
        preferences.edit().putString("cart_v2", """[{"cakeId":"deleted-bento","weightKg":1.0,"quantity":2}]""")
            .putLong("cart_revision", 7L).commit()
        setStoreField("cartRevision", 7L)
        restoreCart(JSONArray())
        setStateField("checkoutState", LoadState(loading = true))

        refreshLocalReferences(listOf(bento()))

        val row = AppStore.cart.single()
        assertEquals("Bento", AppStore.cartItemName(row, true))
        assertEquals(5_400L, AppStore.linePrice(row))
        assertEquals(7L, preferences.getLong("cart_revision", -1))
        setStateField("checkoutState", LoadState())
        AppStore.updateCartItem(0, 1.0, 3)
        assertEquals(8L, preferences.getLong("cart_revision", -1))
    }

    @Test
    fun snapshotRefreshDoesNotChangeRevisionButContentRemovalDoes() {
        AppStore.cakes.add(bento())
        AppStore.addToCart("deleted-bento", 1.0)
        val revision = preferences.getLong("cart_revision", -1)

        refreshLocalReferences(listOf(bento().copy(nameEn = "New name", pricePerKg = 3000)))

        assertEquals(revision, preferences.getLong("cart_revision", -1))
        AppStore.cakes.clear()
        assertEquals("New name", AppStore.cartItemName(AppStore.cart.single(), true))
        assertEquals(3_000L, AppStore.linePrice(AppStore.cart.single()))
        AppStore.removeCartItem(0)
        assertEquals(revision + 1, preferences.getLong("cart_revision", -1))
    }

    @Test
    fun checkoutRequiresCatalogAndEnoughStockAcrossAllWeights() {
        AppStore.cakes.add(bento().copy(stock = 3))
        AppStore.addToCart("deleted-bento", 1.0, 2)
        AppStore.addToCart("deleted-bento", 1.5, 2)
        assertFalse(AppStore.canCheckoutCart())
        setStateField("catalogState", LoadState(loaded = true))
        assertFalse(AppStore.canCheckoutCart())

        AppStore.updateCartItem(1, 1.5, 1)
        assertTrue(AppStore.canCheckoutCart())
        AppStore.cakes[0] = bento().copy(stock = 0)
        assertFalse(AppStore.canCheckoutCart())
        AppStore.cakes[0] = bento().copy(available = false)
        assertFalse(AppStore.canCheckoutCart())
        AppStore.cakes.clear()
        assertFalse(AppStore.canCheckoutCart())
    }

    @Test
    fun legacyImageKeyRemappingKeepsUnresolvedFavoriteUntilExplicitRemoval() {
        AppStore.favorites.addAll(listOf("legacy-id", "deleted-product"))
        preferences.edit().putString("legacy_cake_keys", """{"legacy-id":"cake_usual1","deleted-product":"gone"}""").commit()

        refreshLocalReferences(listOf(bento().copy(imageKey = "cake_usual1")))

        assertEquals(listOf("deleted-bento", "deleted-product"), AppStore.favorites.toList())
        refreshLocalReferences(emptyList())
        assertEquals(2, AppStore.favorites.size)
        AppStore.removeFavorite("deleted-product")
        assertEquals(listOf("deleted-bento"), AppStore.favorites.toList())
        assertEquals("[\"deleted-bento\"]", preferences.getString("favorites", null))
    }

    @Test
    fun removingMissingFavoritePersistsTheCounterAfterReload() {
        AppStore.favorites.add("deleted-product")
        AppStore.toggleFavorite("deleted-product")

        assertEquals(0, AppStore.favorites.size)
        assertEquals("[]", preferences.getString("favorites", null))
    }

    private fun bento() = Cake(
        id = "deleted-bento", nameEn = "Bento", nameRu = "Бенто", category = CakeCategory.USUAL,
        pricePerKg = 2_700L, isPerPiece = true, stock = 10
    )

    private fun setStoreField(name: String, value: Any?) {
        storeField(name).set(AppStore, value)
    }

    private fun setStateField(name: String, value: Any?) {
        state(name).value = value
    }

    private fun state(name: String): MutableState<Any?> {
        @Suppress("UNCHECKED_CAST")
        return storeField("${name}\$delegate").get(AppStore) as MutableState<Any?>
    }

    private fun storeField(name: String) = AppStore::class.java.getDeclaredField(name).apply { isAccessible = true }

    private fun restoreCart(legacyCatalog: JSONArray) {
        AppStore::class.java.getDeclaredMethod("loadLocalCart", JSONArray::class.java)
            .apply { isAccessible = true }.invoke(AppStore, legacyCatalog)
    }

    private fun refreshLocalReferences(catalog: List<Cake>) {
        AppStore::class.java.getDeclaredMethod("migrateLocalReferences", List::class.java)
            .apply { isAccessible = true }.invoke(AppStore, catalog)
    }
}

/** Real persistence behavior without an emulator or Android's unimplemented JSON stubs. */
internal class MemoryPreferences : SharedPreferences {
    private val values = mutableMapOf<String, Any?>()
    override fun getAll(): MutableMap<String, *> = values.toMutableMap()
    override fun getString(key: String?, defValue: String?): String? = values[key] as? String ?: defValue
    override fun getStringSet(key: String?, defValues: MutableSet<String>?): MutableSet<String>? =
        @Suppress("UNCHECKED_CAST") (values[key] as? Set<String>)?.toMutableSet() ?: defValues
    override fun getInt(key: String?, defValue: Int) = values[key] as? Int ?: defValue
    override fun getLong(key: String?, defValue: Long) = values[key] as? Long ?: defValue
    override fun getFloat(key: String?, defValue: Float) = values[key] as? Float ?: defValue
    override fun getBoolean(key: String?, defValue: Boolean) = values[key] as? Boolean ?: defValue
    override fun contains(key: String?) = values.containsKey(key)
    override fun registerOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) = Unit
    override fun unregisterOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) = Unit
    override fun edit(): SharedPreferences.Editor = object : SharedPreferences.Editor {
        private val changes = mutableMapOf<String, Any?>()
        private var clear = false
        override fun putString(key: String?, value: String?) = apply { changes[requireNotNull(key)] = value }
        override fun putStringSet(key: String?, values: MutableSet<String>?) = apply { changes[requireNotNull(key)] = values?.toSet() }
        override fun putInt(key: String?, value: Int) = apply { changes[requireNotNull(key)] = value }
        override fun putLong(key: String?, value: Long) = apply { changes[requireNotNull(key)] = value }
        override fun putFloat(key: String?, value: Float) = apply { changes[requireNotNull(key)] = value }
        override fun putBoolean(key: String?, value: Boolean) = apply { changes[requireNotNull(key)] = value }
        override fun remove(key: String?) = apply { changes[requireNotNull(key)] = null }
        override fun clear() = apply { clear = true }
        override fun commit(): Boolean {
            if (clear) values.clear()
            changes.forEach { (key, value) -> if (value == null) values.remove(key) else values[key] = value }
            return true
        }
        override fun apply() { commit() }
    }
}

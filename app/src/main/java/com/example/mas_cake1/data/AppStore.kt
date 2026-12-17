package com.example.mas_cake1.data

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import androidx.compose.runtime.*
import com.example.mas_cake1.BuildConfig
import com.example.mas_cake1.data.remote.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import retrofit2.HttpException
import java.util.Calendar
import java.util.UUID

/** Server-owned business data; only UI preferences, cart, favorites and recents are local. */
object AppStore {
    private lateinit var prefs: SharedPreferences
    private lateinit var sessions: SessionStore
    private lateinit var auth: AuthRepository
    private lateinit var shop: ShopRepository
    private lateinit var journal: CheckoutJournal
    private lateinit var cakeJournal: CakeCreationJournal
    var pendingCake by mutableStateOf<PendingCakeCreation?>(null); private set
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var initialized = false
    private var generation = 0
    private var dataRevision = 0
    private var cartRevision = 0L
    private var detailRevision = 0L
    private var detailOrderId: Long? = null

    val cakes = mutableStateListOf<Cake>()
    val adminCakes = mutableStateListOf<Cake>()
    val orders = mutableStateListOf<Order>()
    val myOrders = mutableStateListOf<Order>()
    val cart = mutableStateListOf<CartItem>()
    val favorites = mutableStateListOf<String>()
    val recentlyViewed = mutableStateListOf<String>()
    val recentSearches = mutableStateListOf<String>()
    private val serverCustomers = mutableStateListOf<Customer>()
    private val operations = mutableStateListOf<String>()

    var settings by mutableStateOf(AppSettings()); private set
    var user by mutableStateOf<SessionUser?>(null); private set
    var sessionVerified by mutableStateOf(false); private set
    var sessionExpired by mutableStateOf(false); private set
    val isAdmin get() = sessionVerified && user?.role == "ADMIN"
    var catalogState by mutableStateOf(LoadState()); private set
    var settingsState by mutableStateOf(LoadState()); private set
    var profileState by mutableStateOf(LoadState()); private set
    var authState by mutableStateOf(LoadState()); private set
    var adminCakesState by mutableStateOf(LoadState()); private set
    var adminDetailState by mutableStateOf(LoadState()); private set
    var ordersState by mutableStateOf(LoadState()); private set
    var myOrdersState by mutableStateOf(LoadState()); private set
    var myOrderState by mutableStateOf(LoadState()); private set
    var myOrderDetail by mutableStateOf<Order?>(null); private set
    var customersState by mutableStateOf(LoadState()); private set
    var analyticsState by mutableStateOf(LoadState()); private set
    var operationError by mutableStateOf<UiError?>(null); private set
    var checkoutState by mutableStateOf(LoadState()); private set
    var pendingCheckout by mutableStateOf<PendingCheckout?>(null); private set
    var analytics by mutableStateOf<Analytics?>(null); private set
    val checkoutLocked get() = checkoutState.loading || pendingCheckout?.uncertain == true

    fun init(context: Context) {
        if (initialized) return
        initialized = true
        prefs = context.getSharedPreferences("mas_cake_store", Context.MODE_PRIVATE)
        cartRevision = prefs.getLong("cart_revision", 0L)
        val legacy = runCatching { JSONObject(prefs.getString("settings", "{}").orEmpty()) }.getOrDefault(JSONObject())
        settings = AppSettings(isEnglish = prefs.getBoolean("isEnglish", legacy.optBoolean("isEnglish", java.util.Locale.getDefault().language != "ru")),
            darkMode = prefs.getBoolean("darkMode", legacy.optBoolean("darkMode", false)))
        val legacyKeys = runCatching { JSONObject(prefs.getString("legacy_cake_keys", "{}").orEmpty()) }.getOrDefault(JSONObject())
        val legacyCakes = runCatching { JSONArray(prefs.getString("cakes", "[]")) }.getOrDefault(JSONArray())
        repeat(legacyCakes.length()) { index ->
            val cake = legacyCakes.optJSONObject(index) ?: return@repeat
            val id = cake.optString("id"); val imageKey = cake.optString("imageKey")
            if (id.isNotBlank() && imageKey.isNotBlank()) legacyKeys.put(id, imageKey)
        }
        // Capture descriptions before removing the old local catalog. The original v2 cart
        // is retained even after migration, and snapshot enrichment does not edit its revision.
        loadLocalCart(legacyCakes)
        prefs.edit().putBoolean("isEnglish", settings.isEnglish).putBoolean("darkMode", settings.darkMode)
            .apply { if (legacyKeys.length() > 0) putString("legacy_cake_keys", legacyKeys.toString()) }
            .remove("cakes").remove("orders").remove("customers").remove("settings").apply()
        favorites.addAll(loadStrings("favorites").distinct()); recentlyViewed.addAll(loadStrings("recentlyViewed")); recentSearches.addAll(loadStrings("recentSearches"))
        sessions = SessionStore(context.applicationContext)
        val client = ApiClient(sessions)
        auth = AuthRepository(client.retrofit.create(AuthApi::class.java), sessions)
        shop = ShopRepository(client.retrofit.create(ShopApi::class.java), context.applicationContext)
        journal = CheckoutJournal(context.applicationContext)
        cakeJournal = CakeCreationJournal(context.noBackupFilesDir, BuildConfig.BASE_URL)
        val initialSession = sessions.session.value
        initialSession?.let { installUser(it.user, verified = false) }
        scope.launch {
            var observedSession = initialSession
            sessions.session.collect { session ->
                if (session == null && user != null) clearUser(expired = true)
                // Non-null replacements are fresh auth/profile responses saved by the repository.
                // Reconcile them even if an Activity coroutine was cancelled after disk persistence.
                else if (session != null && session !== observedSession) {
                    installUser(session.user, verified = true)
                    profileState = LoadState(loaded = true)
                    sessionExpired = false
                }
                observedSession = session
            }
        }
        scope.launch {
            // exp only schedules a server check. The client never grants a role from a decoded JWT.
            sessions.session.map { it?.accessToken }.distinctUntilChanged().collectLatest { token ->
                val expiry = token?.let(::sessionExpiryMillis) ?: return@collectLatest
                val remaining = expiry - System.currentTimeMillis()
                if (remaining > 0) {
                    delay(remaining + 1000)
                    if (sessions.session.value?.accessToken == token) refreshProfile()
                }
            }
        }
        refreshCatalog(); refreshSettings()
        if (user != null) refreshProfile()
    }

    private fun installUser(value: SessionUser, verified: Boolean) {
        if (user?.id != value.id) {
            clearPrivateData()
            pendingCheckout = journal.read(value.id)
            if (value.role == "ADMIN") {
                pendingCake = runCatching { cakeJournal.read(value.id) }.getOrNull()
            }
        }
        user = value
        sessionVerified = verified
        settings = settings.copy(userName = value.name, userPhone = value.phone, userEmail = value.email)
    }

    private fun clearPrivateData() {
        generation++
        detailRevision++; detailOrderId = null; myOrderDetail = null
        orders.clear(); myOrders.clear(); adminCakes.clear(); serverCustomers.clear(); analytics = null
        adminDetailState = LoadState(); ordersState = LoadState(); myOrdersState = LoadState(); myOrderState = LoadState(); adminCakesState = LoadState()
        customersState = LoadState(); analyticsState = LoadState(); profileState = LoadState()
        checkoutState = LoadState(); pendingCheckout = null; pendingCake = null; operationError = null
    }

    private fun clearUser(expired: Boolean) {
        clearPrivateData(); user = null; sessionVerified = false; sessionExpired = expired
        settings = settings.copy(userName = "", userPhone = "", userEmail = "")
    }

    fun dismissSessionExpired() { sessionExpired = false }
    fun clearAuthError() { if (!authState.loading) authState = LoadState() }
    fun clearOperationError() { operationError = null }
    fun isBusy(key: String) = key in operations

    suspend fun register(name: String, phone: String, email: String, password: String): Boolean =
        authenticate { auth.register(name, phone, email, password) }
    suspend fun login(email: String, password: String): Boolean = authenticate { auth.login(email, password) }

    private suspend fun authenticate(action: suspend () -> Unit): Boolean {
        if (authState.loading) return false
        authState = LoadState(loading = true)
        return try {
            action()
            val value = requireNotNull(auth.session.value)
            generation++
            installUser(value.user, verified = true)
            profileState = LoadState(loaded = true); authState = LoadState(loaded = true); sessionExpired = false
            true
        } catch (cancelled: CancellationException) { authState = LoadState(); throw cancelled
        } catch (error: Exception) { authState = LoadState(error = error.toUiError()); false }
    }

    suspend fun logout() {
        clearUser(expired = false)
        withContext(NonCancellable) { auth.logout() }
    }

    /** Business settings and profile are never updated by this local preference function. */
    fun updateSettings(change: (AppSettings) -> AppSettings) {
        val updated = change(settings)
        settings = settings.copy(isEnglish = updated.isEnglish, darkMode = updated.darkMode)
        prefs.edit().putBoolean("isEnglish", settings.isEnglish).putBoolean("darkMode", settings.darkMode).apply()
    }

    private fun <T> load(state: LoadState, setState: (LoadState) -> Unit, protected: Boolean = false, admin: Boolean = false,
        read: suspend () -> T, accept: (T) -> Unit) {
        if (state.loading) return
        if ((protected && user == null) || (admin && !isAdmin)) {
            setState(LoadState(error = UiError("Sign in with an authorized account.", "Войдите в аккаунт с необходимыми правами.")))
            return
        }
        val started = generation
        setState(LoadState(loading = true, loaded = state.loaded))
        scope.launch {
            try {
                var revision = dataRevision
                var value = read()
                while (revision != dataRevision && (!protected || started == generation)) {
                    revision = dataRevision
                    value = read()
                }
                if (!protected || (started == generation && sessions.session.value != null)) {
                    accept(value); setState(LoadState(loaded = true))
                }
            } catch (cancelled: CancellationException) { throw cancelled
            } catch (error: Exception) {
                if (!protected || started == generation) setState(LoadState(error = error.toUiError()))
            }
        }
    }

    fun refreshCatalog() = load(catalogState, { catalogState = it }, read = { shop.cakes() }) {
        cakes.replaceWith(it); migrateLocalReferences(it)
    }
    fun refreshSettings() = load(settingsState, { settingsState = it }, read = { shop.settings() }) { settings = it.applyTo(settings) }
    fun refreshProfile() = load(profileState, { profileState = it }, protected = true, read = { auth.profile() }) { installUser(it, verified = true) }
    fun refreshMyOrders() = load(myOrdersState, { myOrdersState = it }, protected = true, read = { shop.myOrders() }) { myOrders.replaceWith(it) }
    fun refreshMyOrder(id: Long) {
        if (user?.role != "CUSTOMER" || id <= 0) {
            myOrderDetail = null
            myOrderState = LoadState(error = UiError("Sign in to view your order.", "Войдите для просмотра своего заказа."))
            return
        }
        if (myOrderState.loading && detailOrderId == id) return
        val ticket = ++detailRevision
        val started = generation
        detailOrderId = id
        myOrderDetail = null
        myOrderState = LoadState(loading = true)
        scope.launch {
            try {
                val result = shop.myOrder(id)
                require(result.id == id)
                if (ticket == detailRevision && started == generation && sessions.session.value != null) {
                    dataRevision++
                    myOrderDetail = result
                    myOrders.upsert(result) { it.id }
                    myOrderState = LoadState(loaded = true)
                }
            } catch (cancelled: CancellationException) { throw cancelled
            } catch (error: Exception) {
                if (ticket == detailRevision && started == generation) {
                    myOrderDetail = null
                    myOrderState = LoadState(error = error.toUiError())
                }
            }
        }
    }
    fun refreshAdminCakes() = load(adminCakesState, { adminCakesState = it }, protected = true, admin = true, read = { shop.adminCakes() }) { adminCakes.replaceWith(it) }
    fun refreshAdminOrder(id: Long) = load(adminDetailState, { adminDetailState = it },
        protected = true, admin = true, read = { shop.adminOrder(id) }) { detail ->
        orders.upsert(detail) { it.id }
    }
    fun refreshOrders() = load(ordersState, { ordersState = it }, protected = true, admin = true, read = { shop.adminOrders() }) { orders.replaceWith(it) }
    fun refreshCustomers() = load(customersState, { customersState = it }, protected = true, admin = true, read = { shop.customers() }) { serverCustomers.replaceWith(it) }
    fun refreshAnalytics() = load(analyticsState, { analyticsState = it }, protected = true, admin = true, read = { shop.analytics() }) { analytics = it }
    fun refreshAdmin() { refreshAdminCakes(); refreshOrders(); refreshCustomers(); refreshAnalytics(); refreshSettings() }

    private suspend fun <T> mutate(key: String, admin: Boolean = false, action: suspend () -> T, accept: (T) -> Unit): Boolean {
        if (isBusy(key)) return false
        if (user == null || !sessionVerified || (admin && !isAdmin)) {
            operationError = UiError("Please sign in with an authorized account.", "Войдите в аккаунт с необходимыми правами."); return false
        }
        val started = generation
        operations.add(key); operationError = null
        return try {
            val result = action()
            if (started == generation && sessions.session.value != null) { dataRevision++; accept(result); true } else false
        } catch (cancelled: CancellationException) { throw cancelled
        } catch (error: Exception) {
            if (started == generation) {
                operationError = error.toUiError()
                if (error is HttpException && error.code() == 409) {
                    if (key.startsWith("order:")) refreshOrders()
                    if (key.startsWith("cake:")) { refreshAdminCakes(); refreshCatalog() }
                }
            }
            false
        } finally { operations.remove(key) }
    }

    suspend fun saveProfile(name: String, phone: String, email: String) = mutate("profile", action = { auth.updateProfile(name, phone, email) }) {
        installUser(it, verified = true)
    }
    suspend fun saveBusinessSettings(value: AppSettings) = mutate("settings", admin = true, action = { shop.saveSettings(value.toRequest()) }) {
        settings = it.applyTo(settings); settingsState = LoadState(loaded = true)
    }
    fun cake(id: String) = cakes.firstOrNull { it.id == id }
    fun adminCake(id: String) = adminCakes.firstOrNull { it.id == id }
    fun newCakeId() = ""
    suspend fun upsertCake(value: Cake, image: Uri? = null): Boolean {
        val started = generation
        return mutate("cake:${value.id}", admin = true, action = {
            val uploaded = if (image == null) value else value.copy(imageUrl = shop.uploadImage(image), imageKey = "")
            if (started != generation || !isAdmin) throw CancellationException("Session changed")
            if (uploaded.id.isNotBlank()) shop.updateCake(uploaded)
            else {
                val owner = requireNotNull(user).id
                val attempt = PendingCakeCreation(owner, BuildConfig.BASE_URL, UUID.randomUUID().toString(),
                    com.google.gson.Gson().toJson(uploaded.toRequest()))
                withContext(NonCancellable) {
                    val saved = withContext(Dispatchers.IO) {
                        cakeJournal.read(owner) ?: attempt.also(cakeJournal::write)
                    }
                    check(started == generation)
                    pendingCake = saved
                    check(saved == attempt)
                }
                submitCake(attempt)
            }
        }) {
            adminCakes.upsert(it) { it.id }; refreshCatalog(); refreshAnalytics()
        }
    }
    private suspend fun submitCake(attempt: PendingCakeCreation): Cake {
        check(isAdmin && user?.id == attempt.userId && pendingCake == attempt)
        try {
            val result = shop.createCake(attempt)
            finishCakeSubmission(attempt)
            return result
        } catch (error: HttpException) {
            // Authentication failure or an uncertain result must retain the original UUID and photo URL.
            if (error.code() in setOf(400, 409, 413, 422)) {
                finishCakeSubmission(attempt)
            }
            throw error
        }
    }

    private suspend fun finishCakeSubmission(attempt: PendingCakeCreation) = withContext(NonCancellable) {
        withContext(Dispatchers.IO) { cakeJournal.clear(attempt.userId) }
        if (pendingCake == attempt) pendingCake = null
    }

    suspend fun retryCakeCreation() = mutate("cake:", admin = true, action = {
        submitCake(requireNotNull(pendingCake))
    }) {
        // A replay returns the creation snapshot. Fetch the current version, including any later edits.
        refreshAdminCakes(); refreshCatalog(); refreshAnalytics()
    }

    suspend fun deleteCake(id: String) = mutate("cake:$id", admin = true, action = { shop.deleteCake(id) }) {
        adminCakes.removeAll { it.id == id }; refreshCatalog(); refreshAnalytics()
    }
    private fun patchCake(id: String, request: CakePatchRequest) {
        scope.launch { mutate("cake:$id", admin = true, action = { shop.patchCake(id, request) }) {
            adminCakes.upsert(it) { it.id }; refreshCatalog(); refreshAnalytics()
        } }
    }
    fun setAvailable(id: String, available: Boolean) = patchCake(id, CakePatchRequest(available = available))
    fun setOnPromo(id: String, promo: Boolean) = patchCake(id, CakePatchRequest(onPromo = promo))
    fun order(id: Long) = orders.firstOrNull { it.id == id } ?: myOrders.firstOrNull { it.id == id }
    fun setOrderStatus(id: Long, status: OrderStatus) {
        scope.launch { mutate("order:$id", admin = true, action = { shop.changeStatus(id, status) }) {
            orders.upsert(it) { it.id }; refreshAnalytics(); refreshAdminCakes(); refreshCatalog()
        } }
    }
    fun customers(): List<Customer> = serverCustomers
    fun todayRevenue() = analytics?.todayRevenue ?: 0L
    fun countByStatus(status: OrderStatus) = analytics?.ordersByStatus?.get(status) ?: 0L
    fun bestSellers() = analytics?.bestSellers.orEmpty().map { it.cakeId to it.quantity }
    fun revenueLast7Days() = analytics?.revenueDays.orEmpty()

    fun isFavorite(id: String) = id in favorites
    fun removeFavorite(id: String) { favorites.removeAll { it == id }; saveStrings("favorites", favorites) }
    fun toggleFavorite(id: String) {
        if (id in favorites) removeFavorite(id)
        else { favorites.add(0, id); saveStrings("favorites", favorites) }
    }
    fun addRecentlyViewed(id: String) { recentlyViewed.remove(id); recentlyViewed.add(0, id); while (recentlyViewed.size > 3) recentlyViewed.removeAt(recentlyViewed.lastIndex); saveStrings("recentlyViewed", recentlyViewed) }
    fun addRecentSearch(query: String) {
        val q = query.trim(); if (q.isEmpty()) return
        recentSearches.removeAll { it.equals(q, true) }; recentSearches.add(0, q)
        while (recentSearches.size > 3) recentSearches.removeAt(recentSearches.lastIndex)
        saveStrings("recentSearches", recentSearches)
    }
    fun clearRecentSearches() { recentSearches.clear(); saveStrings("recentSearches", recentSearches) }

    fun addToCart(cakeId: String, weightKg: Double, quantity: Int = 1) {
        val product = cake(cakeId) ?: return
        if (checkoutLocked || weightKg !in WEIGHT_OPTIONS || quantity !in 1..100 || !product.canOrder) return
        val snapshot = CartProductSnapshot.from(product)
        val index = cart.indexOfFirst { it.cakeId == cakeId && it.weightKg == weightKg }
        if (index == -1) cart.add(CartItem(cakeId, weightKg, quantity, snapshot))
        else cart[index] = cart[index].copy(quantity = (cart[index].quantity + quantity).coerceAtMost(100), snapshot = snapshot)
        saveCart()
    }
    fun updateCartItem(index: Int, weightKg: Double, quantity: Int) {
        if (checkoutLocked || index !in cart.indices || weightKg !in WEIGHT_OPTIONS) return
        if (quantity <= 0) cart.removeAt(index) else cart[index] = cart[index].copy(weightKg = weightKg, quantity = quantity.coerceAtMost(100))
        saveCart()
    }
    fun removeCartItem(index: Int) { if (!checkoutLocked && index in cart.indices) { cart.removeAt(index); saveCart() } }
    fun cartItemName(item: CartItem, english: Boolean): String =
        cake(item.cakeId)?.let { CartProductSnapshot.from(it) }?.name(english)
            ?: (item.snapshot ?: CartProductSnapshot("", "", null, null)).name(english)
    fun cartItemUnit(item: CartItem, english: Boolean): String =
        (cake(item.cakeId)?.let(CartProductSnapshot::from) ?: item.snapshot
            ?: CartProductSnapshot("", "", null, null)).unitLabel(item.weightKg, english)
    fun linePriceOrNull(item: CartItem): Long? =
        (cake(item.cakeId)?.priceFor(item.weightKg) ?: item.snapshot?.priceFor(item.weightKg))?.times(item.quantity)
    fun linePrice(item: CartItem): Long = linePriceOrNull(item) ?: 0L
    fun cartItemAvailable(item: CartItem): Boolean {
        if (!catalogState.loaded || catalogState.loading || catalogState.error != null || item.quantity !in 1..100 || item.weightKg !in WEIGHT_OPTIONS) return false
        val product = cake(item.cakeId) ?: return false
        val requested = cart.filter { it.cakeId == item.cakeId }.sumOf { it.quantity.toLong() }
        return product.canOrder && requested <= product.stock
    }
    fun canCheckoutCart() = cart.size in 1..100 && cart.all(::cartItemAvailable)
    fun cartSubtotal() = cart.sumOf { linePrice(it) }
    fun cartDiscount(): Long = settings.promoDiscount(
        cart.filter { cake(it.cakeId)?.onPromo == true }.sumOf { linePrice(it) }
    )
    fun deliveryFeeFor(subtotal: Long, isDelivery: Boolean): Long = if (!isDelivery || subtotal == 0L || subtotal >= settings.freeDeliveryFrom) 0 else settings.deliveryFee
    val cartCount get() = cart.sumOf { it.quantity }

    fun clearCheckoutError() {
        if (!checkoutState.loading) checkoutState = LoadState()
    }

    /** A quote never submits an order or writes the retry journal. */
    suspend fun reviewOrder(input: CheckoutRequest): CheckoutReview? {
        if (checkoutLocked || !sessionVerified || user?.role != "CUSTOMER" || !canCheckoutCart()) return null
        val started = generation
        checkoutState = LoadState(loading = true)
        return try {
            val review = shop.quote(input)
            if (started != generation || sessions.session.value == null) return null
            checkoutState = LoadState()
            review
        } catch (cancelled: CancellationException) {
            if (started == generation) checkoutState = LoadState()
            throw cancelled
        } catch (error: Exception) {
            if (started == generation) {
                val issue = error.toUiError()
                checkoutState = LoadState(error = issue)
                if (issue.reason == "OUT_OF_STOCK") refreshCatalog()
            }
            null
        }
    }

    suspend fun placeOrder(draft: CheckoutRequest, review: CheckoutReview?): Order? {
        if (checkoutState.loading) return null
        val owner = user?.id ?: return null
        val started = generation
        val previous = pendingCheckout
        val input = if (previous?.uncertain == true) {
            // A retry must reuse the exact original payload, even after the quote expires.
            if (previous.request != draft) {
                checkoutState = LoadState(error = UiError("Resolve the previous submission first.", "Сначала проверьте результат предыдущей отправки."))
                return null
            }
            previous.request
        } else {
            review?.confirm(draft) ?: run {
                checkoutState = LoadState(error = UiError("Review the current total again.", "Расчёт устарел. Проверьте сумму ещё раз."))
                return null
            }
        }
        if (previous?.uncertain != true && !canCheckoutCart()) {
            checkoutState = LoadState(error = UiError("Check availability and remove unavailable items before checkout.",
                "Проверьте наличие и удалите недоступные товары перед оформлением."))
            return null
        }
        checkoutState = LoadState(loading = true)
        var attempted: PendingCheckout? = null
        return try {
            val pending = when {
                previous?.request != input -> PendingCheckout(owner, BuildConfig.BASE_URL, UUID.randomUUID().toString(), input, false, cartRevision)
                previous.uncertain -> previous
                else -> previous.copy(cartRevision = cartRevision)
            }
            attempted = pending
            withContext(Dispatchers.IO) { journal.write(pending.copy(uncertain = true)) }
            if (started != generation || sessions.session.value?.user?.id != owner) return null
            pendingCheckout = pending.copy(uncertain = true)
            val order = shop.checkout(pending.key, input)
            if (started != generation || sessions.session.value == null) return null
            dataRevision++
            myOrders.upsert(order) { it.id }
            // A journal may be replayed after switching accounts and editing the shared cart.
            // Consume only the unchanged draft that produced this attempt.
            if (cartRevision == pending.cartRevision) {
                cart.clear()
            }
            // Flush even on a replay whose earlier cart commit failed before journal cleanup.
            saveCart(synchronous = true)
            withContext(Dispatchers.IO) { journal.clear(owner) }
            pendingCheckout = null; checkoutState = LoadState(loaded = true); myOrderState = LoadState(loaded = true)
            refreshCatalog(); refreshMyOrders()
            order
        } catch (cancelled: CancellationException) { checkoutState = LoadState(); throw cancelled
        } catch (error: Exception) {
            if (started == generation) {
                val issue = error.toUiError()
                // The server resolves an existing key before stock checks. A definite rejection
                // of this same body therefore permits editing; a lost response does not.
                val rejected = error is HttpException && issue.reason != "IDEMPOTENCY_CONFLICT" &&
                    (error.code() in setOf(400, 404, 409, 413, 422) || (error.code() == 403 && attempted?.uncertain == false))
                if (rejected) {
                    val rejectedAttempt = attempted?.copy(uncertain = false)
                    pendingCheckout = rejectedAttempt
                    withContext(Dispatchers.IO) { runCatching { rejectedAttempt?.let { journal.write(it) } } }
                }
                if (started == generation) {
                    checkoutState = LoadState(error = issue)
                    if (issue.reason == "OUT_OF_STOCK") refreshCatalog()
                }
            }
            null
        }
    }

    const val DAY = 24L * 60 * 60 * 1000
    fun startOfDay(daysAgo: Int = 0): Long = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0); add(Calendar.DAY_OF_YEAR, -daysAgo)
    }.timeInMillis
    fun isToday(time: Long) = time >= startOfDay() && time < startOfDay() + DAY
    private fun <T> MutableList<T>.replaceWith(values: List<T>) { clear(); addAll(values) }
    private fun <T, K> MutableList<T>.upsert(value: T, key: (T) -> K) {
        val index = indexOfFirst { key(it) == key(value) }; if (index < 0) add(0, value) else set(index, value)
    }
    private fun readCart(raw: String?): List<CartItem> {
        val array = runCatching { JSONArray(raw ?: "[]") }.getOrDefault(JSONArray())
        return (0 until array.length()).mapNotNull { index ->
            runCatching {
                val item = array.getJSONObject(index)
                CartItem(item.getString("cakeId"), item.getDouble("weightKg"), item.getInt("quantity"),
                    item.optJSONObject("snapshot")?.let(::readCartSnapshot))
            }.getOrNull()
        }
    }
    private fun readCartSnapshot(value: JSONObject): CartProductSnapshot = CartProductSnapshot(
        value.optString("nameEn"), value.optString("nameRu"),
        if (value.has("isPerPiece") && !value.isNull("isPerPiece")) value.optBoolean("isPerPiece") else null,
        if (value.has("pricePerUnit") && !value.isNull("pricePerUnit")) value.optLong("pricePerUnit").takeIf { it >= 0 }
        else if (value.has("pricePerKg") && !value.isNull("pricePerKg")) value.optLong("pricePerKg").takeIf { it >= 0 } else null
    )
    private fun storedCart() = readCart(prefs.getString(if (prefs.contains("cart_v3")) "cart_v3" else "cart_v2", "[]"))
    private fun loadLocalCart(legacyCakes: JSONArray) {
        val legacy = (0 until legacyCakes.length()).mapNotNull { legacyCakes.optJSONObject(it) }
            .associate { it.optString("id") to readCartSnapshot(it) }
        cart.replaceWith(storedCart().map { item ->
            if (item.snapshot != null) item else item.copy(snapshot = legacy[item.cakeId])
        })
        saveCart(synchronous = true)
    }
    private fun saveCart(synchronous: Boolean = false) {
        val array = JSONArray()
        cart.forEach { item ->
            val row = JSONObject().put("cakeId", item.cakeId).put("weightKg", item.weightKg).put("quantity", item.quantity)
            item.snapshot?.let { snapshot ->
                row.put("snapshot", JSONObject().put("nameEn", snapshot.nameEn).put("nameRu", snapshot.nameRu)
                    .put("isPerPiece", snapshot.isPerPiece ?: JSONObject.NULL).put("pricePerUnit", snapshot.pricePerUnit ?: JSONObject.NULL))
            }
            array.put(row)
        }
        val serialized = array.toString()
        fun content(items: List<CartItem>) = items.map { Triple(it.cakeId, it.weightKg, it.quantity) }
        if (content(cart) != content(storedCart())) cartRevision++
        val edit = prefs.edit().putString("cart_v3", serialized).putLong("cart_revision", cartRevision)
        if (!prefs.contains("cart_v2_backup")) prefs.getString("cart_v2", null)?.let { edit.putString("cart_v2_backup", it) }
        if (synchronous) check(edit.commit()) else edit.apply()
    }
    private fun migrateLocalReferences(catalog: List<Cake>) {
        val raw = prefs.getString("legacy_cake_keys", "{}").orEmpty()
        val keys = runCatching { JSONObject(raw) }.getOrDefault(JSONObject())
        val byImage = catalog.filter { it.imageKey.isNotBlank() }.groupBy { it.imageKey }.filterValues { it.size == 1 }
        fun mapped(id: String) = byImage[keys.optString(id)]?.single()?.id ?: id
        favorites.replaceWith(favorites.map(::mapped).distinct())
        recentlyViewed.replaceWith(recentlyViewed.map(::mapped).distinct())
        val byId = catalog.associateBy { it.id }
        cart.replaceWith(cart.map { item ->
            val id = if (checkoutLocked) item.cakeId else mapped(item.cakeId)
            item.copy(cakeId = id, snapshot = byId[id]?.let(CartProductSnapshot::from) ?: item.snapshot)
        })
        saveCart()
        saveStrings("favorites", favorites); saveStrings("recentlyViewed", recentlyViewed)
        val referenced = favorites + recentlyViewed + cart.map { it.cakeId }
        if (referenced.none { keys.has(it) }) prefs.edit().remove("legacy_cake_keys").apply()
    }
    private fun saveStrings(key: String, values: List<String>) { prefs.edit().putString(key, JSONArray(values).toString()).apply() }
    private fun loadStrings(key: String): List<String> = runCatching {
        val array = JSONArray(prefs.getString(key, "[]")); (0 until array.length()).map { array.getString(it) }
    }.getOrDefault(emptyList())
}

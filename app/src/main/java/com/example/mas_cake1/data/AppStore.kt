package com.example.mas_cake1.data

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import androidx.compose.runtime.*
import com.example.mas_cake1.BuildConfig
import com.example.mas_cake1.MasCakeApplication
import com.example.mas_cake1.data.remote.*
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import retrofit2.HttpException
import java.util.Calendar
import java.util.UUID

/** Compose projection of Room snapshots and device-local shopping preferences. */
object AppStore {
    private lateinit var app: MasCakeApplication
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
    val isAdmin get() = user?.role == "ADMIN"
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
        app = context.applicationContext as MasCakeApplication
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
        startCache(context)
    }

    private fun installUser(value: SessionUser, verified: Boolean) {
        if (user?.id != value.id || user?.role != value.role) {
            if (user != null) clearUser(expired = false) else clearPrivateData()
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

    private var cleanup: Job? = null

    private fun clearUser(expired: Boolean) {
        val owner = user?.id
        if (owner != null) {
            cart.clear()
            favorites.clear()
            recentlyViewed.clear()
            recentSearches.clear()
            prefs.edit().clear().putBoolean("isEnglish", settings.isEnglish).putBoolean("darkMode", settings.darkMode).apply()
            val images = app.detachAdminImages()
            cleanup = scope.launch {
                cacheLock.withLock {
                    withContext(Dispatchers.IO) {
                        // Preserve uncertain idempotency keys through re-authentication only.
                        if (!expired) {
                            journal.clear(owner)
                            cakeJournal.clear(owner)
                        }
                        cache.purgeExcept(null)
                        app.clearAdminImages(owner, images)
                        releaseUnusedPhotos()
                    }
                }
            }
        }
        clearPrivateData(); user = null; sessionVerified = false; sessionExpired = expired
        settings = settings.copy(userName = "", userPhone = "", userEmail = "")
    }

    private fun releaseUnusedPhotos() {
        val retained = prefs.all.filterKeys { it.startsWith("draft:") && ":cake:" in it }
            .keys.mapNotNull { loadStrings(it).lastOrNull() }.toSet()
        val resolver = app.contentResolver
        resolver.persistedUriPermissions.filter { it.uri.toString() !in retained }.forEach {
            runCatching { resolver.releasePersistableUriPermission(it.uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        }
    }

    fun draft(key: String): List<String>? = loadStrings("draft:${user?.id}:$key").takeIf { it.isNotEmpty() }

    fun saveDraft(key: String, fields: List<String>) {
        if (user != null) saveStrings("draft:${user?.id}:$key", fields)
    }

    fun clearDraft(key: String) {
        prefs.edit().remove("draft:${user?.id}:$key").apply()
        if (key.startsWith("cake:")) scope.launch(Dispatchers.IO) { releaseUnusedPhotos() }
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
        if (!online || !network.online()) { authState = LoadState(error = offlineError); return false }
        authState = LoadState(loading = true)
        return try {
            action()
            val value = requireNotNull(auth.session.value)
            installUser(value.user, verified = true)
            commit(Resources.profile, { listOf(value.user) }) { installUser(it.single(), true) }
            syncAccount()
            profileState = LoadState(loaded = true); authState = LoadState(loaded = true); sessionExpired = false
            true
        } catch (cancelled: CancellationException) { authState = LoadState(); throw cancelled
        } catch (error: Exception) { authState = LoadState(error = error.toUiError()); false }
    }

    suspend fun logout() {
        clearUser(expired = false)
        withContext(NonCancellable) { auth.logout(); cleanup?.join() }
    }

    /** Business settings and profile are never updated by this local preference function. */
    fun updateSettings(change: (AppSettings) -> AppSettings) {
        val updated = change(settings)
        settings = settings.copy(isEnglish = updated.isEnglish, darkMode = updated.darkMode)
        prefs.edit().putBoolean("isEnglish", settings.isEnglish).putBoolean("darkMode", settings.darkMode).apply()
    }

    private val cacheLock = kotlinx.coroutines.sync.Mutex()
    private lateinit var cache: ShopCache
    private lateinit var network: Connectivity
    private var ready = false
    private var networkRevision = 0
    private val running = mutableSetOf<String>()
    private val refreshed = mutableMapOf<String, Long>()
    private val offlineError = UiError("Offline. Connect to continue.", "Нет сети. Подключитесь к интернету.")
    var online by mutableStateOf(false); private set
    val canWrite get() = online && sessionVerified
    val categories = mutableStateListOf<CakeCategory>().apply { addAll(CakeCategory.entries) }

    private fun startCache(context: Context) {
        cache = ShopCache(context.applicationContext)
        network = Connectivity(context.applicationContext) { connected ->
            if (online != connected) {
                online = connected
                networkRevision++
                if (ready && connected) {
                    if (operationError == offlineError) operationError = null
                    if (authState.error == offlineError) authState = LoadState()
                    synchronize()
                }
            }
        }
        network.start()
        scope.launch {
            val owner = user
            cacheLock.withLock {
                try {
                    withContext(Dispatchers.IO) { cache.purgeExcept(owner?.id) }
                } catch (error: android.database.sqlite.SQLiteException) {
                    android.util.Log.w("ShopCache", "Cannot open cache", error)
                }
                restore(Resources.categories) { categories.replaceWith(it) }
                restore(Resources.catalog) { showCatalog(it); catalogState = loaded }
                restore(Resources.settings) { showSettings(it.single()); settingsState = loaded }
                if (owner != null && user == owner) {
                    restore(Resources.profile, owner.id) {
                        val profile = it.single()
                        if (profile.id == owner.id && profile.role == owner.role) installUser(profile, verified = false)
                    }
                    profileState = loaded
                    if (owner.role == "CUSTOMER") {
                        restore(Resources.history, owner.id) { showHistory(it); myOrdersState = loaded }
                    } else if (owner.role == "ADMIN") {
                        restore(Resources.products, owner.id) { adminCakes.replaceWith(it); adminCakesState = loaded }
                        restore(Resources.orders, owner.id) { orders.replaceWith(it); ordersState = loaded }
                        restore(Resources.customers, owner.id) { serverCustomers.replaceWith(it); customersState = loaded }
                        restore(Resources.analytics, owner.id) { analytics = it.single(); analyticsState = loaded }
                    }
                }
            }
            ready = true
            synchronize()
        }
    }

    private val loaded = LoadState(loaded = true)

    private suspend fun <T : Any> restore(resource: Resource<T>, owner: String = "", show: (List<T>) -> Unit) {
        val started = generation
        try {
            val data = withContext(Dispatchers.IO) { cache.read(resource, owner) } ?: return
            if (!resource.personal || started == generation && user?.id == owner) show(data)
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (error: Exception) { android.util.Log.w("ShopCache", "Cannot restore ${resource.name}", error) }
    }

    private var lastSync = 0L

    fun onForeground() {
        if (ready && online && android.os.SystemClock.elapsedRealtime() - lastSync >= 60_000L) synchronize()
    }

    private fun synchronize() {
        lastSync = android.os.SystemClock.elapsedRealtime()
        refreshed.clear()
        refreshCatalog()
        refreshSettings()
        if (user != null) refreshProfile()
        syncAccount()
    }

    private fun syncAccount() {
        if (isAdmin) {
            refreshAdminCakes()
            refreshOrders()
            refreshCustomers()
            refreshAnalytics()
        } else if (user?.role == "CUSTOMER") refreshMyOrders()
    }

    private fun showCatalog(values: List<Cake>) {
        if (cakes != values) {
            cakes.replaceWith(values)
            migrateLocalReferences(values)
        }
    }

    private fun showSettings(value: SettingsDto) { settings = value.applyTo(settings) }

    private fun showHistory(values: List<Order>) {
        myOrders.replaceWith(values)
        detailOrderId?.let { id ->
            myOrderDetail = values.find { it.id == id }
            myOrderState = loaded
        }
    }

    // Serialize Room commits and the matching Compose projection, including partial updates.
    private suspend fun <T : Any> commit(
        resource: Resource<T>,
        values: ShopCache.(String) -> List<T>,
        show: (List<T>) -> Unit
    ) {
        val started = generation
        val owner = if (resource.personal) user?.id ?: return else ""
        cacheLock.withLock {
            if (resource.personal && started != generation) return
            val stored = withContext(Dispatchers.IO) {
                cache.save(resource, owner, cache.values(owner))
            }
            if (!resource.personal || started == generation && sessions.session.value?.user?.id == owner) show(stored)
        }
    }

    private fun <T : Any> load(resource: Resource<T>, state: LoadState, set: (LoadState) -> Unit,
        read: suspend () -> List<T>, show: (List<T>) -> Unit) {
        if (!ready || resource.personal && user == null) return
        if (resource.name.startsWith("admin.") && !isAdmin) return
        if (!online) {
            if (!state.loaded) set(LoadState(error = offlineError))
            return
        }
        val started = generation
        val key = if (resource.personal) "$started:${resource.name}" else resource.name
        val now = android.os.SystemClock.elapsedRealtime()
        if (now - (refreshed[key] ?: -60000L) < 1500L || !running.add(key)) return
        val connection = networkRevision
        fun valid() = !resource.personal || started == generation && sessions.session.value != null
        if (!state.loaded) set(LoadState(loading = true))
        scope.launch {
            var retry = false
            try {
                val revision = dataRevision
                val result = read()
                if (!valid()) return@launch
                if (revision != dataRevision) {
                    retry = true
                    return@launch
                }
                commit(resource, { result }, show)
                if (valid()) {
                    set(loaded)
                    refreshed[key] = android.os.SystemClock.elapsedRealtime()
                }
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (error: Exception) {
                if (valid()) {
                    if (resource === Resources.profile && !sessionVerified && state.loaded && online) {
                        profileState = loaded.copy(error = error.toUiError())
                    } else set(if (state.loaded) loaded else LoadState(error = error.toUiError()))
                    retry = connection != networkRevision
                }
            } finally {
                running.remove(key)
                if (retry && valid()) load(resource, state, set, read, show)
            }
        }
    }

    fun refreshCatalog() = load(Resources.catalog, catalogState, { catalogState = it }, shop::cakes, ::showCatalog)
    fun refreshSettings() = load(Resources.settings, settingsState, { settingsState = it },
        { listOf(shop.settings().also { it.applyTo(settings) }) }, { showSettings(it.single()) })
    fun refreshProfile() = load(Resources.profile, profileState, { profileState = it },
        { listOf(auth.profile()) }, { installUser(it.single(), verified = true) })
    fun refreshMyOrders() = load(Resources.history, myOrdersState, { myOrdersState = it }, shop::myOrders, ::showHistory)
    fun refreshAdminCakes() = load(Resources.products, adminCakesState, { adminCakesState = it }, shop::adminCakes) { adminCakes.replaceWith(it) }
    fun refreshOrders() = load(Resources.orders, ordersState, { ordersState = it }, shop::adminOrders) { orders.replaceWith(it) }
    fun refreshCustomers() = load(Resources.customers, customersState, { customersState = it }, shop::customers) { serverCustomers.replaceWith(it) }
    fun refreshAnalytics() = load(Resources.analytics, analyticsState, { analyticsState = it }, { listOf(shop.analytics()) }) { analytics = it.single() }
    fun refreshAdmin() { syncAccount(); refreshSettings() }

    private suspend fun storeOrder(value: Order, admin: Boolean) {
        val resource = if (admin) Resources.orders else Resources.history
        commit(resource, { owner ->
            read(resource, owner).orEmpty().toMutableList().apply { upsert(value) { it.id } }
        }) {
            if (admin) orders.replaceWith(it) else showHistory(it)
        }
    }

    fun refreshMyOrder(id: Long) = refreshDetail(id, false)
    fun refreshAdminOrder(id: Long) = refreshDetail(id, true)

    private fun refreshDetail(id: Long, admin: Boolean) {
        if (id <= 0 || (admin && !isAdmin) || (!admin && user?.role != "CUSTOMER")) return
        val cached = (if (admin) orders else myOrders).find { it.id == id }
        if (!admin) myOrderDetail = cached
        fun set(state: LoadState) { if (admin) adminDetailState = state else myOrderState = state }
        val started = generation
        val resource = if (admin) Resources.orders else Resources.history
        val key = "$started:${resource.name}"
        val detailKey = "$key:$id"
        if (detailOrderId == id && detailKey in running) return
        detailOrderId = id
        val ticket = ++detailRevision
        set(when {
            cached != null -> loaded
            !online -> LoadState(error = offlineError)
            else -> LoadState(loading = true)
        })
        if (!ready || !online) return
        if (cached != null && (key in running || android.os.SystemClock.elapsedRealtime() - (refreshed[key] ?: -60000L) < 1500)) return
        running.add(detailKey)
        val revision = dataRevision
        scope.launch {
            try {
                val detail = if (admin) shop.adminOrder(id) else shop.myOrder(id)
                require(detail.id == id)
                if (ticket != detailRevision || started != generation) return@launch
                if (revision == dataRevision) storeOrder(detail, admin)
                if (ticket == detailRevision) set(loaded)
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (error: Exception) {
                if (ticket == detailRevision && cached == null) set(LoadState(error = error.toUiError()))
            } finally { running.remove(detailKey) }
        }
    }

    private suspend fun <T> mutate(key: String, admin: Boolean = false, action: suspend () -> T, accept: suspend (T) -> Unit): Boolean {
        if (isBusy(key)) return false
        if (!online || !network.online()) { operationError = offlineError; return false }
        if (user == null || !sessionVerified || (admin && !isAdmin)) {
            operationError = UiError("Please sign in with an authorized account.", "Войдите в аккаунт с необходимыми правами."); return false
        }
        val started = generation
        operations.add(key); operationError = null
        return try {
            val result = action()
            if (started != generation || sessions.session.value == null) return false
            dataRevision++
            refreshed.clear()
            accept(result)
            started == generation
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
        commit(Resources.profile, { _ -> listOf(it) }) { stored -> installUser(stored.single(), true) }
    }
    suspend fun saveBusinessSettings(value: AppSettings) = mutate("settings", admin = true, action = { shop.saveSettings(value.toRequest()) }) {
        it.applyTo(settings)
        commit(Resources.settings, { _ -> listOf(it) }) { stored -> showSettings(stored.single()) }
        settingsState = loaded
    }
    private suspend fun storeCake(value: Cake) {
        commit(Resources.products, { owner ->
            read(Resources.products, owner).orEmpty().toMutableList().apply { upsert(value) { it.id } }
        }) {
            adminCakes.replaceWith(it)
        }
    }

    fun cake(id: String) = cakes.firstOrNull { it.id == id }
    fun adminCake(id: String) = adminCakes.firstOrNull { it.id == id }
    fun newCakeId() = ""
    suspend fun upsertCake(value: Cake, image: Uri? = null): Boolean {
        val started = generation
        return mutate("cake:${value.id}", admin = true, action = {
            val uploaded = if (image == null) value else value.copy(imageUrl = shop.uploadImage(image), imageKey = "")
            if (started != generation || !isAdmin) throw CancellationException("Session changed")
            if (!network.online()) throw DisplayException(offlineError)
            if (uploaded.id.isNotBlank()) shop.updateCake(uploaded)
            else {
                val owner = requireNotNull(user).id
                val attempt = PendingCakeCreation(owner, BuildConfig.BASE_URL, UUID.randomUUID().toString(),
                    com.google.gson.Gson().toJson(uploaded.toRequest()))
                withContext(NonCancellable) {
                    val saved = cacheLock.withLock {
                        check(started == generation)
                        withContext(Dispatchers.IO) {
                            cakeJournal.read(owner) ?: attempt.also(cakeJournal::write)
                        }
                    }
                    check(started == generation)
                    pendingCake = saved
                    check(saved == attempt)
                }
                submitCake(attempt)
            }
        }) {
            storeCake(it); refreshCatalog(); refreshAnalytics()
        }
    }
    private suspend fun submitCake(attempt: PendingCakeCreation): Cake {
        check(isAdmin && user?.id == attempt.userId && pendingCake == attempt)
        try {
            if (!network.online()) throw DisplayException(offlineError)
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
        commit(Resources.products, { owner ->
            read(Resources.products, owner).orEmpty().filterNot { it.id == id }
        }) { adminCakes.replaceWith(it) }
        refreshCatalog()
        refreshAnalytics()
    }
    private fun patchCake(id: String, request: CakePatchRequest) {
        scope.launch { mutate("cake:$id", admin = true, action = { shop.patchCake(id, request) }) {
            storeCake(it); refreshCatalog(); refreshAnalytics()
        } }
    }
    fun setAvailable(id: String, available: Boolean) = patchCake(id, CakePatchRequest(available = available))
    fun setOnPromo(id: String, promo: Boolean) = patchCake(id, CakePatchRequest(onPromo = promo))
    fun order(id: Long) = orders.firstOrNull { it.id == id } ?: myOrders.firstOrNull { it.id == id }
    fun setOrderStatus(id: Long, status: OrderStatus) {
        scope.launch { mutate("order:$id", admin = true, action = { shop.changeStatus(id, status) }) {
            storeOrder(it, true); refreshAnalytics(); refreshAdminCakes(); refreshCatalog()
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
        if (!online || !network.online() || checkoutLocked || !sessionVerified || user?.role != "CUSTOMER" || !canCheckoutCart()) return null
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
        if (checkoutState.loading || !online || !network.online() || !sessionVerified || user?.role != "CUSTOMER") return null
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
            cacheLock.withLock {
                if (started != generation) return null
                withContext(Dispatchers.IO) { journal.write(pending.copy(uncertain = true)) }
            }
            if (started != generation || sessions.session.value?.user?.id != owner) return null
            pendingCheckout = pending.copy(uncertain = true)
            if (!network.online()) throw DisplayException(offlineError)
            val order = shop.checkout(pending.key, input)
            if (started != generation || sessions.session.value == null) return null
            dataRevision++
            refreshed.clear()
            storeOrder(order, false)
            if (started != generation) return null
            clearDraft("checkout")
            // Consume only the unchanged draft that produced this attempt.
            if (cartRevision == pending.cartRevision) {
                cart.clear()
            }
            // Flush even on a replay whose earlier cart commit failed before journal cleanup.
            saveCart(synchronous = true)
            withContext(Dispatchers.IO) { journal.clear(owner) }
            if (started != generation) return null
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
                    cacheLock.withLock {
                        if (started == generation) withContext(Dispatchers.IO) {
                            runCatching { rejectedAttempt?.let { journal.write(it) } }
                        }
                    }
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
    private fun <T> MutableList<T>.replaceWith(values: List<T>) { if (this != values) { clear(); addAll(values) } }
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

package com.example.mas_cake1

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import com.example.mas_cake1.ui.components.*
import com.example.mas_cake1.ui.theme.tr
import com.example.mas_cake1.data.AppStore
import com.example.mas_cake1.data.CakeCategory
import com.example.mas_cake1.data.remote.LoadState
import com.example.mas_cake1.ui.screens.*
import com.example.mas_cake1.ui.screens.admin.*
import com.example.mas_cake1.ui.theme.LocalEnglish
import com.example.mas_cake1.ui.theme.MAS_CAKE1Theme
import com.example.mas_cake1.ui.theme.Mas

class MainActivity : ComponentActivity() {
    private var appStarted = false
    private val requestLocalNetwork = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) startApp() else showLocalNetworkPermission()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (hasBackendAccess()) {
            startApp()
        } else {
            showLocalNetworkPermission()
            requestLocalNetwork.launch(Manifest.permission.ACCESS_LOCAL_NETWORK)
        }
    }

    override fun onResume() {
        super.onResume()
        // Also handles permission being enabled in Android settings after a denial.
        if (!appStarted && hasBackendAccess()) startApp()
    }

    private fun hasBackendAccess(): Boolean {
        if (!BuildConfig.DEBUG || Build.VERSION.SDK_INT < 37) return true
        val host = Uri.parse(BuildConfig.BASE_URL).host.orEmpty().lowercase()
        val segments = host.split('.')
        val parts = segments.mapNotNull { it.toIntOrNull() }
        val privateIpv4 = segments.size == 4 && parts.size == 4 && parts.all { it in 0..255 } && (parts[0] == 10 ||
            (parts[0] == 192 && parts[1] == 168) || (parts[0] == 172 && parts[1] in 16..31) ||
            (parts[0] == 169 && parts[1] == 254))
        val privateIpv6 = host.trim('[', ']').let { ':' in it && (it.startsWith("fc") || it.startsWith("fd") || it.startsWith("fe80:")) }
        if (!privateIpv4 && !privateIpv6 && !host.endsWith(".local")) return true
        return checkSelfPermission(Manifest.permission.ACCESS_LOCAL_NETWORK) == PackageManager.PERMISSION_GRANTED
    }

    private fun startApp() {
        if (appStarted) return
        AppStore.init(applicationContext)
        appStarted = true
        AppStore.refreshCatalog()
        AppStore.refreshSettings()
        setContent { MasCakeApp() }
    }

    private fun showLocalNetworkPermission() {
        val preferences = getSharedPreferences("mas_cake_store", MODE_PRIVATE)
        setContent {
            MAS_CAKE1Theme(darkTheme = preferences.getBoolean("darkMode", false)) {
                CompositionLocalProvider(LocalEnglish provides preferences.getBoolean("isEnglish", true)) {
                    Surface(Modifier.fillMaxSize(), color = Mas.colors.background) {
                        Column(Modifier.fillMaxSize().systemBarsPadding().padding(24.dp),
                            verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(tr("Allow local network access to connect to the bakery server on your computer.",
                                "Разрешите доступ к локальной сети для подключения к серверу кондитерской на компьютере."), color = Mas.colors.text)
                            Spacer(Modifier.height(20.dp))
                            PrimaryButton(tr("Allow local network", "Разрешить доступ к сети"), onClick = {
                                requestLocalNetwork.launch(Manifest.permission.ACCESS_LOCAL_NETWORK)
                            })
                            TextButton(onClick = {
                                startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
                            }) { Text(tr("Open app settings", "Открыть настройки приложения")) }
                        }
                    }
                }
            }
        }
    }
}

/** One entry of the back stack. [arg] / [arg2] carry things like a cake id or a search query. */
data class Screen(val route: String, val arg: String = "", val arg2: String = "")

class Navigator private constructor(initialStack: List<Screen>) {
    constructor(start: Screen) : this(listOf(start))

    val stack = initialStack.toMutableStateList()
    val current: Screen get() = stack.last()
    val canGoBack: Boolean get() = stack.size > 1

    fun go(route: String, arg: String = "", arg2: String = "") {
        stack.add(Screen(route, arg, arg2))
    }

    fun back() {
        if (stack.size > 1) stack.removeAt(stack.lastIndex)
    }

    /** Clears history, e.g. after logging out or finishing an order. */
    fun reset(route: String) {
        stack.clear()
        stack.add(Screen(route))
    }

    companion object {
        /** Save the live stack, including arguments, without carrying history to another account. */
        fun saver(ownerId: () -> String?, server: String) = listSaver<Navigator, String>(
            save = { navigator ->
                listOf(server, ownerId().orEmpty()) + navigator.stack.flatMap { listOf(it.route, it.arg, it.arg2) }
            },
            restore = { values ->
                if (values.size < 5 || (values.size - 2) % 3 != 0 ||
                    values[0] != server || values[1] != ownerId().orEmpty()) null
                else Navigator(values.drop(2).chunked(3).map { Screen(it[0], it[1], it[2]) })
            }
        )
    }
}

@Composable
fun MasCakeApp() {
    val settings = AppStore.settings
    val scope = rememberCoroutineScope()
    var afterLogin by rememberSaveable { mutableStateOf("role") }
    var accessDenied by remember { mutableStateOf(false) }
    val nav = rememberSaveable(saver = Navigator.saver({ AppStore.user?.id }, BuildConfig.BASE_URL)) {
        Navigator(Screen("splash"))
    }

    // Retain browsing state while a product is open, but drop it when its route is popped.
    val browsingState = rememberSaveableStateHolder()
    LaunchedEffect(nav.stack.toList()) {
        for (route in listOf("customer", "category", "search")) {
            if (nav.stack.none { it.route == route }) browsingState.removeState(route)
        }
    }

    // Tabs are remembered here, so coming back from a cake page keeps you on the same tab.
    var customerTab by rememberSaveable { mutableIntStateOf(0) }
    var adminTab by rememberSaveable { mutableIntStateOf(0) }

    fun openCustomer(tab: Int = 0) {
        customerTab = tab
        nav.reset("customer")
    }
    fun requestLogin(target: String) {
        afterLogin = target
        AppStore.clearAuthError()
        nav.go("login")
    }
    fun protectedRoute(route: String) {
        if (AppStore.user == null) requestLogin(route) else nav.go(route)
    }
    fun finishLogin() {
        if (afterLogin == "admin" && !AppStore.isAdmin) {
            accessDenied = true
            nav.reset("role")
        } else if (afterLogin in setOf("checkout", "myOrders", "editProfile")) {
            customerTab = if (afterLogin == "checkout") 3 else 4
            nav.reset("customer")
            nav.go(afterLogin)
        } else nav.reset(afterLogin)
    }
    LaunchedEffect(AppStore.sessionExpired) {
        if (AppStore.sessionExpired) {
            afterLogin = "role"
            nav.reset("login")
        }
    }

    val toggleLanguage = { AppStore.updateSettings { it.copy(isEnglish = !it.isEnglish) } }

    MAS_CAKE1Theme(darkTheme = settings.darkMode) {
        CompositionLocalProvider(LocalEnglish provides settings.isEnglish) {
            BackHandler(enabled = nav.canGoBack && !AppStore.authState.loading && !AppStore.checkoutState.loading) { nav.back() }

            if (accessDenied) AlertDialog(
                onDismissRequest = { accessDenied = false },
                title = { Text(tr("Admin access required", "Нужны права администратора")) },
                text = { Text(tr("Sign in with an account assigned the ADMIN role on the server.", "Войдите в аккаунт с назначенной на сервере ролью ADMIN.")) },
                confirmButton = { TextButton(onClick = { accessDenied = false; scope.launch { AppStore.logout(); requestLogin("admin") } }) { Text(tr("Sign in", "Войти")) } },
                dismissButton = { TextButton(onClick = { accessDenied = false }) { Text(tr("Close", "Закрыть")) } }
            )
            Surface(modifier = Modifier.fillMaxSize(), color = Mas.colors.background) {
                AnimatedContent(
                    targetState = nav.current,
                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                    label = "screens"
                ) { screen ->
                    if (screen.route in setOf("checkout", "editProfile", "myOrders", "myOrder") && AppStore.user?.role != "CUSTOMER") {
                        LaunchedEffect(screen.route) {
                            afterLogin = if (screen.route == "myOrder") "myOrders" else screen.route
                            AppStore.clearAuthError()
                            nav.reset("login")
                        }
                        return@AnimatedContent
                    }
                    if (screen.route.startsWith("admin") && !AppStore.isAdmin) {
                        AdminAccessRequired(
                            onSignIn = { requestLogin("admin") },
                            onBack = { nav.reset("role") }
                        )
                        return@AnimatedContent
                    }
                    val needsCatalog = screen.route in setOf("product", "category", "search", "checkout")
                    val needsProfile = screen.route in setOf("editProfile", "checkout")
                    val pageState = combineStates(
                        if (needsCatalog) combineStates(AppStore.catalogState, AppStore.settingsState) else LoadState(loaded = true),
                        if (needsProfile) AppStore.profileState else LoadState(loaded = true)
                    )
                    RemoteContent(pageState, onRetry = {
                        if (needsCatalog) { AppStore.refreshCatalog(); AppStore.refreshSettings() }
                        if (needsProfile) AppStore.refreshProfile()
                    }) {
                    when (screen.route) {
                        // ---------------------------------------------------- onboarding
                        "splash" -> SplashScreen(
                            onStartClicked = {
                                nav.go("role")
                            },
                            onLanguageToggle = toggleLanguage
                        )

                        "register" -> RegisterScreen(
                            onSignUpClicked = { name, phone, email, password ->
                                scope.launch { if (AppStore.register(name, phone, email, password)) finishLogin() }
                            },
                            state = AppStore.authState,
                            onLoginClicked = { AppStore.clearAuthError(); nav.back(); nav.go("login") },
                            onBackClicked = { nav.back() },
                            onLanguageToggle = toggleLanguage
                        )

                        "login" -> LoginScreen(
                            state = AppStore.authState,
                            sessionExpired = AppStore.sessionExpired,
                            onLogin = { email, password -> scope.launch { if (AppStore.login(email, password)) finishLogin() } },
                            onRegister = { AppStore.clearAuthError(); nav.go("register") },
                            onBack = { AppStore.dismissSessionExpired(); nav.reset("role") },
                            onLanguageToggle = toggleLanguage
                        )

                        "role" -> RoleSelectionScreen(
                            onCustomerSelected = { openCustomer() },
                            onAdminSelected = {
                                adminTab = 0
                                if (AppStore.user == null) requestLogin("admin")
                                else if (AppStore.sessionVerified && !AppStore.isAdmin) accessDenied = true
                                else nav.reset("admin")
                            },
                            onBackClicked = { nav.back() },
                            onLanguageToggle = toggleLanguage
                        )

                        // ---------------------------------------------------- customer
                        "customer" -> browsingState.SaveableStateProvider(screen.route) {
                            CustomerMainScreen(
                                selectedTab = customerTab,
                                onTabSelected = { customerTab = it },
                                onOpenCake = { nav.go("product", it) },
                                onOpenCategory = { nav.go("category", it.name) },
                                onSearch = { query, filter -> nav.go("search", query, filter) },
                                onCheckout = { protectedRoute("checkout") },
                                onLanguageToggle = toggleLanguage,
                                onEditProfile = { protectedRoute("editProfile") },
                                onFavorites = { nav.go("favorites") },
                                onMyOrders = { protectedRoute("myOrders") },
                                onSettings = { nav.go("settings") },
                                onLogout = { if (AppStore.user == null) requestLogin("customer") else scope.launch { AppStore.logout(); nav.reset("splash") } }
                            )
                        }

                        "product" -> ProductDetailScreen(
                            cakeId = screen.arg,
                            onBackClicked = { nav.back() },
                            onGoToCart = { openCustomer(tab = 3) }
                        )

                        "category" -> browsingState.SaveableStateProvider(screen.route) {
                            CategoryCakesScreen(
                                category = runCatching { CakeCategory.valueOf(screen.arg) }.getOrDefault(CakeCategory.USUAL),
                                onBackClicked = { nav.back() },
                                onCakeSelected = { nav.go("product", it) }
                            )
                        }

                        "search" -> browsingState.SaveableStateProvider(screen.route) {
                            SearchResultsScreen(
                                initialQuery = screen.arg,
                                initialFilter = screen.arg2,
                                onBackClicked = { nav.back() },
                                onCakeSelected = { nav.go("product", it) }
                            )
                        }

                        "checkout" -> CheckoutScreen(
                            onBackClicked = { nav.back() },
                            onOrderPlaced = { order ->
                                nav.reset("customer")
                                nav.go("success", order.id.toString())
                            }
                        )

                        "success" -> SuccessScreen(
                            orderId = screen.arg.toLongOrNull() ?: 0L,
                            onBackToHome = { openCustomer(tab = 0) }
                        )

                        "editProfile" -> EditProfileScreen(onBack = { nav.back() })
                        "favorites" -> FavoritesScreen(onBack = { nav.back() }, onOpenCake = { nav.go("product", it) })
                        "myOrders" -> MyOrdersScreen(onBack = { nav.back() }, onOpenOrder = { nav.go("myOrder", it.toString()) })
                        "myOrder" -> CustomerOrderDetailScreen(orderId = screen.arg.toLongOrNull() ?: 0L, onBack = { nav.back() })
                        "settings" -> SettingsScreen(onBack = { nav.back() })

                        // ---------------------------------------------------- admin
                        "admin" -> AdminMainScreen(
                            selectedTab = adminTab,
                            onTabSelected = { adminTab = it },
                            onOpenOrder = { nav.go("adminOrder", it.toString()) },
                            onEditCake = { nav.go("adminCakeEdit", it) },
                            onAddCake = { nav.go("adminCakeEdit", "") },
                            onOpenPromo = { nav.go("adminPromo") },
                            onOpenCustomers = { nav.go("adminCustomers") },
                            onExit = { scope.launch { AppStore.logout(); nav.reset("role") } }
                        )

                        "adminOrder" -> AdminOrderDetailScreen(
                            orderId = screen.arg.toLongOrNull() ?: 0L,
                            onBack = { nav.back() }
                        )

                        "adminCakeEdit" -> AdminCakeEditScreen(
                            cakeId = screen.arg,
                            onBack = { nav.back() }
                        )

                        "adminPromo" -> AdminPromoScreen(onBack = { nav.back() })
                        "adminCustomers" -> AdminCustomersScreen(onBack = { nav.back() })
                    }
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminAccessRequired(onSignIn: () -> Unit, onBack: () -> Unit) {
    if (AppStore.user != null && !AppStore.sessionVerified) {
        RemoteContent(AppStore.profileState, AppStore::refreshProfile) { }
    } else {
        Column(Modifier.fillMaxSize().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Text(tr("Sign in with a server ADMIN account to open this panel.", "Для входа в панель нужен аккаунт с серверной ролью ADMIN."), color = Mas.colors.text)
            Spacer(Modifier.height(16.dp))
            PrimaryButton(tr("Sign in", "Войти"), onClick = onSignIn)
            TextButton(onClick = onBack) { Text(tr("Back", "Назад")) }
        }
    }
}

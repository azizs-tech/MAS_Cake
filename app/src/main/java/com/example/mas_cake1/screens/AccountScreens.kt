package com.example.mas_cake1.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.mas_cake1.data.AppStore
import com.example.mas_cake1.data.formatKg
import com.example.mas_cake1.data.formatRub
import com.example.mas_cake1.ui.components.*
import com.example.mas_cake1.ui.theme.LocalEnglish
import com.example.mas_cake1.ui.theme.Mas
import com.example.mas_cake1.ui.theme.tr
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import android.util.Patterns
import kotlinx.coroutines.launch

// ------------------------------------------------------------------ Edit profile (feature 10)

@Composable
fun EditProfileScreen(onBack: () -> Unit) {
    val settings = AppStore.settings
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { AppStore.clearOperationError() }
    val initial = remember { listOf(settings.userName, settings.userPhone, settings.userEmail) }
    val draft = remember { AppStore.draft("profile")?.takeIf { it.size == initial.size } ?: initial }
    var name by remember { mutableStateOf(draft[0]) }
    var phone by remember { mutableStateOf(draft[1]) }
    var email by remember { mutableStateOf(draft[2]) }
    val fields = listOf(name, phone, email)
    LaunchedEffect(fields) {
        if (fields == initial) AppStore.clearDraft("profile") else AppStore.saveDraft("profile", fields)
    }

    Scaffold(topBar = { BackTopBar(tr("Edit profile", "Редактировать профиль"), onBack) }, containerColor = Mas.colors.background) { padding ->
        Column(Modifier.padding(padding).padding(16.dp).imePadding()) {
            listOf(
                Triple(name, tr("Name", "Имя"), KeyboardType.Text),
                Triple(phone, tr("Phone number", "Номер телефона"), KeyboardType.Phone),
                Triple(email, tr("Email", "Эл. почта"), KeyboardType.Email)
            ).forEachIndexed { i, (value, label, kb) ->
                OutlinedTextField(
                    value = value,
                    onValueChange = { v -> when (i) { 0 -> name = v; 1 -> phone = v; else -> email = v } },
                    label = { Text(label) },
                    singleLine = true,
                    enabled = !AppStore.isBusy("profile"),
                    keyboardOptions = KeyboardOptions(keyboardType = kb),
                    shape = RoundedCornerShape(12.dp),
                    colors = masTextFieldColors(),
                    modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)
                )
            }
            Spacer(Modifier.height(12.dp))
            OperationError(AppStore.operationError)
            PrimaryButton(tr("Save", "Сохранить"), enabled = AppStore.canWrite && !AppStore.isBusy("profile") && name.isNotBlank() &&
                (com.example.mas_cake1.data.validPhone(phone) || (phone.isBlank() && settings.userPhone.isBlank())) && Patterns.EMAIL_ADDRESS.matcher(email.trim()).matches(), onClick = {
                scope.launch { if (AppStore.saveProfile(name, phone, email)) { AppStore.clearDraft("profile"); onBack() } }
            })
        }
    }
}

// ------------------------------------------------------------------ Favorites (feature 8)

@Composable
fun FavoritesScreen(onBack: () -> Unit, onOpenCake: (String) -> Unit) {
    val favorites = AppStore.favorites.toList()
    val catalogConfirmed = AppStore.catalogState.loaded && !AppStore.catalogState.loading && AppStore.catalogState.error == null
    Scaffold(topBar = { BackTopBar(tr("Favorites", "Избранное"), onBack) {
        TextButton(onClick = AppStore::refreshCatalog, enabled = !AppStore.catalogState.loading) { Text(tr("Refresh", "Обновить")) }
    } }, containerColor = Mas.colors.background) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            if (AppStore.catalogState.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
            Box(Modifier.padding(horizontal = 16.dp)) { OperationError(AppStore.catalogState.error) }
            if (favorites.isEmpty()) {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    EmptyState(
                        tr("No favorites yet", "Пока нет избранного"),
                        tr("Tap the ♡ on any cake to save it here.", "Нажмите ♡ на любом торте, чтобы сохранить его здесь.")
                    )
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(favorites, key = { it }) { id ->
                        val cake = AppStore.cake(id)
                        if (cake != null) CakeGridCard(cake, onClick = { onOpenCake(cake.id) })
                        else Card(colors = CardDefaults.cardColors(containerColor = Mas.colors.surface), shape = RoundedCornerShape(16.dp)) {
                            Column(Modifier.padding(12.dp)) {
                                Text(
                                    if (catalogConfirmed) tr("Saved cake unavailable", "Сохранённый торт недоступен")
                                    else tr("Availability not confirmed", "Доступность не подтверждена"),
                                    fontWeight = FontWeight.Bold, color = Mas.colors.text
                                )
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    if (catalogConfirmed) tr("This cake is not in the current catalog.", "Этого торта нет в текущем каталоге.")
                                    else tr("Refresh the catalog to check this saved cake.", "Обновите каталог, чтобы проверить сохранённый торт."),
                                    fontSize = 13.sp, color = Mas.colors.textMuted
                                )
                                TextButton(onClick = { AppStore.removeFavorite(id) }) {
                                    Text(tr("Remove from favorites", "Удалить из избранного"))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

// ------------------------------------------------------------------ My orders

@Composable
fun MyOrdersScreen(onBack: () -> Unit, onOpenOrder: (Long) -> Unit = {}) {
    val en = LocalEnglish.current
    LaunchedEffect(AppStore.user?.id) { AppStore.refreshMyOrders() }
    val myOrders = AppStore.myOrders
    val dateFormat = remember { SimpleDateFormat("dd.MM.yyyy, HH:mm", Locale.getDefault()) }

    Scaffold(topBar = { BackTopBar(tr("My orders", "Мои заказы"), onBack) {
        TextButton(onClick = AppStore::refreshMyOrders, enabled = !AppStore.myOrdersState.loading) { Text(tr("Refresh", "Обновить")) }
    } }, containerColor = Mas.colors.background) { padding ->
        RemoteContent(AppStore.myOrdersState, AppStore::refreshMyOrders, Modifier.padding(padding)) {
        if (myOrders.isEmpty()) {
            Box(Modifier.padding(padding).fillMaxSize(), contentAlignment = Alignment.Center) {
                EmptyState(tr("No orders yet", "Заказов пока нет"), tr("Your orders will appear here.", "Здесь появятся ваши заказы."))
            }
        } else {
            LazyColumn(Modifier.padding(padding), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                items(myOrders, key = { it.id }) { order ->
                    CustomerOrderCard(order, onClick = { onOpenOrder(order.id) })
                }
            }
        }
    }
}
}

// ------------------------------------------------------------------ Settings (feature 13: dark mode)

@Composable
fun SettingsScreen(onBack: () -> Unit) {
    val settings = AppStore.settings
    Scaffold(topBar = { BackTopBar(tr("Settings", "Настройки"), onBack) }, containerColor = Mas.colors.background) { padding ->
        Column(Modifier.padding(padding).padding(16.dp)) {
            SettingSwitch(Icons.Default.DarkMode, tr("Dark mode", "Тёмная тема"), tr("Dark brown / black look", "Тёмно-коричневое оформление"), settings.darkMode) { v ->
                AppStore.updateSettings { it.copy(darkMode = v) }
            }
            SettingSwitch(Icons.Default.Language, tr("English language", "Английский язык"), tr("Switch off for Russian", "Выключите для русского"), settings.isEnglish) { v ->
                AppStore.updateSettings { it.copy(isEnglish = v) }
            }
            Row(Modifier.fillMaxWidth().padding(vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Notifications, null, tint = Mas.colors.accent)
                Spacer(Modifier.width(16.dp))
                Text(
                    tr("Order statuses come from the server. Refresh My orders to see updates.", "Статусы приходят с сервера. Обновите «Мои заказы», чтобы увидеть изменения."),
                    color = Mas.colors.textMuted, fontSize = 14.sp
                )
            }
        }
    }
}

@Composable
fun SettingSwitch(icon: ImageVector, title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = Mas.colors.accent)
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = Mas.colors.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            Text(subtitle, color = Mas.colors.textMuted, fontSize = 13.sp)
        }
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(checkedTrackColor = Mas.colors.primary, checkedThumbColor = Mas.colors.onPrimary)
        )
    }
    HorizontalDivider(color = Mas.colors.divider)
}

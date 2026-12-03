package com.example.mas_cake1.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.mas_cake1.BuildConfig
import com.example.mas_cake1.data.*
import com.example.mas_cake1.data.remote.CartItemDto
import com.example.mas_cake1.data.remote.CheckoutRequest
import com.example.mas_cake1.ui.components.*
import com.example.mas_cake1.ui.theme.*
import kotlinx.coroutines.launch

@Composable
fun CheckoutScreen(onBackClicked: () -> Unit, onOrderPlaced: (Order) -> Unit) {
    val settings = AppStore.settings
    val pending = AppStore.pendingCheckout
    val saved = pending?.request
    val scope = rememberCoroutineScope()
    val ownerId = AppStore.user?.id
    val draft = rememberSaveable(ownerId, pending?.key,
        saver = CheckoutDraftState.saver(ownerId, BuildConfig.BASE_URL, pending?.key)) {
        CheckoutDraftState(saved?.isDelivery ?: true, saved?.customerName ?: settings.userName,
            saved?.phone ?: settings.userPhone, saved?.address.orEmpty(), saved?.dateTime.orEmpty(), saved?.specialRequest.orEmpty())
    }
    var isDelivery by draft.isDelivery
    var name by draft.name
    var phone by draft.phone
    var address by draft.address
    var date by draft.date
    var request by draft.request
    val busy = AppStore.checkoutState.loading
    val locked = AppStore.checkoutLocked
    val input = if (pending?.uncertain == true) pending.request else CheckoutRequest(
        name.trim(), phone.trim(), isDelivery, if (isDelivery) address.trim() else "", date.trim(), request.trim(),
        AppStore.cart.map { CartItemDto(it.cakeId, it.weightKg, it.quantity) }
    )
    val canConfirm = input.items.isNotEmpty() && input.customerName.isNotBlank() && validPhone(input.phone) &&
        input.dateTime.isNotBlank() && (!input.isDelivery || input.address.isNotBlank()) && AppStore.sessionVerified && AppStore.user?.role == "CUSTOMER" &&
        (pending?.uncertain == true || AppStore.canCheckoutCart())

    Scaffold(topBar = { BackTopBar(tr("Checkout", "Оформление"), { if (!busy) onBackClicked() }) }, containerColor = Mas.colors.background) { padding ->
        Column(Modifier.padding(padding).fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(16.dp)) {
            Text(tr("How would you like to receive your order?", "Как вам удобнее получить заказ?"), fontSize = 19.sp, fontWeight = FontWeight.Bold, color = Mas.colors.text)
            Spacer(Modifier.height(8.dp))
            DeliveryOption(isDelivery, tr("Courier delivery", "Доставка курьером"), !locked) { isDelivery = true }
            DeliveryOption(!isDelivery, tr("Pickup from bakery", "Самовывоз из кондитерской"), !locked) { isDelivery = false }
            Spacer(Modifier.height(12.dp))
            InfoRow(Icons.Default.Schedule, tr("We work ${settings.openTime}–${settings.closeTime}", "Мы работаем ${settings.openTime}–${settings.closeTime}"))
            Spacer(Modifier.height(12.dp))
            CheckoutField(name, { name = it }, tr("Your name", "Ваше имя"), enabled = !locked)
            CheckoutField(phone, { phone = it }, tr("Phone number", "Номер телефона"), KeyboardType.Phone, enabled = !locked)
            if (isDelivery) CheckoutField(address, { address = it }, tr("Delivery address", "Адрес доставки"), enabled = !locked)
            CheckoutField(date, { date = it }, tr("Date and time", "Дата и время"), placeholder = tr("e.g., 30 November, 14:00", "Например: 30 ноября, 14:00"), enabled = !locked)
            CheckoutField(request, { request = it }, tr("Special requests (optional)", "Пожелания (необязательно)"), singleLine = false, enabled = !locked)
            Text(tr("Payment upon receipt", "Оплата при получении"), fontWeight = FontWeight.Bold, color = Mas.colors.text)
            Text(tr("Online payment is not connected.", "Онлайн-оплата не подключена."), color = Mas.colors.textMuted)
            Spacer(Modifier.height(16.dp))
            Text(tr("The server calculates the final price, delivery fee and discount when accepting the order.", "Сервер рассчитает итоговую сумму, доставку и скидку при приёме заказа."), color = Mas.colors.textMuted)
            if (pending?.uncertain == true) Text(
                tr("The previous result is not confirmed. Retry this same submission; it will not create a duplicate. Order details are locked until the result is known.",
                    "Результат предыдущей отправки не подтверждён. Повторите её — дубликат не создастся. Данные заказа заблокированы до получения результата."),
                color = Mas.colors.accent, modifier = Modifier.padding(vertical = 12.dp)
            )
            if (AppStore.user?.role != "CUSTOMER") Text(tr("Please use a customer account to place an order.", "Для оформления войдите в аккаунт покупателя."), color = Mas.colors.textMuted)
            OperationError(AppStore.checkoutState.error)
            Spacer(Modifier.height(20.dp))
            PrimaryButton(
                if (busy) tr("Sending…", "Отправка…") else if (pending?.uncertain == true) tr("Check submission", "Проверить отправку") else tr("Place order", "Оформить заказ"),
                enabled = canConfirm && !busy,
                onClick = { scope.launch { AppStore.placeOrder(input)?.let(onOrderPlaced) } }
            )
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun DeliveryOption(selected: Boolean, text: String, enabled: Boolean, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(enabled = enabled, onClick = onClick), verticalAlignment = Alignment.CenterVertically) {
        RadioButton(selected = selected, onClick = onClick, enabled = enabled, colors = RadioButtonDefaults.colors(selectedColor = Mas.colors.primary))
        Text(text, color = Mas.colors.text)
    }
}

@Composable
private fun CheckoutField(value: String, onChange: (String) -> Unit, label: String, keyboard: KeyboardType = KeyboardType.Text,
    placeholder: String? = null, singleLine: Boolean = true, enabled: Boolean = true) {
    OutlinedTextField(value = value, onValueChange = onChange, label = { Text(label) },
        placeholder = if (placeholder == null) null else { { Text(placeholder) } }, singleLine = singleLine,
        enabled = enabled, minLines = if (singleLine) 1 else 2, keyboardOptions = KeyboardOptions(keyboardType = keyboard),
        shape = RoundedCornerShape(12.dp), colors = masTextFieldColors(), modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp))
}

package com.example.mas_cake1.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.mas_cake1.BuildConfig
import com.example.mas_cake1.data.*
import com.example.mas_cake1.data.remote.CartItemDto
import com.example.mas_cake1.data.remote.CheckoutRequest
import com.example.mas_cake1.data.remote.CheckoutReview
import com.example.mas_cake1.ui.components.*
import com.example.mas_cake1.ui.theme.*
import kotlinx.coroutines.launch

@Composable
fun CheckoutScreen(onBackClicked: () -> Unit, onOrderPlaced: (Order) -> Unit) {
    val settings = AppStore.settings
    val pending = AppStore.pendingCheckout
    val saved = pending?.request
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    val ownerId = AppStore.user?.id
    val draft = rememberSaveable(ownerId, pending?.key,
        saver = CheckoutDraftState.saver(ownerId, BuildConfig.BASE_URL, pending?.key)) {
        val fields = AppStore.draft("checkout")?.takeIf { it.size == 6 && pending?.uncertain != true }
        if (fields != null) CheckoutDraftState(fields[0].toBoolean(), fields[1], fields[2], fields[3], fields[4], fields[5])
        else CheckoutDraftState(saved?.isDelivery ?: true, saved?.customerName ?: settings.userName,
            saved?.phone ?: settings.userPhone, saved?.address.orEmpty(),
            CheckoutTime.display(saved?.dateTime.orEmpty()), saved?.specialRequest.orEmpty())
    }
    var isDelivery by draft.isDelivery
    var name by draft.name
    var phone by draft.phone
    var address by draft.address
    var date by draft.date
    var request by draft.request
    var showPicker by remember { mutableStateOf(false) }
    var attempted by rememberSaveable { mutableStateOf(false) }
    val busy = AppStore.checkoutState.loading
    val locked = AppStore.checkoutLocked
    val retry = pending?.uncertain == true
    val selectedTime = remember(date) { CheckoutTime.parse(date) }
    val input = if (retry) pending.request else CheckoutRequest(
        name.trim(), phone.trim(), isDelivery, if (isDelivery) address.trim() else "",
        selectedTime?.let { CheckoutTime.wire(it) }.orEmpty(), request.trim(),
        AppStore.cart.map {
            val weight = if (AppStore.cake(it.cakeId)?.isPerPiece == true) 1.0 else it.weightKg
            CartItemDto(it.cakeId, weight, it.quantity)
        }
    )
    // A changed draft or a recreated screen always needs a fresh review.
    var review by remember(ownerId, input, AppStore.online) { mutableStateOf<CheckoutReview?>(null) }
    val fields = listOf(isDelivery.toString(), name, phone, address, date, request)
    LaunchedEffect(fields) {
        if (!retry && ownerId == AppStore.user?.id && !AppStore.checkoutState.loaded) AppStore.saveDraft("checkout", fields)
    }
    val customer = AppStore.user?.role == "CUSTOMER"
    val canOrder = customer && (retry || AppStore.canCheckoutCart())
    val timeError = if (retry) null else CheckoutTime.error(selectedTime, settings)
    val serverError = AppStore.checkoutState.error
    val serverTimeError = serverError?.takeIf { it.reason in setOf("INVALID_DATETIME", "DATETIME_NOT_FUTURE", "OUTSIDE_BUSINESS_HOURS") }
    val nameError = when {
        input.customerName.isBlank() -> tr("Enter your name", "Укажите имя")
        input.customerName.toByteArray().size > 500 -> tr("Shorten the name", "Сократите имя")
        else -> null
    }
    val phoneError = if (validPhone(input.phone)) null else tr("Enter a phone number with 10–15 digits", "В номере должно быть от 10 до 15 цифр")
    val addressError = when {
        input.isDelivery && input.address.isBlank() -> tr("Enter the delivery address", "Укажите адрес доставки")
        input.address.toByteArray().size > 2000 -> tr("Shorten the address", "Сократите адрес")
        else -> null
    }
    val noteError = if (input.specialRequest.toByteArray().size > 5000) tr("Shorten the note", "Сократите пожелания") else null
    val fieldError = listOfNotNull(nameError, phoneError, addressError, timeError?.text(LocalEnglish.current), noteError).firstOrNull()

    fun confirm(calculation: CheckoutReview?) {
        review = null
        scope.launch { AppStore.placeOrder(input, calculation)?.let(onOrderPlaced) }
    }

    BackHandler(enabled = busy) { }
    if (showPicker) PickupDateTimePicker(selectedTime, settings, onSelect = {
        date = it
        AppStore.clearCheckoutError()
        showPicker = false
    }, onDismiss = { showPicker = false })
    review?.let { calculation ->
        OrderReviewDialog(calculation, onEdit = { review = null }, onConfirm = { confirm(calculation) })
    }

    Scaffold(topBar = { BackTopBar(tr("Checkout", "Оформление"), { if (!busy) onBackClicked() }) }, containerColor = Mas.colors.background) { padding ->
        Column(Modifier.padding(padding).consumeWindowInsets(padding).fillMaxSize().imePadding()
            .verticalScroll(rememberScrollState()).padding(16.dp)) {
            Text(tr("How would you like to receive your order?", "Как вам удобнее получить заказ?"),
                fontSize = 19.sp, fontWeight = FontWeight.Bold, color = Mas.colors.text)
            Spacer(Modifier.height(8.dp))
            DeliveryOption(isDelivery, tr("Courier delivery", "Доставка курьером"), !locked) {
                isDelivery = true
                AppStore.clearCheckoutError()
            }
            DeliveryOption(!isDelivery, tr("Pickup from bakery", "Самовывоз из кондитерской"), !locked) {
                isDelivery = false
                AppStore.clearCheckoutError()
            }
            Spacer(Modifier.height(12.dp))
            CheckoutField(name, { name = it }, tr("Your name", "Ваше имя"), enabled = !locked,
                error = nameError.takeIf { attempted })
            CheckoutField(phone, { phone = it }, tr("Phone number", "Номер телефона"), KeyboardType.Phone,
                enabled = !locked, error = phoneError.takeIf { attempted || phone.isNotBlank() })
            if (isDelivery) CheckoutField(address, { address = it }, tr("Delivery address", "Адрес доставки"),
                enabled = !locked, error = addressError.takeIf { attempted })
            InfoRow(Icons.Default.Schedule, tr(
                "Open ${settings.openTime}–${settings.closeTime} (Moscow time)",
                "Работаем ${settings.openTime}–${settings.closeTime} по Москве"
            ))
            CheckoutField(date, { date = it }, tr("Date and time", "Дата и время"),
                placeholder = tr("DD.MM.YYYY HH:MM", "ДД.ММ.ГГГГ ЧЧ:ММ"), enabled = !locked,
                error = (serverTimeError ?: timeError?.takeIf { attempted || date.isNotBlank() })?.text(LocalEnglish.current),
                trailingIcon = {
                    IconButton(enabled = !locked, onClick = { focus.clearFocus(); showPicker = true }) {
                        Icon(Icons.Default.CalendarMonth, tr("Select date and time", "Выбрать дату и время"), tint = Mas.colors.primary)
                    }
                }
            )
            CheckoutField(request, { request = it }, tr("Special requests (optional)", "Пожелания (необязательно)"),
                singleLine = false, enabled = !locked, error = noteError)
            if (retry && !busy) Text(
                tr("Check your previous submission before making changes. Retrying will not duplicate the order.",
                    "Проверьте результат предыдущей отправки. Повторная проверка не создаст второй заказ."),
                color = Mas.colors.text, modifier = Modifier.padding(vertical = 12.dp)
            ) else {
                Text(tr("Payment upon receipt", "Оплата при получении"), fontWeight = FontWeight.Bold, color = Mas.colors.text)
                Text(tr("Check the total before confirming your order.", "На следующем шаге вы увидите сумму и сможете подтвердить заказ."),
                    color = Mas.colors.textMuted)
            }
            if (!customer) Text(tr("Sign in as a customer to order.", "Для оформления войдите в аккаунт покупателя."), color = Mas.colors.textMuted)
            else if (!canOrder) Text(tr("Check the items in your cart.", "Проверьте наличие тортов в корзине."), color = Mas.colors.offer)
            if (attempted && fieldError != null && !retry) {
                Text(tr("Check the highlighted fields.", "Проверьте выделенные поля."),
                    color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 8.dp))
            }
            OperationError(serverError?.takeUnless { it == serverTimeError })
            Spacer(Modifier.height(20.dp))
            PrimaryButton(
                when {
                    busy -> tr("Please wait…", "Подождите…")
                    retry -> tr("Check submission", "Проверить отправку")
                    else -> tr("Review order", "Проверить заказ")
                },
                enabled = canOrder && AppStore.online && AppStore.sessionVerified && !busy,
                onClick = {
                    focus.clearFocus()
                    if (retry) confirm(null)
                    else {
                        attempted = true
                        if (fieldError == null && CheckoutTime.error(selectedTime, settings) == null) {
                            scope.launch { review = AppStore.reviewOrder(input) }
                        }
                    }
                }
            )
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun DeliveryOption(selected: Boolean, text: String, enabled: Boolean, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(enabled = enabled, onClick = onClick), verticalAlignment = Alignment.CenterVertically) {
        RadioButton(selected = selected, enabled = enabled, onClick = onClick, colors = RadioButtonDefaults.colors(selectedColor = Mas.colors.primary))
        Text(text, color = Mas.colors.text)
    }
}

@Composable
private fun CheckoutField(
    value: String, onChange: (String) -> Unit, label: String, keyboard: KeyboardType = KeyboardType.Text,
    placeholder: String? = null, singleLine: Boolean = true, enabled: Boolean = true,
    error: String? = null, trailingIcon: @Composable (() -> Unit)? = null
) {
    OutlinedTextField(
        value = value, onValueChange = { AppStore.clearCheckoutError(); onChange(it) }, label = { Text(label) },
        placeholder = if (placeholder == null) null else { { Text(placeholder) } }, singleLine = singleLine,
        isError = error != null, supportingText = error?.let { { Text(it) } }, trailingIcon = trailingIcon,
        enabled = enabled, minLines = if (singleLine) 1 else 2, keyboardOptions = KeyboardOptions(keyboardType = keyboard),
        shape = RoundedCornerShape(14.dp), colors = masTextFieldColors(), modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
    )
}

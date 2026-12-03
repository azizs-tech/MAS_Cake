package com.example.mas_cake1.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.mas_cake1.data.*
import com.example.mas_cake1.ui.components.*
import com.example.mas_cake1.ui.theme.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

@Composable
fun CustomerOrderCard(order: Order, onClick: () -> Unit) {
    val en = LocalEnglish.current
    val created = remember(order.createdAt) {
        SimpleDateFormat("dd.MM.yyyy, HH:mm", Locale.ROOT).apply {
            timeZone = TimeZone.getTimeZone("Europe/Moscow")
        }.format(Date(order.createdAt))
    }
    Card(modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = Mas.colors.surface), shape = RoundedCornerShape(16.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(tr("Order #${order.id}", "Заказ №${order.id}"), fontWeight = FontWeight.Bold, color = Mas.colors.text, fontSize = 17.sp)
            StatusChip(order.status)
            Text(created, color = Mas.colors.textMuted, fontSize = 13.sp)
            order.items.forEach { item ->
                Text("• ${item.title(en)}, ${formatKg(item.weightKg, en)} ×${item.quantity}", color = Mas.colors.text, fontSize = 14.sp)
            }
            Text(formatRub(order.total), fontWeight = FontWeight.Bold, color = Mas.colors.accent)
        }
    }
}

@Composable
fun CustomerOrderDetailScreen(orderId: Long, onBack: () -> Unit) {
    val owner = AppStore.user?.id
    LaunchedEffect(orderId, owner) { if (owner != null) AppStore.refreshMyOrder(orderId) }
    Scaffold(topBar = { BackTopBar(tr("Order #$orderId", "Заказ №$orderId"), onBack) }, containerColor = Mas.colors.background) { padding ->
        // This screen deliberately reads only the authenticated customer's detail, never the admin cache.
        val order = AppStore.myOrderDetail?.takeIf { it.id == orderId }
        RemoteContent(AppStore.myOrderState, { AppStore.refreshMyOrder(orderId) }, Modifier.padding(padding)) {
            if (owner == null || order == null) {
                Box(Modifier.padding(padding).fillMaxSize()) {
                    EmptyState(tr("Order not found", "Заказ не найден"), tr("Refresh your orders or sign in again.", "Обновите заказы или войдите повторно."))
                }
            } else CustomerOrderDetails(order, { AppStore.refreshMyOrder(orderId) }, Modifier.padding(padding))
        }
    }
}

@Composable
fun CustomerOrderDetails(order: Order, onRefresh: () -> Unit, modifier: Modifier = Modifier) {
    val en = LocalEnglish.current
    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        TextButton(onClick = onRefresh) { Text(tr("Refresh status", "Обновить статус")) }
        Text(tr("Status", "Статус"), fontWeight = FontWeight.Bold, color = Mas.colors.text)
        StatusChip(order.status)
        InfoRow(Icons.Default.Person, order.customerName)
        InfoRow(Icons.Default.Phone, order.phone)
        InfoRow(if (order.isDelivery) Icons.Default.LocationOn else Icons.Default.Storefront,
            if (order.isDelivery) tr("Courier delivery", "Доставка курьером") else tr("Pickup from bakery", "Самовывоз из кондитерской"))
        if (order.isDelivery) Text(order.address, color = Mas.colors.text)
        InfoRow(Icons.Default.Schedule, order.dateTime)
        Text(tr("Special requests", "Пожелания"), color = Mas.colors.text, fontWeight = FontWeight.Bold)
        Text(order.specialRequest.ifBlank { if (en) "None" else "Нет" }, color = Mas.colors.text)
        Text(tr("Items", "Состав заказа"), color = Mas.colors.text, fontWeight = FontWeight.Bold)
        order.items.forEach { item ->
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(item.title(en), color = Mas.colors.text, fontWeight = FontWeight.SemiBold)
                Text("${formatKg(item.weightKg, en)} × ${item.quantity}", color = Mas.colors.textMuted)
                Text("${formatRub(item.unitPrice)} × ${item.quantity} = ${formatRub(item.unitPrice * item.quantity)}", color = Mas.colors.text)
            }
        }
        PriceBreakdown(order.subtotal, order.deliveryFee, order.discount, order.isDelivery, total = order.total)
        Text(tr("Payment upon receipt", "Оплата при получении"), color = Mas.colors.textMuted)
    }
}

package com.example.mas_cake1.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.mas_cake1.R
import com.example.mas_cake1.data.AppStore
import com.example.mas_cake1.ui.components.*
import com.example.mas_cake1.ui.theme.*

@Composable
fun SuccessScreen(orderId: Long, onBackToHome: () -> Unit) {
    val en = LocalEnglish.current
    val order = AppStore.myOrders.firstOrNull { it.id == orderId }
    LaunchedEffect(orderId) { AppStore.refreshMyOrder(orderId) }
    Column(Modifier.fillMaxSize().systemBarsPadding().verticalScroll(rememberScrollState()).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        LottieOrFallback(R.raw.success_check, Modifier.size(140.dp), loop = false) {
            Icon(Icons.Default.CheckCircle, null, tint = Mas.colors.accent, modifier = Modifier.size(100.dp))
        }
        Text(tr("Thank you for your order!", "Спасибо за заказ!"), fontSize = 26.sp, fontWeight = FontWeight.Bold, color = Mas.colors.text, textAlign = TextAlign.Center)
        Text(tr("Order #$orderId", "Заказ №$orderId"), fontSize = 18.sp, color = Mas.colors.accent)
        Spacer(Modifier.height(16.dp))
        order?.let {
            StatusChip(it.status)
            Spacer(Modifier.height(16.dp))
            PriceBreakdown(it.subtotal, it.deliveryFee, it.discount, it.isDelivery, total = it.total)
            Spacer(Modifier.height(12.dp))
            Text(tr("Status: ${it.status.title(en)}. Updates come from the bakery.", "Статус: ${it.status.title(en)}. Обновления поступают от кондитерской."), color = Mas.colors.textMuted)
        }
        OperationError(AppStore.myOrderState.error)
        TextButton(onClick = { AppStore.refreshMyOrder(orderId) }, enabled = !AppStore.myOrderState.loading) { Text(tr("Refresh status", "Обновить статус")) }
        Spacer(Modifier.height(24.dp))
        PrimaryButton(tr("Back to Home", "На главную"), onClick = onBackToHome)
    }
}

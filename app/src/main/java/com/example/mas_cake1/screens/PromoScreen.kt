package com.example.mas_cake1.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.mas_cake1.data.AppStore
import com.example.mas_cake1.ui.components.*
import com.example.mas_cake1.ui.theme.*

@Composable
fun PromoContent(onOpenCake: (String) -> Unit, onAdded: () -> Unit) {
    val en = LocalEnglish.current
    val settings = AppStore.settings
    val promoCakes = AppStore.cakes.filter { it.hasDiscount(settings) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        if (promoCakes.isEmpty()) {
            item {
                EmptyState(
                    tr("No promotions right now", "Сейчас нет акций"),
                    tr("Check back soon for new offers.", "Загляните позже, мы готовим новые предложения.")
                )
            }
        } else {
            item {
                Text(tr("${settings.discountPercent}% off", "Скидка ${settings.discountPercent}%"), style = BakeryTitle, color = Mas.colors.text)
                Text(
                    tr("Prices include the discount.", "Цены уже указаны со скидкой."),
                    color = Mas.colors.textMuted, fontSize = 14.sp
                )
            }
        }
        items(promoCakes, key = { it.id }) { cake ->
            Card(
                onClick = { onOpenCake(cake.id) },
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = Mas.colors.surface),
                border = BorderStroke(1.dp, Mas.colors.divider),
                shape = RoundedCornerShape(20.dp)
            ) {
                Column(Modifier.padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CakeImage(cake, Modifier.size(92.dp).clip(RoundedCornerShape(14.dp)))
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(cake.name(en), fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Mas.colors.text)
                            Text(priceLabel(cake), color = Mas.colors.textMuted, fontSize = 14.sp, textDecoration = TextDecoration.LineThrough)
                            Text(priceLabel(cake, cake.salePrice(settings)), color = Mas.colors.offer, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                        }
                        FavoriteButton(cake.id, onImage = false)
                    }
                    Spacer(Modifier.height(12.dp))
                    AddCakeButton(cake, 1.0, onAdded = onAdded)
                }
            }
        }
    }
}

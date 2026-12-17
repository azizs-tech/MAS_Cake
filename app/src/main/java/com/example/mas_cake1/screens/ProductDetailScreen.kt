package com.example.mas_cake1.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.mas_cake1.data.*
import com.example.mas_cake1.ui.components.*
import com.example.mas_cake1.ui.theme.*
import kotlinx.coroutines.launch

@Composable
fun ProductDetailScreen(
    cakeId: String,
    onBackClicked: () -> Unit,
    onGoToCart: () -> Unit
) {
    val en = LocalEnglish.current
    val cake = AppStore.cake(cakeId)
    val settings = AppStore.settings
    var weight by rememberSaveable(cakeId) { mutableDoubleStateOf(1.0) }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val addedText = tr("Added to cart", "Добавлено в корзину")
    val cartText = tr("View cart", "К корзине")

    LaunchedEffect(cakeId) { if (cake != null) AppStore.addRecentlyViewed(cakeId) }

    Scaffold(
        topBar = {
            BackTopBar(tr("Cake details", "О торте"), onBackClicked) {
                if (cake != null) FavoriteButton(cake.id, onImage = false)
            }
        },
        bottomBar = {
            if (cake != null) {
                Surface(color = Mas.colors.surface) {
                    Column(Modifier.navigationBarsPadding()) {
                        HorizontalDivider(color = Mas.colors.divider)
                        AddCakeButton(cake, weight, Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                            scope.launch {
                                snackbarHostState.currentSnackbarData?.dismiss()
                                val result = snackbarHostState.showSnackbar(addedText, actionLabel = cartText, duration = SnackbarDuration.Short)
                                if (result == SnackbarResult.ActionPerformed) onGoToCart()
                            }
                        }
                    }
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = Mas.colors.background
    ) { padding ->
        if (cake == null) {
            Box(Modifier.padding(padding).fillMaxSize(), contentAlignment = Alignment.Center) {
                EmptyState(tr("Cake not found", "Торт не найден"), tr("It may have been removed from the menu.", "Возможно, его убрали из меню."))
            }
            return@Scaffold
        }

        Column(Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
            Box {
                CakeImage(cake, Modifier.fillMaxWidth().heightIn(max = 320.dp).aspectRatio(1.28f).clip(RoundedCornerShape(24.dp)))
                FlowRow(
                    Modifier.padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (!cake.canOrder) StockBadge(tr("Out of stock", "Нет в наличии"), Raspberry)
                    else if (cake.isLowStock) StockBadge(tr("Only ${cake.stock} left", "Осталось ${cake.stock}"), Raspberry)
                    if (CakeTag.BESTSELLER in cake.tags) StockBadge(tr("Bestseller", "Хит продаж"), ChocolateBrown)
                }
            }
            Spacer(Modifier.height(18.dp))
            Text(cake.name(en), style = BakeryTitle, color = Mas.colors.text)
            Spacer(Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                itemVerticalAlignment = Alignment.CenterVertically
            ) {
                val price = formatRub(cake.salePrice(settings, weight))
                Text(
                    if (cake.isPerPiece) price + tr(" / pc", " / шт") else price,
                    fontSize = 23.sp, fontWeight = FontWeight.Bold,
                    color = if (cake.hasDiscount(settings)) Mas.colors.offer else Mas.colors.text
                )
                if (cake.hasDiscount(settings)) {
                    Text(formatRub(cake.priceFor(weight)), color = Mas.colors.textMuted, textDecoration = TextDecoration.LineThrough)
                    StockBadge("−${settings.discountPercent}%", Raspberry)
                }
            }

            if (!cake.isPerPiece) {
                Spacer(Modifier.height(20.dp))
                Text(tr("Cake weight", "Вес торта"), fontWeight = FontWeight.Bold, color = Mas.colors.text)
                Spacer(Modifier.height(4.dp))
                WeightSelector(weight) { weight = it }
            }
            Spacer(Modifier.height(20.dp))
            HorizontalDivider(color = Mas.colors.divider)
            Spacer(Modifier.height(16.dp))
            Text(cake.description(en).ifBlank { tr("Description coming soon.", "Описание скоро появится.") },
                fontSize = 16.sp, color = Mas.colors.textMuted, lineHeight = 24.sp)
        }
    }
}

@Composable
internal fun WeightSelector(weight: Double, onSelect: (Double) -> Unit) {
    Row(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        WEIGHT_OPTIONS.forEach { option ->
            val selected = weight == option
            Surface(
                selected = selected,
                onClick = { onSelect(option) },
                shape = RoundedCornerShape(14.dp),
                color = if (selected) Mas.colors.primary else Mas.colors.surface,
                contentColor = if (selected) Mas.colors.onPrimary else Mas.colors.text,
                border = if (selected) null else BorderStroke(1.dp, Mas.colors.divider),
                modifier = Modifier.weight(1f)
            ) {
                Box(Modifier.heightIn(min = 48.dp).padding(vertical = 6.dp), contentAlignment = Alignment.Center) {
                    Text(formatKg(option, LocalEnglish.current), fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center, fontSize = 15.sp)
                }
            }
        }
    }
}

@Composable
internal fun AddCakeButton(cake: Cake, weight: Double, modifier: Modifier = Modifier, onAdded: () -> Unit) {
    val kg = if (cake.isPerPiece) 1.0 else weight
    val price = formatRub(cake.salePrice(AppStore.settings, kg))
    val limitReached = AppStore.cart.filter { it.cakeId == cake.id }.sumOf { it.quantity } >= cake.stock ||
        AppStore.cart.any { it.cakeId == cake.id && it.weightKg == kg && it.quantity >= 100 }
    PrimaryButton(
        text = when {
            !cake.canOrder -> tr("Out of stock", "Нет в наличии")
            limitReached -> tr("Cart limit reached", "Достигнут лимит в корзине")
            else -> tr("Add to cart · $price", "В корзину · $price")
        },
        modifier = modifier,
        enabled = cake.canOrder && !limitReached && !AppStore.checkoutLocked,
        onClick = {
            AppStore.addToCart(cake.id, kg)
            onAdded()
        }
    )
}

package com.example.mas_cake1.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.mas_cake1.R
import com.example.mas_cake1.data.*
import com.example.mas_cake1.ui.components.*
import com.example.mas_cake1.ui.theme.*
import kotlinx.coroutines.delay

@Composable
fun HomeScreen(
    onCategorySelected: (CakeCategory) -> Unit,
    onOpenPromos: () -> Unit,
    onOpenMenu: () -> Unit,
    onOpenCake: (String) -> Unit,
    onSearch: (query: String, filter: String) -> Unit,
    onLanguageToggle: () -> Unit
) {
    val en = LocalEnglish.current
    val settings = AppStore.settings
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var searchFocused by remember { mutableStateOf(false) }
    var showDelivery by rememberSaveable { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    val userName = settings.userName.trim().substringBefore(" ")
    val greeting = if (userName.isBlank()) tr("Good day!", "Добрый день!")
        else tr("Hello, $userName!", "Здравствуйте, $userName!")
    val recentlyViewed = AppStore.recentlyViewed.mapNotNull { AppStore.cake(it) }
    val bestsellers = AppStore.cakes.filter { it.canOrder && CakeTag.BESTSELLER in it.tags }

    fun runSearch(query: String, filter: String = "") {
        AppStore.addRecentSearch(query)
        focusManager.clearFocus()
        onSearch(query.trim(), filter)
    }

    if (showDelivery) DeliveryTermsDialog { showDelivery = false }

    LazyColumn(
        modifier = Modifier.fillMaxSize().imePadding(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("MAS CAKE", color = Mas.colors.offer, letterSpacing = 2.sp, fontSize = 12.sp,
                        lineHeight = 18.sp, fontWeight = FontWeight.Bold)
                    Text(greeting, style = BakeryTitle, color = Mas.colors.text, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                IconButton(onClick = { AppStore.refreshCatalog(); AppStore.refreshSettings() }) {
                    Icon(Icons.Default.Refresh, contentDescription = tr("Refresh", "Обновить"), tint = Mas.colors.text)
                }
                LanguageToggle(onLanguageToggle)
            }
        }
        item {
            CakeSearchField(
                query = searchQuery,
                onQueryChange = { searchQuery = it },
                onSearch = { runSearch(searchQuery) },
                modifier = Modifier.onFocusChanged { searchFocused = it.isFocused }
            )
            if (searchFocused && searchQuery.isEmpty() && AppStore.recentSearches.isNotEmpty()) {
                RecentSearches { searchQuery = it; runSearch(it) }
            }
            Spacer(Modifier.height(4.dp))
            FilterStrip { runSearch(searchQuery, it) }
        }
        item {
            Offers(
                onOpenPromos = onOpenPromos,
                onOpenDelivery = { showDelivery = true },
                onOpenCake = onOpenCake,
                paused = searchFocused || showDelivery
            )
        }
        item {
            SectionTitle(tr("Categories", "Категории")) {
                TextButton(onClick = onOpenMenu) {
                    Text(tr("All cakes", "Все торты"), color = Mas.colors.offer)
                    Spacer(Modifier.width(6.dp))
                    Icon(Icons.AutoMirrored.Filled.ArrowForward, null, Modifier.size(16.dp), tint = Mas.colors.offer)
                }
            }
            CategoryRow(onCategorySelected)
        }
        if (recentlyViewed.isNotEmpty()) {
            item {
                SectionTitle(tr("Recently viewed", "Вы недавно смотрели"), Modifier.padding(vertical = 8.dp))
                CakeStrip(recentlyViewed, onOpenCake)
            }
        }
        if (bestsellers.isNotEmpty()) {
            item {
                SectionTitle(tr("Bestsellers", "Хиты продаж"), Modifier.padding(vertical = 8.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(bestsellers, key = { it.id }) { cake ->
                        CakeGridCard(cake, onClick = { onOpenCake(cake.id) }, modifier = Modifier.width(164.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun RecentSearches(onSelect: (String) -> Unit) {
    Surface(Modifier.fillMaxWidth().padding(top = 6.dp), shape = RoundedCornerShape(16.dp), color = Mas.colors.surface) {
        Column {
            Row(Modifier.padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(tr("Recent searches", "Недавние запросы"), color = Mas.colors.textMuted, fontSize = 13.sp, modifier = Modifier.weight(1f))
                TextButton(onClick = AppStore::clearRecentSearches) {
                    Text(tr("Clear", "Очистить"), color = Mas.colors.offer)
                }
            }
            AppStore.recentSearches.forEach { recent ->
                Row(
                    Modifier.fillMaxWidth().clickable { onSelect(recent) }.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.History, null, tint = Mas.colors.textMuted, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(12.dp))
                    Text(recent, color = Mas.colors.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun CategoryRow(onSelect: (CakeCategory) -> Unit) {
    val en = LocalEnglish.current
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val width = ((maxWidth - 24.dp) / 3).coerceIn(86.dp * LocalDensity.current.fontScale, 240.dp * LocalDensity.current.fontScale)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(CakeCategory.entries) { category ->
                Column(
                    Modifier.width(width).clip(RoundedCornerShape(16.dp)).clickable { onSelect(category) }.padding(bottom = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    AsyncImage(
                        model = CakeCatalog.categoryImage(category),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxWidth().aspectRatio(1.13f).clip(RoundedCornerShape(16.dp))
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(category.title(en), fontWeight = FontWeight.Bold, color = Mas.colors.text,
                        fontSize = if (width < 100.dp) 14.sp else 15.sp, lineHeight = 20.sp)
                    Text(cakeCount(AppStore.cakes.count { it.category == category }, en), color = Mas.colors.textMuted,
                        fontSize = 13.sp, lineHeight = 18.sp)
                }
            }
        }
    }
}

private data class Offer(
    val title: String,
    val subtitle: String,
    val action: String,
    val color: Color,
    val cake: Cake?,
    val onClick: () -> Unit
)

@Composable
private fun Offers(onOpenPromos: () -> Unit, onOpenDelivery: () -> Unit, onOpenCake: (String) -> Unit, paused: Boolean) {
    val settings = AppStore.settings
    val slides = buildList {
        AppStore.cakes.firstOrNull { it.canOrder && it.hasDiscount(settings) }?.let { cake ->
            add(Offer(
                tr("${settings.discountPercent}% off", "Скидка ${settings.discountPercent}%"),
                tr("On selected cakes", "На избранные торты"),
                tr("See offers", "К акциям"), Raspberry, cake, onOpenPromos
            ))
        }
        add(Offer(
            tr("Free delivery", "Бесплатная доставка"),
            if (settings.alwaysFreeDelivery) tr("On every order", "На любой заказ")
            else tr("From ${formatRub(settings.freeDeliveryFrom)}", "От ${formatRub(settings.freeDeliveryFrom)}"),
            tr("Delivery terms", "Условия"), ChocolateBrown, null, onOpenDelivery
        ))
        AppStore.cakes.firstOrNull { it.canOrder && it.isPerPiece }?.let { cake ->
            add(Offer(cake.name(LocalEnglish.current), priceLabel(cake, cake.salePrice(settings)),
                tr("View cake", "Подробнее"), Color(0xFF365548), cake) { onOpenCake(cake.id) })
        }
    }
    val pagerState = rememberPagerState(pageCount = { slides.size })
    val dragging by pagerState.interactionSource.collectIsDraggedAsState()
    val timeout = LocalAccessibilityManager.current?.calculateRecommendedTimeoutMillis(
        6500L, containsText = true, containsControls = true
    ) ?: 6500L
    LaunchedEffect(slides.size, dragging, paused, timeout) {
        if (slides.size > 1 && !dragging && !paused) {
            while (true) {
                delay(timeout)
                if (!pagerState.isScrollInProgress) pagerState.animateScrollToPage((pagerState.currentPage + 1) % slides.size)
            }
        }
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        HorizontalPager(state = pagerState, pageSpacing = 12.dp, modifier = Modifier.fillMaxWidth()) { page ->
            OfferCard(slides[page])
        }
        if (slides.size > 1) {
            Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                repeat(slides.size) { i ->
                    val selected = pagerState.currentPage == i
                    Box(Modifier.height(6.dp).width(if (selected) 20.dp else 6.dp)
                        .background(if (selected) Mas.colors.offer else Mas.colors.divider, CircleShape))
                }
            }
        }
    }
}

@Composable
private fun OfferCard(offer: Offer) {
    BoxWithConstraints(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(offer.color)
            .clickable(onClick = offer.onClick)
    ) {
        val largeText = LocalDensity.current.fontScale > 1.3f || maxWidth < 320.dp
        val plateSize = (maxWidth * if (largeText) 0.32f else 0.42f).coerceAtMost(176.dp)
        CakePlate(Modifier.size(plateSize).align(Alignment.CenterEnd).offset(x = if (largeText) (-3).dp else (-8).dp)) {
            if (offer.cake != null) CakeImage(offer.cake, Modifier.fillMaxSize())
            else AsyncImage(R.drawable.cake_usual1, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        }
        Column(
            Modifier.fillMaxWidth().heightIn(min = maxOf(plateSize + 16.dp, 150.dp))
                .padding(start = 20.dp, top = 18.dp, end = plateSize + 12.dp, bottom = 18.dp),
            verticalArrangement = Arrangement.Center
        ) {
            Text(offer.title, style = BakeryTitle, fontSize = 25.sp, lineHeight = 28.sp,
                color = CreamWhite, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(6.dp))
            Text(offer.subtitle, color = CreamWhite, fontSize = 14.sp, lineHeight = 18.sp)
            Spacer(Modifier.height(16.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(offer.action, color = CreamWhite, fontWeight = FontWeight.Bold, fontSize = 14.sp, lineHeight = 18.sp)
                Spacer(Modifier.width(6.dp))
                Icon(Icons.AutoMirrored.Filled.ArrowForward, null, Modifier.size(18.dp), tint = CreamWhite)
            }
        }
    }
}

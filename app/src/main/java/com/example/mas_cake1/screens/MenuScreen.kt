package com.example.mas_cake1.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.example.mas_cake1.ui.theme.BakeryTitle
import com.example.mas_cake1.ui.components.EmptyState
import com.example.mas_cake1.data.AppStore
import com.example.mas_cake1.data.CakeCategory
import com.example.mas_cake1.ui.components.CakeGridCard
import com.example.mas_cake1.ui.components.masChipColors
import com.example.mas_cake1.ui.theme.LocalEnglish
import com.example.mas_cake1.ui.theme.Mas
import com.example.mas_cake1.ui.theme.tr

/** The "Menu" tab: every cake in a grid, with category chips and sorting. */
@Composable
fun MenuContent(onOpenCake: (String) -> Unit) {
    val en = LocalEnglish.current
    var category by rememberSaveable { mutableStateOf<CakeCategory?>(null) }
    var sort by rememberSaveable { mutableStateOf(SortOrder.DEFAULT) }

    val cakes = sortCakes(AppStore.cakes.filter { category == null || it.category == category }, sort)

    LazyVerticalGrid(
        columns = GridCells.Adaptive(136.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)),
        contentPadding = PaddingValues(16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(tr("Menu", "Меню"), style = BakeryTitle, color = Mas.colors.text, modifier = Modifier.weight(1f))
                SortButton(sort) { sort = it }
            }
        }
        item(span = { GridItemSpan(maxLineSpan) }) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(CakeCategory.entries.size + 1) { index ->
                    val option = CakeCategory.entries.getOrNull(index - 1)
                    val selected = option == category
                    FilterChip(
                        selected = selected,
                        onClick = { category = option },
                        label = { Text(option?.title(en) ?: tr("All", "Все")) },
                        shape = CircleShape,
                        colors = masChipColors(),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true, selected = selected, borderColor = Mas.colors.divider
                        )
                    )
                }
            }
        }
        if (cakes.isEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                EmptyState(
                    tr("No cakes yet", "Тортов пока нет"),
                    tr("Try another category or refresh the menu.", "Выберите другую категорию или обновите меню."),
                    buttonText = tr("Refresh", "Обновить"),
                    onButton = AppStore::refreshCatalog
                )
            }
        }
        items(cakes, key = { it.id }) { cake ->
            CakeGridCard(cake, onClick = { onOpenCake(cake.id) })
        }
    }
}

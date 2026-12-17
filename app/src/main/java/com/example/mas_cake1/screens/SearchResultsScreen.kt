package com.example.mas_cake1.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.example.mas_cake1.data.AppStore
import com.example.mas_cake1.ui.components.BackTopBar
import com.example.mas_cake1.ui.components.CakeRowCard
import com.example.mas_cake1.ui.components.EmptyState
import com.example.mas_cake1.ui.components.masChipColors
import com.example.mas_cake1.ui.components.masTextFieldColors
import com.example.mas_cake1.ui.theme.LocalEnglish
import com.example.mas_cake1.ui.theme.Mas
import com.example.mas_cake1.ui.theme.tr

@Composable
internal fun CakeSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    onSearch: () -> Unit,
    modifier: Modifier = Modifier
) {
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        placeholder = { Text(tr("Search for a cake", "Найти торт"), color = Mas.colors.textMuted) },
        leadingIcon = {
            IconButton(onClick = onSearch) {
                Icon(Icons.Default.Search, contentDescription = tr("Search", "Поиск"), tint = Mas.colors.text)
            }
        },
        trailingIcon = if (query.isEmpty()) null else ({
            IconButton(onClick = { onQueryChange("") }) {
                Icon(Icons.Default.Close, contentDescription = tr("Clear", "Очистить"), tint = Mas.colors.textMuted)
            }
        }),
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { onSearch() }),
        shape = RoundedCornerShape(18.dp),
        colors = masTextFieldColors(),
        modifier = modifier.fillMaxWidth()
    )
}

@Composable
internal fun FilterStrip(selected: List<String> = emptyList(), onToggle: (String) -> Unit) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(SearchFilters.all) { key ->
            val active = key in selected
            FilterChip(
                selected = active,
                onClick = { onToggle(key) },
                label = {
                    Text(when (key) {
                        SearchFilters.UNDER_2000 -> tr("Under 2k ₽", "До 2 000 ₽")
                        SearchFilters.CHOCOLATE -> tr("Chocolate", "Шоколад")
                        SearchFilters.FRUIT -> tr("Fruit", "Фрукты")
                        else -> tr("Bestsellers", "Хиты")
                    })
                },
                leadingIcon = if (active) ({ Icon(Icons.Default.Check, null, Modifier.size(16.dp)) }) else null,
                shape = CircleShape,
                colors = masChipColors(),
                border = FilterChipDefaults.filterChipBorder(
                    enabled = true, selected = active, borderColor = Mas.colors.divider
                )
            )
        }
    }
}

@Composable
fun SearchResultsScreen(
    initialQuery: String,
    initialFilter: String,
    onBackClicked: () -> Unit,
    onCakeSelected: (String) -> Unit
) {
    var query by rememberSaveable { mutableStateOf(initialQuery) }
    var filters by rememberSaveable { mutableStateOf(SearchFilters.all.filter { it == initialFilter }) }
    val focusManager = LocalFocusManager.current
    val listState = rememberLazyListState()
    val cakes = AppStore.cakes.toList()
    val settings = AppStore.settings
    val results = remember(cakes, query, filters, settings) { searchCakes(cakes, query, filters, settings) }

    fun submit() {
        AppStore.addRecentSearch(query)
        focusManager.clearFocus()
    }

    fun reset() {
        filters = emptyList()
        query = ""
        focusManager.clearFocus()
        listState.requestScrollToItem(0)
    }

    Scaffold(
        topBar = { BackTopBar(tr("Search", "Поиск"), onBackClicked) },
        containerColor = Mas.colors.background
    ) { padding ->
        Column(Modifier.padding(padding).consumeWindowInsets(padding).imePadding().fillMaxSize().padding(horizontal = 16.dp)) {
            CakeSearchField(
                query = query,
                onQueryChange = { query = it; listState.requestScrollToItem(0) },
                onSearch = ::submit
            )
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(top = 4.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    FilterStrip(filters) { key ->
                        filters = if (key in filters) filters - key else filters + key
                        focusManager.clearFocus()
                        listState.requestScrollToItem(0)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text(
                            cakeCount(results.size, LocalEnglish.current),
                            fontWeight = FontWeight.Bold,
                            color = Mas.colors.text,
                            modifier = Modifier.weight(1f)
                        )
                        if (filters.isNotEmpty() || query.isNotBlank()) {
                            TextButton(onClick = ::reset) { Text(tr("Reset all", "Сбросить всё"), color = Mas.colors.offer) }
                        }
                    }
                }
                if (results.isEmpty()) {
                    item {
                        EmptyState(
                            tr("No cakes found", "Ничего не найдено"),
                            tr("Try another name or remove a filter.", "Измените название или снимите фильтр.")
                        )
                    }
                }
                items(results, key = { it.id }) { cake ->
                    CakeRowCard(cake, onClick = { submit(); onCakeSelected(cake.id) })
                }
            }
        }
    }
}

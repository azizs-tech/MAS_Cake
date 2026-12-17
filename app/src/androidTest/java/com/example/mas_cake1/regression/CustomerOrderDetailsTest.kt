package com.example.mas_cake1.regression

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.example.mas_cake1.data.Order
import com.example.mas_cake1.data.OrderItem
import com.example.mas_cake1.data.OrderStatus
import com.example.mas_cake1.ui.screens.CustomerOrderCard
import com.example.mas_cake1.ui.screens.CustomerOrderDetails
import com.example.mas_cake1.ui.theme.LocalEnglish
import com.example.mas_cake1.ui.theme.MAS_CAKE1Theme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class CustomerOrderDetailsTest {
    @get:Rule val compose = createComposeRule()
    private val order = Order(71, "QA Buyer", "+79991234567", true, "QA Address 7", "2026-12-05T14:30:00+03:00",
        "No nuts, please", listOf(OrderItem("deleted-cake", "Snapshot cake", 1.5, 2, 1500, "Торт из снимка")),
        3000, 300, 450, 2850, OrderStatus.NEW, 1796266800000)

    @Test fun historyCardOpensExactOrder() {
        var selected = 0L
        compose.setContent { MAS_CAKE1Theme { CompositionLocalProvider(LocalEnglish provides true) {
            CustomerOrderCard(order) { selected = order.id }
        } } }
        compose.onNodeWithText("Order #71").performClick()
        assertEquals(71L, selected)
    }

    @Test fun detailsUseSnapshotAndExposeFulfilmentAndServerAmounts() {
        compose.setContent { MAS_CAKE1Theme { CompositionLocalProvider(LocalEnglish provides true) {
            CustomerOrderDetails(order, onRefresh = {})
        } } }
        for (text in listOf("QA Buyer", "+79991234567", "Courier delivery", "QA Address 7", "No nuts, please", "Snapshot cake")) {
            compose.onNodeWithText(text).performScrollTo().assertIsDisplayed()
        }
        compose.onNodeWithText("05.12.2026 14:30").performScrollTo().assertIsDisplayed()
        // The old order has no recorded sale unit. Its weight is not evidence that it sold by kg.
        compose.onNodeWithText("× 2").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("2 850 ₽").performScrollTo().assertIsDisplayed()
    }

    @Test fun refreshDisplaysUpdatedStatus() {
        val current = mutableStateOf(order)
        compose.setContent { MAS_CAKE1Theme { CompositionLocalProvider(LocalEnglish provides false) {
            CustomerOrderDetails(current.value, onRefresh = { current.value = order.copy(status = OrderStatus.PREPARING) })
        } } }
        compose.onNodeWithText("Обновить статус").performClick()
        compose.onNodeWithText("Готовится").assertIsDisplayed()
    }
}

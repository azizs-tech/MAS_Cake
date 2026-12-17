package com.example.mas_cake1

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.mas_cake1.ui.screens.CheckoutScreen
import com.example.mas_cake1.ui.theme.LocalEnglish
import com.example.mas_cake1.ui.theme.MAS_CAKE1Theme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class StateRestorationTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun currentRouteAndBackStackSurviveSavedInstanceStateRestore() {
        val restoration = StateRestorationTester(compose)
        restoration.setContent { MasCakeApp() }
        compose.onNodeWithText("Get started").performClick()
        compose.onNodeWithText("Welcome to MAS Cake!").assertIsDisplayed()

        restoration.emulateSavedInstanceStateRestore()

        compose.onNodeWithText("Welcome to MAS Cake!").assertIsDisplayed()
        compose.onNodeWithContentDescription("Back").performClick()
        compose.onNodeWithText("Get started").assertIsDisplayed()
    }

    @Test
    fun checkoutDraftSurvivesSavedInstanceStateRestoreWithoutSubmitting() {
        val restoration = StateRestorationTester(compose)
        restoration.setContent {
            MAS_CAKE1Theme {
                CompositionLocalProvider(LocalEnglish provides true) {
                    CheckoutScreen(onBackClicked = {}, onOrderPlaced = { error("Restoration must never submit an order") })
                }
            }
        }
        replace("Your name", "Draft Customer")
        replace("Phone number", "+79991234567")
        replace("Delivery address", "Draft Street 42")
        replace("Date and time", "2026-12-05 14:00")
        replace("Special requests (optional)", "No nuts, please")
        compose.onNodeWithText("Pickup from bakery").performScrollTo().performClick()

        restoration.emulateSavedInstanceStateRestore()

        compose.onNodeWithText("Pickup from bakery").performScrollTo()
        compose.onNode(hasText("Your name") and hasSetTextAction()).assertTextContains("Draft Customer")
        compose.onNode(hasText("Phone number") and hasSetTextAction()).assertTextContains("+79991234567")
        compose.onNode(hasText("Date and time") and hasSetTextAction()).assertTextContains("2026-12-05 14:00")
        compose.onNode(hasText("Special requests (optional)") and hasSetTextAction()).assertTextContains("No nuts, please")
        compose.onNodeWithText("Delivery address").assertDoesNotExist()
        compose.onNodeWithText("Courier delivery").performScrollTo().performClick()
        compose.onNode(hasText("Delivery address") and hasSetTextAction()).assertTextContains("Draft Street 42")
    }

    @Test
    fun checkoutOffersPickerAndExplainsInvalidDatesBeforeSubmission() {
        compose.setContent {
            MAS_CAKE1Theme {
                CompositionLocalProvider(LocalEnglish provides true) {
                    CheckoutScreen(onBackClicked = {}, onOrderPlaced = { error("No order expected") })
                }
            }
        }
        compose.onNodeWithText("Review order").performScrollTo().assertIsDisplayed()
        compose.onNodeWithContentDescription("Select date and time").assertExists()
        replace("Date and time", "31.02.2030 14:00")
        compose.onNodeWithText("Use DD.MM.YYYY HH:MM or select a date on the calendar.").assertExists()
        replace("Date and time", "01.01.2000 14:00")
        compose.onNodeWithText("Select a time in the future.").assertExists()
    }

    private fun replace(label: String, value: String) {
        compose.onNode(hasText(label) and hasSetTextAction()).performScrollTo().performTextReplacement(value)
    }
}

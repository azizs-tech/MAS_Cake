package com.example.mas_cake1.regression

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.mas_cake1.data.AppStore
import com.example.mas_cake1.data.Cake
import com.example.mas_cake1.data.CakeCategory
import com.example.mas_cake1.data.CakeTag
import com.example.mas_cake1.ui.screens.SearchResultsScreen
import com.example.mas_cake1.ui.theme.LocalEnglish
import com.example.mas_cake1.ui.theme.MAS_CAKE1Theme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CatalogSearchTest {
    @get:Rule val compose = createComposeRule()

    @Test fun liveSearchAndFiltersSurviveRestoreAndResetTogether() {
        val original = AppStore.cakes.toList()
        val restoration = StateRestorationTester(compose)
        try {
            compose.runOnIdle {
                AppStore.cakes.clear()
                AppStore.cakes.add(Cake("a", "Honey", "Медовик", CakeCategory.BIRTHDAY, 3000))
                AppStore.cakes.add(Cake("b", "Black Forest", "Чёрный лес", CakeCategory.USUAL, 1800,
                    tags = setOf(CakeTag.CHOCOLATE)))
            }
            restoration.setContent {
                MAS_CAKE1Theme(darkTheme = true) {
                    CompositionLocalProvider(LocalEnglish provides false) {
                        SearchResultsScreen("", "", {}, {})
                    }
                }
            }
            compose.onNodeWithText("2 торта").assertExists()
            compose.onNode(hasSetTextAction()).performTextReplacement("черный")
            compose.onNodeWithText("Медовик").assertDoesNotExist()
            compose.onNodeWithText("Чёрный лес").assertExists()
            compose.onNodeWithText("Фрукты").performClick()
            compose.onNodeWithText("Ничего не найдено").assertExists()

            restoration.emulateSavedInstanceStateRestore()

            compose.onNode(hasSetTextAction()).assertTextContains("черный")
            compose.onNodeWithText("0 тортов").assertExists()
            compose.onNodeWithText("Сбросить всё").performClick()
            compose.onNodeWithText("2 торта").assertExists()
            compose.onNodeWithText("Медовик").assertExists()
            compose.onNodeWithText("Чёрный лес").assertExists()
        } finally {
            compose.runOnIdle { AppStore.cakes.clear(); AppStore.cakes.addAll(original) }
        }
    }
}

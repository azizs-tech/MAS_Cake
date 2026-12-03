package com.example.mas_cake1

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.FontScale
import androidx.compose.ui.test.ForcedSize
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.then
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.mas_cake1.ui.screens.SplashScreen
import com.example.mas_cake1.ui.theme.LocalEnglish
import com.example.mas_cake1.ui.theme.MAS_CAKE1Theme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SplashRegressionTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun startCanBeReachedInLandscape() = checkStart(DpSize(800.dp, 360.dp), 1f)

    @Test
    fun startCanBeReachedInPortraitWithDoubleFontScale() = checkStart(DpSize(360.dp, 800.dp), 2f)

    private fun checkStart(size: DpSize, fontScale: Float) {
        var started = false
        compose.setContent {
            DeviceConfigurationOverride(
                DeviceConfigurationOverride.ForcedSize(size) then DeviceConfigurationOverride.FontScale(fontScale)
            ) {
                MAS_CAKE1Theme {
                    CompositionLocalProvider(LocalEnglish provides true) {
                        SplashScreen(onStartClicked = { started = true }, onLanguageToggle = {})
                    }
                }
            }
        }
        compose.onNodeWithText("Get started").performScrollTo().assertIsDisplayed().performClick()
        compose.runOnIdle { assertTrue("The start action must be reachable", started) }
    }
}

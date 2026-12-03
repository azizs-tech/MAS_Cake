package com.example.mas_cake1.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.mas_cake1.R
import com.example.mas_cake1.ui.components.LanguageToggle
import com.example.mas_cake1.ui.components.LottieOrFallback
import com.example.mas_cake1.ui.components.PrimaryButton
import com.example.mas_cake1.ui.theme.Mas
import com.example.mas_cake1.ui.theme.tr

@Composable
fun SplashScreen(onStartClicked: () -> Unit, onLanguageToggle: () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize().systemBarsPadding()) {
        val illustrationSize = (maxHeight * 0.25f).coerceIn(80.dp, 200.dp)
        Column(
            modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                .heightIn(min = maxHeight).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                LanguageToggle(onLanguageToggle)
            }

            Column(Modifier.fillMaxWidth().padding(vertical = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                // Animated cake (Lottie). Falls back to an emoji if the animation can't load.
                LottieOrFallback(R.raw.splash_cake, Modifier.size(illustrationSize)) {
                    Text("🎂", fontSize = (illustrationSize.value * 0.48f).sp)
                }

                Text(
                    text = "MAS CAKE",
                    fontSize = 44.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = Mas.colors.text,
                    letterSpacing = 4.sp,
                    textAlign = TextAlign.Center
                )

                Spacer(Modifier.height(24.dp))

                Text(
                    text = tr("Sweet moments start here", "Сладкие моменты начинаются здесь"),
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold,
                    color = Mas.colors.text,
                    textAlign = TextAlign.Center
                )

                Spacer(Modifier.height(12.dp))

                Text(
                    text = tr("Handmade cakes and desserts delivered across the city.", "Торты и десерты ручной работы с доставкой по городу."),
                    fontSize = 16.sp,
                    color = Mas.colors.accent,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
            }

            PrimaryButton(tr("Get started", "Начать"), onClick = onStartClicked, height = 60.dp)
        }
    }
}

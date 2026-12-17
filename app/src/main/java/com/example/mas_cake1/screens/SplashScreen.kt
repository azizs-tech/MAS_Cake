package com.example.mas_cake1.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.mas_cake1.R
import com.example.mas_cake1.ui.components.CakePlate
import com.example.mas_cake1.ui.components.LanguageToggle
import com.example.mas_cake1.ui.components.LottieOrFallback
import com.example.mas_cake1.ui.components.PrimaryButton
import com.example.mas_cake1.ui.theme.BakeryTitle
import com.example.mas_cake1.ui.theme.Mas
import com.example.mas_cake1.ui.theme.tr

@Composable
fun SplashScreen(onStartClicked: () -> Unit, onLanguageToggle: () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize().systemBarsPadding()) {
        val illustrationSize = minOf(maxWidth * 0.78f, (maxHeight * 0.4f).coerceIn(100.dp, 330.dp))
        Column(
            modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                .heightIn(min = maxHeight).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                LottieOrFallback(R.raw.splash_cake, Modifier.size(44.dp)) {}
                Spacer(Modifier.width(6.dp))
                Text("MAS CAKE", color = Mas.colors.text, fontSize = 17.sp, letterSpacing = 2.sp,
                    fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f))
                LanguageToggle(onLanguageToggle)
            }
            Column(Modifier.fillMaxWidth().padding(vertical = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                CakePlate(
                    Modifier.size(illustrationSize).background(Mas.colors.offer.copy(alpha = 0.12f), CircleShape).padding(12.dp)
                ) {
                    AsyncImage(R.drawable.cake_usual1, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                }
                Spacer(Modifier.height(28.dp))
                Text(
                    text = tr("Sweet moments start here", "Сладкие моменты начинаются здесь"),
                    style = BakeryTitle, fontSize = 30.sp, lineHeight = 36.sp,
                    color = Mas.colors.text, textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    text = tr("Handmade cakes and desserts delivered across the city.", "Торты и десерты ручной работы с доставкой по городу."),
                    fontSize = 16.sp, color = Mas.colors.textMuted, textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 12.dp)
                )
            }
            PrimaryButton(tr("Get started", "Начать"), onClick = onStartClicked, height = 60.dp)
        }
    }
}

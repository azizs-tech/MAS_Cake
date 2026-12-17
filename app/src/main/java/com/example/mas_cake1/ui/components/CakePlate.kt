package com.example.mas_cake1.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import com.example.mas_cake1.ui.theme.CreamWhite
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** A paper doily around the bakery photo. The rim scales with the plate. */
@Composable
fun CakePlate(modifier: Modifier, content: @Composable BoxScope.() -> Unit) {
    Box(
        modifier.drawBehind {
            val radius = size.minDimension / 2
            val rim = radius * 0.10f
            drawCircle(CreamWhite, radius - rim)
            repeat(32) { i ->
                val angle = 2 * PI * i / 32
                val direction = Offset(cos(angle).toFloat(), sin(angle).toFloat())
                drawCircle(CreamWhite, rim, center + direction * (radius - rim))
            }
        },
        contentAlignment = Alignment.Center
    ) {
        Box(Modifier.fillMaxSize(0.87f).clip(CircleShape), content = content)
    }
}

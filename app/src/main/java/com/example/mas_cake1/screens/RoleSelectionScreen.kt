package com.example.mas_cake1.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.outlined.Cake
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.mas_cake1.ui.components.BackTopBar
import com.example.mas_cake1.ui.components.LanguageToggle
import com.example.mas_cake1.ui.theme.BakeryTitle
import com.example.mas_cake1.ui.theme.Mas
import com.example.mas_cake1.ui.theme.tr

@Composable
fun RoleSelectionScreen(
    onCustomerSelected: () -> Unit,
    onAdminSelected: () -> Unit,
    onBackClicked: () -> Unit,
    onLanguageToggle: () -> Unit
) {
    Scaffold(
        topBar = { BackTopBar("", onBackClicked) { LanguageToggle(onLanguageToggle) } },
        containerColor = Mas.colors.background
    ) { paddingValues ->
        Column(
            modifier = Modifier.fillMaxSize().padding(paddingValues).verticalScroll(rememberScrollState()).padding(24.dp),
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = tr("Welcome to MAS Cake!", "Добро пожаловать в MAS Cake!"),
                style = BakeryTitle, fontSize = 32.sp, lineHeight = 38.sp, color = Mas.colors.text
            )
            Spacer(Modifier.height(32.dp))
            RoleButton(
                Icons.Outlined.Cake, tr("Order a cake", "Выбрать торт"),
                tr("Menu, offers and orders", "Меню, акции и заказы"), true, onCustomerSelected
            )
            Spacer(Modifier.height(14.dp))
            RoleButton(
                Icons.Outlined.Storefront, tr("Bakery team", "Для кондитерской"),
                tr("Admin panel", "Панель администратора"), false, onAdminSelected
            )
        }
    }
}

@Composable
private fun RoleButton(icon: ImageVector, title: String, subtitle: String, primary: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = if (primary) Mas.colors.primary else Mas.colors.surface,
        contentColor = if (primary) Mas.colors.onPrimary else Mas.colors.text,
        border = if (primary) null else BorderStroke(1.dp, Mas.colors.divider)
    ) {
        Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Icon(icon, null, modifier = Modifier.size(28.dp))
            Column(Modifier.weight(1f)) {
                Text(title, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Text(subtitle, fontSize = 14.sp, color = LocalContentColor.current.copy(alpha = 0.8f))
            }
            Icon(Icons.AutoMirrored.Filled.ArrowForward, null, Modifier.size(20.dp))
        }
    }
}

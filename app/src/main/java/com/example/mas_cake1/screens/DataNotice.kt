package com.example.mas_cake1.ui.screens

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import com.example.mas_cake1.ui.theme.Mas
import com.example.mas_cake1.ui.theme.tr

@Composable
internal fun DataNotice() {
    var open by remember { mutableStateOf(false) }
    val title = tr("How we use your data", "Как используются ваши данные")
    TextButton(onClick = { open = true }) { Text(title, color = Mas.colors.text) }
    if (open) AlertDialog(
        onDismissRequest = { open = false },
        title = { Text(title) },
        text = { Text(tr(
            "MAS Cake sends your name, phone number, email and password over HTTPS to create your account. The bakery uses your contact details, order history, collection time, notes and delivery address to fulfil orders. You can browse the menu without registering.\n\nThe cart, favourites and recent searches stay on this device. Signing out clears your session but does not delete your account or orders.",
            "Для регистрации MAS Cake передаёт имя, телефон, электронную почту и пароль по HTTPS. Кондитерская использует контакты, историю заказов, время получения, пожелания и адрес доставки для выполнения заказов. Смотреть каталог можно без регистрации.\n\nКорзина, избранное и недавние поиски остаются на устройстве. При выходе из приложения через кнопку «Выйти из профиля» сеанс завершается. Аккаунт и заказы сохраняются."
        )) },
        confirmButton = { TextButton(onClick = { open = false }) { Text(tr("Close", "Закрыть")) } },
        containerColor = Mas.colors.surface
    )
}

package com.example.mas_cake1.ui.screens

import android.annotation.SuppressLint
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.res.Configuration
import android.view.ContextThemeWrapper
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.mas_cake1.R
import com.example.mas_cake1.data.*
import com.example.mas_cake1.data.remote.CheckoutReview
import com.example.mas_cake1.data.remote.toModel
import com.example.mas_cake1.ui.components.PriceBreakdown
import com.example.mas_cake1.ui.theme.LocalEnglish
import com.example.mas_cake1.ui.theme.Mas
import com.example.mas_cake1.ui.theme.tr
import java.util.Calendar
import java.util.Date
import java.util.Locale

// Only system picker strings are localized here. Android supplies them independently of app bundles.
@SuppressLint("AppBundleLocaleChanges")
@Composable
internal fun PickupDateTimePicker(
    current: Date?,
    settings: AppSettings,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val language = if (LocalEnglish.current) Locale.US else Locale.forLanguageTag("ru-RU")
    val theme = if (Mas.colors.isDark) R.style.MasPickerDark else R.style.MasPickerLight
    DisposableEffect(context, language, theme) {
        val localized = ContextThemeWrapper(context, theme).apply {
            applyOverrideConfiguration(Configuration().apply { setLocale(language) })
        }
        val calendar = if (current != null && current.after(Date())) CheckoutTime.calendar(current)
            else CheckoutTime.suggestedTime(settings)
        var timeDialog: TimePickerDialog? = null
        val dateDialog = DatePickerDialog(localized, theme, { _, year, month, day ->
            calendar.set(year, month, day)
            timeDialog = TimePickerDialog(localized, theme, { _, hour, minute ->
                calendar.set(Calendar.HOUR_OF_DAY, hour)
                calendar.set(Calendar.MINUTE, minute)
                onSelect(CheckoutTime.display(calendar.time))
            }, calendar.get(Calendar.HOUR_OF_DAY), calendar.get(Calendar.MINUTE), true).apply {
                setOnCancelListener { onDismiss() }
                show()
            }
        }, calendar.get(Calendar.YEAR), calendar.get(Calendar.MONTH), calendar.get(Calendar.DAY_OF_MONTH))
        // The native picker initializes its header with the device locale.
        dateDialog.datePicker.dispatchConfigurationChanged(localized.resources.configuration)
        // The native calendar interprets minDate in the device's timezone.
        val today = CheckoutTime.calendar(Date())
        dateDialog.datePicker.minDate = Calendar.getInstance().apply {
            clear()
            set(today.get(Calendar.YEAR), today.get(Calendar.MONTH), today.get(Calendar.DAY_OF_MONTH))
        }.timeInMillis
        dateDialog.setOnCancelListener { onDismiss() }
        dateDialog.show()
        onDispose {
            dateDialog.dismiss()
            timeDialog?.dismiss()
        }
    }
}

@Composable
internal fun OrderReviewDialog(review: CheckoutReview, onEdit: () -> Unit, onConfirm: () -> Unit) {
    val en = LocalEnglish.current
    val input = review.request
    val quote = review.quote
    AlertDialog(
        onDismissRequest = onEdit,
        containerColor = Mas.colors.background,
        title = { Text(tr("Review your order", "Проверьте заказ"), fontWeight = FontWeight.Bold) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(input.customerName + " · " + input.phone, color = Mas.colors.text)
                Text(if (input.isDelivery) input.address else tr("Pickup from bakery", "Самовывоз из кондитерской"))
                Text(CheckoutTime.display(input.dateTime) + tr(" MSK", " МСК"), fontWeight = FontWeight.SemiBold)
                if (input.specialRequest.isNotBlank()) Text(input.specialRequest)
                HorizontalDivider(color = Mas.colors.divider)
                quote.items.forEach { snapshot ->
                    val item = snapshot.toModel()
                    Column {
                        Text(item.title(en), color = Mas.colors.text, fontWeight = FontWeight.Bold)
                        Text("${item.quantityLabel(en)} · ${formatRub(item.unitPrice * item.quantity)}")
                    }
                }
                PriceBreakdown(quote.subtotal, quote.deliveryFee, quote.discount, input.isDelivery, total = quote.total)
                Text(tr("Payment upon receipt", "Оплата при получении"))
            }
        },
        confirmButton = {
            Button(onClick = onConfirm) { Text(tr("Place order", "Оформить заказ")) }
        },
        dismissButton = { TextButton(onClick = onEdit) { Text(tr("Edit", "Изменить")) } }
    )
}

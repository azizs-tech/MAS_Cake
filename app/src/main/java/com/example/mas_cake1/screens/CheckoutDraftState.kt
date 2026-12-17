package com.example.mas_cake1.ui.screens

import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.listSaver

/** SavedState complements the persistent account draft; the journal remains authoritative for submission attempts. */
internal class CheckoutDraftState(
    isDelivery: Boolean,
    name: String,
    phone: String,
    address: String,
    date: String,
    request: String
) {
    val isDelivery = mutableStateOf(isDelivery)
    val name = mutableStateOf(name)
    val phone = mutableStateOf(phone)
    val address = mutableStateOf(address)
    val date = mutableStateOf(date)
    val request = mutableStateOf(request)

    companion object {
        fun saver(ownerId: String?, server: String, pendingKey: String?) = listSaver<CheckoutDraftState, Any>(
            save = { draft ->
                listOf(server, ownerId.orEmpty(), pendingKey.orEmpty(), draft.isDelivery.value,
                    draft.name.value, draft.phone.value, draft.address.value, draft.date.value, draft.request.value)
            },
            restore = { values ->
                if (values.size != 9 || values[0] != server || values[1] != ownerId.orEmpty() ||
                    values[2] != pendingKey.orEmpty() || values[3] !is Boolean || values.drop(4).any { it !is String }) null
                else CheckoutDraftState(values[3] as Boolean, values[4] as String, values[5] as String,
                    values[6] as String, values[7] as String, values[8] as String)
            }
        )
    }
}

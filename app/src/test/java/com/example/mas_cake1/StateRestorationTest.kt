package com.example.mas_cake1

import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.SaverScope
import com.example.mas_cake1.ui.screens.CheckoutDraftState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class StateRestorationTest {
    private val saveScope = SaverScope { it is String || it is Boolean }

    @Test
    fun navigatorSavesMutatedStackAndBothRouteArguments() {
        val nav = Navigator(Screen("splash"))
        val saver = Navigator.saver({ "customer-a" }, "https://bakery.example/")
        nav.go("role")
        nav.go("product", "cake-1")
        nav.back()
        nav.go("search", "шоколад", "wedding")

        val restored = requireNotNull(saver.restore(snapshot(saver, nav)))

        assertEquals(listOf(Screen("splash"), Screen("role"), Screen("search", "шоколад", "wedding")), restored.stack.toList())
        assertEquals(Screen("search", "шоколад", "wedding"), restored.current)
        restored.back()
        assertEquals(Screen("role"), restored.current)
    }

    @Test
    fun navigatorSavesResetHistoryInsteadOfOriginalStack() {
        val nav = Navigator(Screen("splash"))
        val saver = Navigator.saver({ "customer-a" }, "https://bakery.example/")
        nav.go("role")
        nav.go("checkout")
        nav.reset("customer")
        nav.go("success", "1043")

        val restored = requireNotNull(saver.restore(snapshot(saver, nav)))

        assertEquals(listOf(Screen("customer"), Screen("success", "1043")), restored.stack.toList())
    }

    @Test
    fun navigationHistoryCannotRestoreForAnotherAccountOrServer() {
        val saver = Navigator.saver({ "customer-a" }, "https://bakery.example/")
        val value = snapshot(saver, Navigator(Screen("myOrder", "1043")))

        assertNull(Navigator.saver({ "customer-b" }, "https://bakery.example/").restore(value))
        assertNull(Navigator.saver({ "customer-a" }, "https://other.example/").restore(value))
    }

    @Test
    fun checkoutSaverCapturesEveryCurrentDraftValue() {
        val draft = CheckoutDraftState(true, "Initial", "", "", "", "")
        val saver = CheckoutDraftState.saver("customer-a", "https://bakery.example/", null)
        draft.isDelivery.value = false
        draft.name.value = "Draft Customer"
        draft.phone.value = "+79991234567"
        draft.address.value = "Draft Street 42"
        draft.date.value = "2026-12-05 14:00"
        draft.request.value = "No nuts, please"

        val restored = requireNotNull(saver.restore(snapshot(saver, draft)))

        assertFalse(restored.isDelivery.value)
        assertEquals("Draft Customer", restored.name.value)
        assertEquals("+79991234567", restored.phone.value)
        assertEquals("Draft Street 42", restored.address.value)
        assertEquals("2026-12-05 14:00", restored.date.value)
        assertEquals("No nuts, please", restored.request.value)
    }

    @Test
    fun checkoutDraftCannotRestoreForAnotherAccountOrServer() {
        val draft = CheckoutDraftState(true, "Customer A", "", "Private address", "", "")
        val saver = CheckoutDraftState.saver("customer-a", "https://bakery.example/", null)
        val value = snapshot(saver, draft)

        assertNull(CheckoutDraftState.saver("customer-b", "https://bakery.example/", null).restore(value))
        assertNull(CheckoutDraftState.saver(null, "https://bakery.example/", null).restore(value))
        assertNull(CheckoutDraftState.saver("customer-a", "https://other.example/", null).restore(value))
    }

    @Test
    fun journalAttemptSupersedesAnOlderUnsentDraft() {
        val draft = CheckoutDraftState(true, "Unsent", "", "Old address", "", "")
        val saver = CheckoutDraftState.saver("customer-a", "https://bakery.example/", null)
        val value = snapshot(saver, draft)

        assertNull(CheckoutDraftState.saver("customer-a", "https://bakery.example/", "journal-key").restore(value))
        val journalSaver = CheckoutDraftState.saver("customer-a", "https://bakery.example/", "journal-key")
        assertNotNull(journalSaver.restore(snapshot(journalSaver, draft)))
    }

    private fun <T> snapshot(saver: Saver<T, Any>, value: T): Any =
        with(saver) { requireNotNull(saveScope.save(value)) }
}

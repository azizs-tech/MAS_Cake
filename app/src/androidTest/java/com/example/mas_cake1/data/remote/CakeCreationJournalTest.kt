package com.example.mas_cake1.data.remote

import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.util.UUID

class CakeCreationJournalTest {
    @Test fun restartedJournalReplaysExactBytesAndKeepsAccountsAndServersIsolated() {
        val root = File(InstrumentationRegistry.getInstrumentation().targetContext.cacheDir, "journal-test-${UUID.randomUUID()}").apply { mkdirs() }
        try {
            val server = "https://bakery.example/"
            val body = "{\"nameRu\":\"Торт \\\"Крем\\\"\", \"imageUrl\":\"/uploads/already-uploaded.jpg\"}\n"
            val attempt = PendingCakeCreation("owner-a", server, "key-123", body)
            CakeCreationJournal(root, server).write(attempt)
            val restored = CakeCreationJournal(root, server)
            assertEquals(attempt, restored.read("owner-a"))
            assertArrayEquals(body.toByteArray(Charsets.UTF_8), restored.read("owner-a")!!.body.toByteArray(Charsets.UTF_8))
            assertNull(restored.read("owner-b"))
            assertNull(CakeCreationJournal(root, "https://another.example/").read("owner-a"))
            restored.clear("owner-b")
            assertEquals(attempt, restored.read("owner-a"))
            restored.clear("owner-a")
            assertNull(restored.read("owner-a"))
        } finally { root.deleteRecursively() }
    }
}

package com.example.mas_cake1.data.remote

import android.util.AtomicFile
import com.google.gson.Gson
import com.google.gson.annotations.SerializedName
import java.io.File
import java.io.FileNotFoundException
import java.security.MessageDigest

/** Exact POST bytes are immutable from the moment the attempt is flushed to disk. */
data class PendingCakeCreation(
    @SerializedName("userId") val userId: String,
    @SerializedName("server") val server: String,
    @SerializedName("key") val key: String,
    @SerializedName("body") val body: String
)

class CakeCreationJournal(private val directory: File, private val server: String) {
    private val gson = Gson()
    private fun file(userId: String): AtomicFile {
        val digest = MessageDigest.getInstance("SHA-256").digest((server + "\u0000" + userId).toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        return AtomicFile(File(directory, "cake_creation_$digest.json"))
    }

    fun read(userId: String): PendingCakeCreation? = try {
        gson.fromJson(String(file(userId).readFully(), Charsets.UTF_8), PendingCakeCreation::class.java).also {
            check(it.userId == userId && it.server == server && it.key.isNotBlank() && it.body.isNotBlank())
        }
    } catch (_: FileNotFoundException) { null
    } catch (_: Exception) {
        // A damaged journal must never silently turn an uncertain POST into a new submission.
        throw DisplayException(UiError("The saved product submission cannot be read. Check the catalog before creating another product.",
            "Не удалось прочитать сохранённую отправку товара. Проверьте каталог перед созданием нового товара."))
    }

    fun write(value: PendingCakeCreation) {
        require(value.server == server && value.userId.isNotBlank() && value.key.isNotBlank() && value.body.isNotBlank())
        val target = file(value.userId)
        val output = target.startWrite()
        try {
            output.write(gson.toJson(value).toByteArray(Charsets.UTF_8))
            target.finishWrite(output)
        } catch (error: Exception) {
            target.failWrite(output)
            throw error
        }
    }

    fun clear(userId: String) = file(userId).delete()
}

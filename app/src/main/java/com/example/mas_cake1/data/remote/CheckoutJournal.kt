package com.example.mas_cake1.data.remote

import android.content.Context
import android.util.AtomicFile
import com.example.mas_cake1.BuildConfig
import com.google.gson.Gson
import com.google.gson.annotations.SerializedName
import java.io.File
import java.security.MessageDigest

data class PendingCheckout(
    @SerializedName("userId") val userId: String,
    @SerializedName("server") val server: String,
    @SerializedName("key") val key: String,
    @SerializedName("request") val request: CheckoutRequest,
    @SerializedName("uncertain") val uncertain: Boolean,
    @SerializedName("cartRevision") val cartRevision: Long = 0
)

/** Written before POST. A crash or lost response must not generate another order key. */
class CheckoutJournal(context: Context) {
    private val directory = context.applicationContext.noBackupFilesDir
    private val gson = Gson()
    private fun file(userId: String): AtomicFile {
        val digest = MessageDigest.getInstance("SHA-256").digest((BuildConfig.BASE_URL + userId).toByteArray())
            .joinToString("") { "%02x".format(it) }
        return AtomicFile(File(directory, "checkout_$digest.json"))
    }

    fun read(userId: String): PendingCheckout? = try {
        gson.fromJson(String(file(userId).readFully(), Charsets.UTF_8), PendingCheckout::class.java)
            .takeIf { it.userId == userId && it.server == BuildConfig.BASE_URL && it.key.isNotBlank() && it.request.items.isNotEmpty() }
    } catch (_: Exception) { null }

    fun write(value: PendingCheckout) {
        val file = file(value.userId)
        val output = file.startWrite()
        try {
            output.write(gson.toJson(value).toByteArray(Charsets.UTF_8))
            file.finishWrite(output)
        } catch (error: Exception) {
            file.failWrite(output)
            throw error
        }
    }

    fun clear(userId: String) = file(userId).delete()
}

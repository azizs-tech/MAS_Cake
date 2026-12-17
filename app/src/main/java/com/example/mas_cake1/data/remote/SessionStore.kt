package com.example.mas_cake1.data.remote

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import com.example.mas_cake1.BuildConfig
import com.google.gson.Gson
import com.google.gson.annotations.SerializedName
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

data class SessionUser(
    @SerializedName("id") val id: String,
    @SerializedName("name") val name: String,
    @SerializedName("email") val email: String,
    @SerializedName("phone") val phone: String,
    @SerializedName("role") val role: String
)

class Session(
    @SerializedName("accessToken") val accessToken: String,
    @SerializedName("user") val user: SessionUser,
    @SerializedName("server") val server: String
) {
    override fun toString() = "Session(userId=${user.id})"
}

/** No passwords, plaintext tokens, or backup-restorable credentials are written to disk. */
class SessionStore(context: Context) {
    private val file = AtomicFile(File(context.noBackupFilesDir, "api_session.bin"))
    private val gson = Gson()
    private val mutableSession = MutableStateFlow(read())
    val session = mutableSession.asStateFlow()

    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
            init(KeyGenParameterSpec.Builder(KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build())
        }.generateKey()
    }

    private fun read(): Session? = try {
        val bytes = file.readFully()
        require(bytes.size <= 64 * 1024)
        val input = DataInputStream(ByteArrayInputStream(bytes))
        val ivLength = input.readInt()
        require(ivLength == 12)
        val iv = ByteArray(ivLength).also { input.readFully(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, iv)) }
        gson.fromJson(String(cipher.doFinal(input.readBytes()), Charsets.UTF_8), Session::class.java)
            .takeIf { it.server == BuildConfig.BASE_URL && it.accessToken.isNotBlank() && it.user.id.isNotBlank() }
    } catch (_: Exception) {
        file.delete()
        null
    }

    @Synchronized
    fun save(value: Session) {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key()) }
        val encrypted = cipher.doFinal(gson.toJson(value).toByteArray(Charsets.UTF_8))
        val bytes = ByteArrayOutputStream().apply {
            DataOutputStream(this).use { it.writeInt(cipher.iv.size); it.write(cipher.iv); it.write(encrypted) }
        }.toByteArray()
        val stream = file.startWrite()
        try {
            stream.write(bytes)
            file.finishWrite(stream)
        } catch (error: Exception) {
            file.failWrite(stream)
            throw error
        }
        mutableSession.value = value
    }

    @Synchronized
    fun updateUserIfToken(token: String, user: SessionUser) {
        val current = mutableSession.value ?: return
        if (current.accessToken == token) save(Session(token, user, current.server))
    }

    @Synchronized
    fun clearIfToken(token: String?) {
        if (token != null && token != mutableSession.value?.accessToken) return
        file.delete()
        mutableSession.value = null
    }

    companion object { private const val KEY_ALIAS = "mascake.api.session.v1" }
}

internal fun sessionExpiryMillis(token: String): Long? = runCatching {
    val payload = token.split('.').takeIf { it.size == 3 }?.get(1) ?: return null
    val decoded = android.util.Base64.decode(payload, android.util.Base64.URL_SAFE)
    val seconds = org.json.JSONObject(String(decoded, Charsets.UTF_8)).getLong("exp")
    seconds.takeIf { it in 1..Long.MAX_VALUE / 1000 }?.times(1000)
}.getOrNull()

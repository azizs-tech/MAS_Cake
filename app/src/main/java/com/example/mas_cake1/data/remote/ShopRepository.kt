package com.example.mas_cake1.data.remote

import android.content.Context
import android.net.Uri
import com.example.mas_cake1.data.Cake
import com.example.mas_cake1.data.OrderStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.asRequestBody
import java.io.File
import okhttp3.RequestBody.Companion.toRequestBody

class ShopRepository(private val api: ShopApi, context: Context) {
    private val resolver = context.applicationContext.contentResolver
    private val cacheDirectory = context.applicationContext.cacheDir
    private suspend fun <T> allPages(fetch: suspend (Int, Int) -> List<T>): List<T> {
        val result = mutableListOf<T>()
        var offset = 0
        while (true) {
            val page = fetch(PAGE_SIZE, offset)
            result.addAll(page)
            if (page.size < PAGE_SIZE) return result
            offset += page.size
            require(offset <= 10_000_000)
        }
    }

    suspend fun cakes() = allPages(api::cakes).map { it.toModel() }.distinctBy { it.id }
    suspend fun settings() = api.settings()
    suspend fun myOrders() = allPages(api::myOrders).map { it.toModel() }.distinctBy { it.id }
    suspend fun myOrder(id: Long) = api.myOrder(id).toModel()
    suspend fun adminCakes() = allPages(api::adminCakes).map { it.toModel() }.distinctBy { it.id }
    suspend fun adminOrder(id: Long) = api.adminOrder(id).toModel().also { require(it.id == id) }
    suspend fun adminOrders() = allPages(api::adminOrders).map { it.toModel() }.distinctBy { it.id }
    suspend fun customers() = allPages(api::customers).map { it.toModel() }
    suspend fun analytics() = api.analytics().toModel()
    suspend fun quote(request: CheckoutRequest) = CheckoutReview(request, api.quote(request))
    suspend fun checkout(key: String, request: CheckoutRequest) = api.checkout(key, request).toModel()
    suspend fun changeStatus(id: Long, status: OrderStatus) = api.changeStatus(id, StatusRequest(status.name)).toModel()
    suspend fun saveSettings(request: SettingsDto) = api.saveSettings(request)
    suspend fun deleteCake(id: String) = api.deleteCake(id)
    suspend fun patchCake(id: String, request: CakePatchRequest) = api.patchCake(id, request).toModel()
    suspend fun updateCake(cake: Cake) = api.updateCake(cake.id, cake.toRequest()).toModel()

    suspend fun createCake(attempt: PendingCakeCreation) = api.createCake(
        attempt.key, attempt.body.toRequestBody("application/json; charset=utf-8".toMediaType())
    ).toModel()

    suspend fun uploadImage(uri: Uri): String = withContext(Dispatchers.IO) {
        val mime = resolver.getType(uri)
        if (mime !in setOf("image/jpeg", "image/png")) throw DisplayException(UiError("Select a JPEG or PNG image.", "Выберите изображение JPEG или PNG."))
        val file = File.createTempFile("cake_upload_", if (mime == "image/png") ".png" else ".jpg", cacheDirectory)
        try {
            val source = resolver.openInputStream(uri) ?: throw DisplayException(UiError("Cannot read this image. Select it again.", "Не удалось прочитать фото. Выберите его повторно."))
            source.use { input -> file.outputStream().use { output ->
                val buffer = ByteArray(8192)
                var total = 0L
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    total += count
                    if (total > 5L * 1024 * 1024) throw DisplayException(UiError("Choose an image up to 5 MiB.", "Выберите фото до 5 МиБ."))
                    output.write(buffer, 0, count)
                }
            } }
            val part = MultipartBody.Part.createFormData("file", file.name, file.asRequestBody(requireNotNull(mime).toMediaType()))
            val url = api.uploadImage(part).imageUrl
            require(url.startsWith("/uploads/"))
            url
        } finally { file.delete() }
    }

    companion object { private const val PAGE_SIZE = 500 }
}

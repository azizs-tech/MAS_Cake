package com.example.mas_cake1

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import com.example.mas_cake1.data.remote.bakeryHttp
import java.security.MessageDigest

class MasCakeApplication : Application(), ImageLoaderFactory {
    private val http by lazy { bakeryHttp().build() }
    private var adminLoader: ImageLoader? = null

    override fun newImageLoader() = loader("catalog_images", 150)

    private fun loader(directory: String, sizeMiB: Long) = ImageLoader.Builder(this)
        .diskCache {
            DiskCache.Builder()
                .directory(cacheDir.resolve(directory))
                .maxSizeBytes(sizeMiB * 1024 * 1024)
                .build()
        }
        .respectCacheHeaders(false)
        .crossfade(false)
        .okHttpClient { http }
        .build()

    private fun privateDirectory(owner: String): String {
        val hash = MessageDigest.getInstance("SHA-256").digest((BuildConfig.BASE_URL + owner).toByteArray())
        return "admin_images/" + hash.joinToString("") { "%02x".format(it) }
    }

    // Only images absent from the public menu use this account's private cache.
    fun adminImages(owner: String): ImageLoader =
        adminLoader ?: loader(privateDirectory(owner), 64).also { adminLoader = it }

    fun detachAdminImages(): ImageLoader? = adminLoader.also { adminLoader = null }

    @OptIn(coil.annotation.ExperimentalCoilApi::class)
    fun clearAdminImages(owner: String, loader: ImageLoader?) {
        loader?.shutdown()
        loader?.diskCache?.clear()
        cacheDir.resolve(privateDirectory(owner)).deleteRecursively()
    }
}

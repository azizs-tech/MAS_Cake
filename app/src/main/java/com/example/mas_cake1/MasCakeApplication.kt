package com.example.mas_cake1

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import com.example.mas_cake1.data.remote.bakeryHttp

class MasCakeApplication : Application(), ImageLoaderFactory {
    override fun newImageLoader() = ImageLoader.Builder(this)
        .okHttpClient { bakeryHttp().build() }
        .build()
}

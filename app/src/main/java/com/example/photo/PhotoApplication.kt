package com.example.photo

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.VideoFrameDecoder

class PhotoApplication : Application(), ImageLoaderFactory {
    // ให้ Coil ดึงภาพ thumbnail จากวิดีโอได้
    override fun newImageLoader(): ImageLoader =
        ImageLoader.Builder(this)
            .components { add(VideoFrameDecoder.Factory()) }
            .crossfade(true)
            .build()
}

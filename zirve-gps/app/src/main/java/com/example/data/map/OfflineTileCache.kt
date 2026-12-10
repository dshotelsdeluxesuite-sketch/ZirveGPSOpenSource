package com.example.data.map

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

class OfflineTileCache(context: Context) {
    private val cacheDir = File(context.applicationContext.cacheDir, "zirve_offline_tiles").apply {
        if (!exists()) mkdirs()
    }

    private val memoryCache = object : LruCache<String, Bitmap>(64) {}
    private val inFlight = ConcurrentHashMap.newKeySet<String>()

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.SECONDS)
        .build()

    private val _tileVersion = MutableStateFlow(0L)
    val tileVersion: StateFlow<Long> = _tileVersion.asStateFlow()

    fun getCachedTile(
        zoom: Int,
        tileX: Int,
        tileY: Int,
        allowNetworkDownload: Boolean,
        scope: CoroutineScope
    ): Bitmap? {
        val maxIndex = 1 shl zoom
        if (tileY < 0 || tileY >= maxIndex) return null
        val wrappedX = ((tileX % maxIndex) + maxIndex) % maxIndex
        val key = "${zoom}_${wrappedX}_${tileY}"

        memoryCache.get(key)?.let { return it }

        val file = File(cacheDir, "$key.png")
        if (file.exists() && file.length() > 100L) {
            val bmp = BitmapFactory.decodeFile(file.absolutePath)
            if (bmp != null) {
                memoryCache.put(key, bmp)
                return bmp
            }
        }

        if (allowNetworkDownload && inFlight.add(key)) {
            scope.launch(Dispatchers.IO) {
                try {
                    val url = "https://tile.openstreetmap.org/$zoom/$wrappedX/$tileY.png"
                    val request = Request.Builder()
                        .url(url)
                        .header("User-Agent", "ZirveGPS/1.0 (Android Offline Topo Tracker)")
                        .build()
                    httpClient.newCall(request).execute().use { response ->
                        if (response.isSuccessful) {
                            val bytes = response.body?.bytes()
                            if (bytes != null && bytes.size > 100) {
                                file.writeBytes(bytes)
                                val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                                if (bmp != null) {
                                    memoryCache.put(key, bmp)
                                    _tileVersion.value = _tileVersion.value + 1L
                                }
                            }
                        }
                    }
                } catch (_: Exception) {
                    // Completely fine offline — tactical vector map renders underneath
                } finally {
                    inFlight.remove(key)
                }
            }
        }
        return null
    }
}

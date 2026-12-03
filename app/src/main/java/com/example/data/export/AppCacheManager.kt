package com.example.data.export

import android.content.Context
import coil.Coil
import coil.annotation.ExperimentalCoilApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

/**
 * Inspects and clears non-critical app caches (Coil image cache & temporary app cache files)
 * without touching authentication state or pending Firestore offline writes.
 */
object AppCacheManager {

    suspend fun computeCacheSizeBytes(context: Context): Long = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        var total = 0L
        total += directorySizeBytes(appContext.cacheDir)
        appContext.externalCacheDir?.let { total += directorySizeBytes(it) }
        total
    }

    @OptIn(ExperimentalCoilApi::class)
    suspend fun clearAppCache(context: Context): Long = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        val beforeBytes = computeCacheSizeBytes(appContext)

        runCatching {
            val imageLoader = Coil.imageLoader(appContext)
            imageLoader.memoryCache?.clear()
            imageLoader.diskCache?.clear()
        }

        clearDirectoryChildren(appContext.cacheDir)
        appContext.externalCacheDir?.let(::clearDirectoryChildren)

        val afterBytes = computeCacheSizeBytes(appContext)
        (beforeBytes - afterBytes).coerceAtLeast(0L)
    }

    fun formatBytes(bytes: Long): String {
        if (bytes < 1024L) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024.0) return String.format(Locale.getDefault(), "%.1f KB", kb)
        val mb = kb / 1024.0
        return String.format(Locale.getDefault(), "%.1f MB", mb)
    }

    private fun directorySizeBytes(dir: File?): Long {
        if (dir == null || !dir.exists()) return 0L
        var total = 0L
        val children = dir.listFiles() ?: return 0L
        for (child in children) {
            total += if (child.isDirectory) directorySizeBytes(child) else child.length()
        }
        return total
    }

    private fun clearDirectoryChildren(dir: File?) {
        if (dir == null || !dir.exists()) return
        val children = dir.listFiles() ?: return
        for (child in children) {
            runCatching { child.deleteRecursively() }
        }
    }
}

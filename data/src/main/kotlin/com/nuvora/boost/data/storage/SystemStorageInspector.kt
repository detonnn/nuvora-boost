package com.nuvora.boost.data.storage

import android.content.Context
import android.os.Environment
import android.os.StatFs
import android.os.storage.StorageManager
import com.nuvora.boost.core.util.DispatcherProvider
import com.nuvora.boost.domain.model.StorageVolumeInfo
import com.nuvora.boost.domain.model.SystemStorageOverview
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Read-only system storage inspector using supported Android APIs (StatFs + StorageManager).
 * Never attempts to modify protected partitions or read private app directories.
 */
class SystemStorageInspector(
    private val appContext: Context,
    private val dispatchers: DispatcherProvider
) {
    suspend fun inspect(): SystemStorageOverview = withContext(dispatchers.io) {
        val dataStat = runCatching { StatFs(Environment.getDataDirectory().absolutePath) }.getOrNull()
        val totalBytes = dataStat?.totalBytes?.coerceAtLeast(0L) ?: 0L
        val availableBytes = dataStat?.availableBytes?.coerceAtLeast(0L) ?: 0L
        val usedBytes = (totalBytes - availableBytes).coerceAtLeast(0L)

        val ownCacheBytes = computeDirSize(appContext.cacheDir) +
            (appContext.externalCacheDir?.let(::computeDirSize) ?: 0L)

        val volumes = mutableListOf<StorageVolumeInfo>()
        runCatching {
            val sm = appContext.getSystemService(Context.STORAGE_SERVICE) as? StorageManager
            sm?.storageVolumes?.forEach { vol ->
                val desc = runCatching { vol.getDescription(appContext) }.getOrDefault("Storage Volume")
                val volStat = if (vol.isPrimary) dataStat else null
                volumes += StorageVolumeInfo(
                    description = desc,
                    state = vol.state ?: "unknown",
                    isPrimary = vol.isPrimary,
                    isRemovable = vol.isRemovable,
                    totalBytes = volStat?.totalBytes?.coerceAtLeast(0L),
                    availableBytes = volStat?.availableBytes?.coerceAtLeast(0L)
                )
            }
        }

        if (volumes.isEmpty() && totalBytes > 0L) {
            volumes += StorageVolumeInfo(
                description = "Internal Shared Storage",
                state = Environment.getExternalStorageState(),
                isPrimary = true,
                isRemovable = false,
                totalBytes = totalBytes,
                availableBytes = availableBytes
            )
        }

        SystemStorageOverview(
            totalBytes = totalBytes,
            usedBytes = usedBytes,
            availableBytes = availableBytes,
            ownCacheBytes = ownCacheBytes,
            volumes = volumes
        )
    }

    private fun computeDirSize(file: File): Long {
        if (!file.exists()) return 0L
        if (file.isFile) return file.length()
        var total = 0L
        file.listFiles()?.forEach { total += computeDirSize(it) }
        return total
    }
}

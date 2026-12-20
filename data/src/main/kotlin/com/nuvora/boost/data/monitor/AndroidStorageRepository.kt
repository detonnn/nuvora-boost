package com.nuvora.boost.data.monitor

import android.os.Environment
import android.os.StatFs
import com.nuvora.boost.core.util.DispatcherProvider
import com.nuvora.boost.domain.model.StorageSnapshot
import com.nuvora.boost.domain.repository.StorageRepository
import kotlinx.coroutines.withContext

class AndroidStorageRepository(
    private val dispatchers: DispatcherProvider
) : StorageRepository {

    override suspend fun read(): StorageSnapshot = withContext(dispatchers.io) {
        val now = System.currentTimeMillis()
        runCatching {
            val stat = StatFs(Environment.getDataDirectory().absolutePath)
            StorageSnapshot(
                totalBytes = stat.totalBytes.coerceAtLeast(0L),
                availableBytes = stat.availableBytes.coerceAtLeast(0L),
                timestampMillis = now
            )
        }.getOrElse { StorageSnapshot(0L, 0L, now) }
    }
}

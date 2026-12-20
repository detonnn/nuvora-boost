package com.nuvora.boost.data.monitor

import android.app.ActivityManager
import android.content.ComponentCallbacks2
import android.content.Context
import android.content.res.Configuration
import com.nuvora.boost.core.util.DispatcherProvider
import com.nuvora.boost.domain.model.RamSnapshot
import com.nuvora.boost.domain.repository.MemoryRepository
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.io.File

class AndroidMemoryRepository(
    private val appContext: Context,
    private val dispatchers: DispatcherProvider
) : MemoryRepository {

    override suspend fun read(): RamSnapshot = withContext(dispatchers.io) { readBlocking() }

    private fun readBlocking(): RamSnapshot {
        val now = System.currentTimeMillis()
        val am = appContext.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            ?: return readProcMemInfo(now)
        return runCatching {
            val info = ActivityManager.MemoryInfo()
            am.getMemoryInfo(info)
            RamSnapshot(
                totalBytes = info.totalMem.coerceAtLeast(0L),
                availableBytes = info.availMem.coerceAtLeast(0L),
                thresholdBytes = info.threshold.coerceAtLeast(0L),
                isLowMemory = info.lowMemory,
                timestampMillis = now
            )
        }.getOrElse { readProcMemInfo(now) }
    }

    override fun observeLive(intervalMillis: Long): Flow<RamSnapshot> = flow {
        val safeInterval = intervalMillis.coerceAtLeast(1_500L)
        while (currentCoroutineContext().isActive) {
            emit(readBlocking())
            delay(safeInterval)
        }
    }.flowOn(dispatchers.io)

    override fun observePressureEvents(): Flow<Unit> = callbackFlow {
        val callbacks = object : ComponentCallbacks2 {
            override fun onTrimMemory(level: Int) {
                trySend(Unit)
            }

            override fun onConfigurationChanged(newConfig: Configuration) = Unit

            @Deprecated("Deprecated in Java")
            override fun onLowMemory() {
                trySend(Unit)
            }
        }
        appContext.registerComponentCallbacks(callbacks)
        awaitClose { runCatching { appContext.unregisterComponentCallbacks(callbacks) } }
    }.conflate()

    private fun readProcMemInfo(now: Long): RamSnapshot = runCatching {
        var totalKb = 0L
        var availKb = 0L
        File("/proc/meminfo").useLines { lines ->
            lines.forEach { line ->
                when {
                    line.startsWith("MemTotal:") -> totalKb = line.filter { it.isDigit() }.toLongOrNull() ?: 0L
                    line.startsWith("MemAvailable:") -> availKb = line.filter { it.isDigit() }.toLongOrNull() ?: 0L
                }
            }
        }
        val total = totalKb * 1024L
        val avail = availKb * 1024L
        val threshold = (total * 0.10).toLong()
        RamSnapshot(total, avail, threshold, avail < threshold, now)
    }.getOrElse { RamSnapshot(0L, 0L, 0L, false, now) }
}

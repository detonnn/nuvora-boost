package com.nuvora.boost.data.monitor

import android.content.Context
import com.nuvora.boost.core.ui.components.AppIconCache
import com.nuvora.boost.core.util.DispatcherProvider
import com.nuvora.boost.domain.analyzer.DeviceHealthAnalyzer
import com.nuvora.boost.domain.model.BatteryThermalSnapshot
import com.nuvora.boost.domain.model.DeviceHardwareInfo
import com.nuvora.boost.domain.model.PerformanceProfile
import com.nuvora.boost.domain.model.RamSnapshot
import com.nuvora.boost.domain.model.SafeOptimizationResult
import com.nuvora.boost.domain.model.StorageSnapshot
import com.nuvora.boost.domain.model.SystemSnapshot
import com.nuvora.boost.domain.repository.BatteryRepository
import com.nuvora.boost.domain.repository.DeviceMonitorRepository
import com.nuvora.boost.domain.repository.DeviceRepository
import com.nuvora.boost.domain.repository.MemoryRepository
import com.nuvora.boost.domain.repository.StorageRepository
import com.nuvora.boost.domain.repository.ThermalRepository
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Facade combining the five single-purpose repositories.
 *
 * Live flows are EVENT-DRIVEN (battery broadcast, thermal listener, memory-pressure callbacks) plus
 * one initial sample. `intervalMillis` is only a minimum gap between emissions (throttle), not a poll
 * timer. Nothing runs when no screen is collecting.
 */
class AndroidDeviceMonitorRepository(
    private val appContext: Context,
    private val memoryRepository: MemoryRepository,
    private val storageRepository: StorageRepository,
    private val batteryRepository: BatteryRepository,
    private val thermalRepository: ThermalRepository,
    private val deviceRepository: DeviceRepository,
    private val analyzer: DeviceHealthAnalyzer,
    private val dispatchers: DispatcherProvider
) : DeviceMonitorRepository {

    @Volatile
    private var cachedSnapshot: SystemSnapshot? = null

    @Volatile
    private var cachedSnapshotProfile: PerformanceProfile? = null

    override fun getHardwareInfo(): DeviceHardwareInfo = deviceRepository.getHardwareInfo()

    override suspend fun captureRamSnapshot(): RamSnapshot = memoryRepository.read()

    override suspend fun captureStorageSnapshot(): StorageSnapshot = storageRepository.read()

    override suspend fun captureBatteryThermalSnapshot(): BatteryThermalSnapshot {
        val battery = batteryRepository.read()
        val thermal = thermalRepository.read(battery.temperatureCelsius)
        return BatteryThermalSnapshot(
            levelPercent = battery.levelPercent,
            chargingState = battery.chargingState,
            temperatureCelsius = battery.temperatureCelsius,
            voltageMillivolts = battery.voltageMillivolts,
            batteryHealth = battery.health,
            thermalCondition = thermal.condition,
            isThermalApiSupported = thermal.isApiSupported,
            isPowerSaveMode = battery.isPowerSaveMode,
            timestampMillis = battery.timestampMillis
        )
    }

    override suspend fun captureSystemSnapshot(profile: PerformanceProfile): SystemSnapshot {
        val policy = profile.policy
        val now = System.currentTimeMillis()
        val existing = cachedSnapshot
        if (policy.useCachedReadings &&
            existing != null &&
            cachedSnapshotProfile == profile &&
            (now - existing.healthReport.analyzedAtMillis) < policy.snapshotCacheTtlMillis
        ) {
            return existing
        }
        return captureFreshSystemSnapshot(profile)
    }

    private suspend fun captureFreshSystemSnapshot(profile: PerformanceProfile): SystemSnapshot {
        val ram = captureRamSnapshot()
        val storage = captureStorageSnapshot()
        val batteryThermal = captureBatteryThermalSnapshot()
        val report = analyzer.analyze(
            ram = ram,
            storage = storage,
            batteryThermal = batteryThermal,
            profile = profile,
            analyzedAtMillis = System.currentTimeMillis()
        )
        return SystemSnapshot(getHardwareInfo(), ram, storage, batteryThermal, report).also {
            cachedSnapshot = it
            cachedSnapshotProfile = profile
        }
    }

    override fun observeLiveSystemSnapshot(
        intervalMillis: Long,
        profile: PerformanceProfile
    ): Flow<SystemSnapshot> = flow {
        val policy = profile.policy
        val minGap = maxOf(intervalMillis, policy.minRefreshGapMillis).coerceAtLeast(2_000L)
        var first = true
        changeTriggers().collect {
            val snap = if (first) {
                first = false
                captureSystemSnapshot(profile)
            } else {
                captureFreshSystemSnapshot(profile)
            }
            emit(snap)
            delay(minGap) // throttle bursts; conflate() keeps only the newest pending trigger
        }
    }.flowOn(dispatchers.io)

    override fun observeLiveRam(intervalMillis: Long): Flow<RamSnapshot> =
        memoryRepository.observeLive(intervalMillis)

    override fun observeLiveBatteryThermal(intervalMillis: Long): Flow<BatteryThermalSnapshot> = flow {
        val minGap = intervalMillis.coerceAtLeast(2_500L)
        merge(
            batteryRepository.observeChanges().map { },
            thermalRepository.observeChanges()
        ).onStart { emit(Unit) }.conflate().collect {
            emit(captureBatteryThermalSnapshot())
            delay(minGap)
        }
    }.flowOn(dispatchers.io)

    private fun changeTriggers(): Flow<Unit> = merge(
        batteryRepository.observeChanges().map { },
        thermalRepository.observeChanges(),
        memoryRepository.observePressureEvents()
    ).onStart { emit(Unit) }.conflate()

    /**
     * Honest optimization: trims only Nuvora Boost's own cache and icon LRU, then re-reads real
     * system values. It never kills other apps and never invents "freed RAM".
     */
    override suspend fun runSafeOptimization(profile: PerformanceProfile): SafeOptimizationResult =
        withContext(dispatchers.io) {
            val ramBefore = captureRamSnapshot()
            val storageBefore = captureStorageSnapshot()

            val trimmed = trimOwnAppCache()
            AppIconCache.clear()

            val ramAfter = captureRamSnapshot()
            val storageAfter = captureStorageSnapshot()
            val battery = captureBatteryThermalSnapshot()
            val now = System.currentTimeMillis()
            val report = analyzer.analyze(ramAfter, storageAfter, battery, profile, analyzedAtMillis = now)

            SafeOptimizationResult(
                reportAfter = report,
                ownCacheTrimmedBytes = trimmed,
                availableRamBeforeBytes = ramBefore.availableBytes,
                availableRamAfterBytes = ramAfter.availableBytes,
                availableStorageBeforeBytes = storageBefore.availableBytes,
                availableStorageAfterBytes = storageAfter.availableBytes,
                prioritizedActions = report.recommendations,
                timestampMillis = now
            )
        }

    private fun trimOwnAppCache(): Long {
        var deleted = 0L
        listOfNotNull(appContext.cacheDir, appContext.externalCacheDir).forEach { root ->
            runCatching { root.listFiles()?.forEach { deleted += deleteCounting(it) } }
        }
        return deleted
    }

    private fun deleteCounting(target: File): Long {
        var total = 0L
        if (target.isDirectory) target.listFiles()?.forEach { total += deleteCounting(it) }
        val len = if (target.isFile) target.length() else 0L
        if (runCatching { target.delete() }.getOrDefault(false)) total += len
        return total
    }
}

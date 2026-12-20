package com.nuvora.boost.domain.repository

import com.nuvora.boost.domain.model.BatteryReading
import com.nuvora.boost.domain.model.DeviceHardwareInfo
import com.nuvora.boost.domain.model.RamSnapshot
import com.nuvora.boost.domain.model.StorageSnapshot
import com.nuvora.boost.domain.model.ThermalReading
import kotlinx.coroutines.flow.Flow

/** System memory via ActivityManager.MemoryInfo. Never throws; falls back to /proc/meminfo. */
interface MemoryRepository {
    /** One-shot sample. */
    suspend fun read(): RamSnapshot

    /** Opt-in periodic sampling. Collect only while the user explicitly enabled live mode. */
    fun observeLive(intervalMillis: Long): Flow<RamSnapshot>

    /** Emits when Android signals memory pressure for this process (onTrimMemory/onLowMemory). */
    fun observePressureEvents(): Flow<Unit>
}

/** Internal storage capacity via StatFs. */
interface StorageRepository {
    suspend fun read(): StorageSnapshot
}

/** Battery via BatteryManager and ACTION_BATTERY_CHANGED. */
interface BatteryRepository {
    suspend fun read(): BatteryReading

    /** Event-driven: emits only when Android broadcasts a battery change. No timer. */
    fun observeChanges(): Flow<BatteryReading>
}

/** Thermal status via PowerManager (API 29+), with battery-temperature fallback. */
interface ThermalRepository {
    suspend fun read(batteryTempCelsius: Float): ThermalReading

    /** Event-driven: emits when the system thermal status changes. Completes immediately if unsupported. */
    fun observeChanges(): Flow<Unit>
}

/** Static hardware identity (model, Android version, SoC). */
interface DeviceRepository {
    fun getHardwareInfo(): DeviceHardwareInfo
}

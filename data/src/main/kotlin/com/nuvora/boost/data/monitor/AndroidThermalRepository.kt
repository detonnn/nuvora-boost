package com.nuvora.boost.data.monitor

import android.content.Context
import android.os.PowerManager
import com.nuvora.boost.core.util.DispatcherProvider
import com.nuvora.boost.domain.analyzer.ThermalClassifier
import com.nuvora.boost.domain.model.ThermalReading
import com.nuvora.boost.domain.repository.ThermalRepository
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.withContext

class AndroidThermalRepository(
    private val appContext: Context,
    private val dispatchers: DispatcherProvider
) : ThermalRepository {

    private val powerManager: PowerManager?
        get() = appContext.getSystemService(Context.POWER_SERVICE) as? PowerManager

    override suspend fun read(batteryTempCelsius: Float): ThermalReading = withContext(dispatchers.io) {
        val pm = powerManager
        if (pm == null) {
            ThermalReading(ThermalClassifier.fromTemperature(batteryTempCelsius), isApiSupported = false)
        } else {
            runCatching {
                // PowerManager.currentThermalStatus exists from API 29 (our minSdk).
                ThermalReading(
                    ThermalClassifier.fromSystemStatus(pm.currentThermalStatus, batteryTempCelsius),
                    isApiSupported = true
                )
            }.getOrElse {
                ThermalReading(ThermalClassifier.fromTemperature(batteryTempCelsius), isApiSupported = false)
            }
        }
    }

    override fun observeChanges(): Flow<Unit> = callbackFlow {
        val pm = powerManager
        val listener = PowerManager.OnThermalStatusChangedListener { trySend(Unit) }
        val registered = pm != null && runCatching {
            pm.addThermalStatusListener({ it.run() }, listener)
        }.isSuccess
        if (!registered) close() // unsupported: complete without emitting
        awaitClose {
            if (registered) runCatching { pm?.removeThermalStatusListener(listener) }
        }
    }.conflate()
}

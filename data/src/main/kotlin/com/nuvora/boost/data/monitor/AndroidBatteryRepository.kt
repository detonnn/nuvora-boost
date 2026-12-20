package com.nuvora.boost.data.monitor

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.PowerManager
import androidx.core.content.ContextCompat
import com.nuvora.boost.core.util.DispatcherProvider
import com.nuvora.boost.domain.model.BatteryHealthStatus
import com.nuvora.boost.domain.model.BatteryReading
import com.nuvora.boost.domain.model.ChargingState
import com.nuvora.boost.domain.repository.BatteryRepository
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.withContext

class AndroidBatteryRepository(
    private val appContext: Context,
    private val dispatchers: DispatcherProvider
) : BatteryRepository {

    private val filter = IntentFilter(Intent.ACTION_BATTERY_CHANGED)

    override suspend fun read(): BatteryReading = withContext(dispatchers.io) {
        // Sticky broadcast: passing a null receiver just returns the last value, registers nothing.
        val intent = runCatching { appContext.registerReceiver(null, filter) }.getOrNull()
        parse(intent)
    }

    override fun observeChanges(): Flow<BatteryReading> = callbackFlow {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                trySend(parse(intent))
            }
        }
        // Registered only while collected; the sticky value is delivered on registration.
        runCatching {
            ContextCompat.registerReceiver(
                appContext, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED
            )
        }
        awaitClose { runCatching { appContext.unregisterReceiver(receiver) } }
    }.conflate()

    private fun parse(intent: Intent?): BatteryReading {
        val now = System.currentTimeMillis()
        val bm = appContext.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
        val pm = appContext.getSystemService(Context.POWER_SERVICE) as? PowerManager

        val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        val percent = if (level >= 0 && scale > 0) {
            ((level * 100f) / scale).toInt().coerceIn(0, 100)
        } else {
            runCatching { bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) }
                .getOrNull()?.coerceIn(0, 100) ?: 0
        }

        val tempTenths = intent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0
        val tempC = if (tempTenths > 0) tempTenths / 10.0f else 0f

        val rawVoltage = intent?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, -1) ?: -1
        val voltageMv = when {
            rawVoltage <= 0 -> null
            rawVoltage < 20 -> rawVoltage * 1000 // some kernels report volts
            else -> rawVoltage
        }

        val status = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, BatteryManager.BATTERY_STATUS_UNKNOWN)
            ?: BatteryManager.BATTERY_STATUS_UNKNOWN
        val plugged = intent?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0
        val charging = when (status) {
            BatteryManager.BATTERY_STATUS_FULL -> ChargingState.FULL
            BatteryManager.BATTERY_STATUS_CHARGING -> when (plugged) {
                BatteryManager.BATTERY_PLUGGED_USB -> ChargingState.CHARGING_USB
                BatteryManager.BATTERY_PLUGGED_WIRELESS -> ChargingState.CHARGING_WIRELESS
                else -> ChargingState.CHARGING_AC
            }
            BatteryManager.BATTERY_STATUS_DISCHARGING -> ChargingState.DISCHARGING
            BatteryManager.BATTERY_STATUS_NOT_CHARGING -> ChargingState.NOT_CHARGING
            else -> ChargingState.UNKNOWN
        }

        val health = when (intent?.getIntExtra(BatteryManager.EXTRA_HEALTH, BatteryManager.BATTERY_HEALTH_UNKNOWN)) {
            BatteryManager.BATTERY_HEALTH_GOOD -> BatteryHealthStatus.GOOD
            BatteryManager.BATTERY_HEALTH_OVERHEAT -> BatteryHealthStatus.OVERHEAT
            BatteryManager.BATTERY_HEALTH_DEAD -> BatteryHealthStatus.DEAD
            BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE -> BatteryHealthStatus.OVER_VOLTAGE
            BatteryManager.BATTERY_HEALTH_COLD -> BatteryHealthStatus.COLD
            BatteryManager.BATTERY_HEALTH_UNSPECIFIED_FAILURE -> BatteryHealthStatus.UNSPECIFIED_FAILURE
            else -> BatteryHealthStatus.UNKNOWN
        }

        val powerSave = runCatching { pm?.isPowerSaveMode ?: false }.getOrDefault(false)

        return BatteryReading(percent, charging, tempC, voltageMv, health, powerSave, now)
    }
}

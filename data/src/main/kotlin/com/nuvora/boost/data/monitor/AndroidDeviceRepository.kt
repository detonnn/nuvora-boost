package com.nuvora.boost.data.monitor

import android.os.Build
import com.nuvora.boost.domain.model.DeviceHardwareInfo
import com.nuvora.boost.domain.repository.DeviceRepository
import java.io.File

class AndroidDeviceRepository : DeviceRepository {

    private val cached: DeviceHardwareInfo by lazy { readHardwareInfo() }

    override fun getHardwareInfo(): DeviceHardwareInfo = cached

    private fun readHardwareInfo(): DeviceHardwareInfo {
        val socModel = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching { Build.SOC_MODEL }.getOrNull()
                ?.takeIf { it.isNotBlank() && !it.equals(Build.UNKNOWN, ignoreCase = true) }
        } else {
            null
        }

        val rawBoard = listOfNotNull(socModel, readCpuInfoHardwareName(), Build.HARDWARE, Build.BOARD)
            .firstOrNull { it.isNotBlank() && !it.equals(Build.UNKNOWN, ignoreCase = true) }
            ?: "Unavailable"

        val cores = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)
        return DeviceHardwareInfo(
            manufacturer = Build.MANUFACTURER.orEmpty().replaceFirstChar { it.uppercase() },
            model = Build.MODEL.orEmpty().ifBlank { "Android Device" },
            deviceCode = Build.DEVICE.orEmpty(),
            androidRelease = Build.VERSION.RELEASE.orEmpty().ifBlank { "Unknown" },
            sdkInt = Build.VERSION.SDK_INT,
            securityPatch = Build.VERSION.SECURITY_PATCH?.takeIf { it.isNotBlank() },
            processorInfo = describeSoc(rawBoard),
            cpuCores = cores,
            maxCpuFreqMhz = readMaxCpuFreqMhz(cores),
            supportedAbis = Build.SUPPORTED_ABIS?.toList().orEmpty()
        )
    }

    private fun readCpuInfoHardwareName(): String? = runCatching {
        val file = File("/proc/cpuinfo")
        if (!file.canRead()) return@runCatching null
        file.useLines { lines ->
            lines.firstNotNullOfOrNull { line ->
                if (line.startsWith("Hardware", ignoreCase = true)) {
                    line.substringAfter(':', "").trim().takeIf { it.isNotBlank() }
                } else {
                    null
                }
            }
        }
    }.getOrNull()

    /** Keeps the exact kernel/platform code visible; only adds a marketing name for known codes. */
    private fun describeSoc(raw: String): String {
        val upper = raw.uppercase()
        return when {
            upper.contains("MT6765G") -> "MediaTek Helio G35 ($raw)"
            upper.contains("MT6765") -> "MediaTek MT6765 / Helio P35 family ($raw)"
            else -> raw
        }
    }

    private fun readMaxCpuFreqMhz(cores: Int): Int? = runCatching {
        var maxKhz = 0L
        for (i in 0 until cores) {
            val f = File("/sys/devices/system/cpu/cpu$i/cpufreq/cpuinfo_max_freq")
            if (f.canRead()) {
                val khz = f.readText().trim().toLongOrNull() ?: 0L
                if (khz > maxKhz) maxKhz = khz
            }
        }
        if (maxKhz > 0L) (maxKhz / 1000L).toInt() else null
    }.getOrNull()
}

# Device Compatibility Documentation

## 1. Primary Reference Target: Realme C15

Nuvora Boost is specifically calibrated around the hardware and OS characteristics of the **Realme C15** (`RMX2180` / `RMX2185`):

| Specification | Realme C15 Hardware | Nuvora Boost Engineering Calibration |
| :--- | :--- | :--- |
| **SoC / CPU** | MediaTek Helio G35 (`MT6765G`, 8x Cortex-A53 up to 2.3 GHz) | All file scanning, SHA-256 duplicate hashing, package queries, and SQLite writes execute on `Dispatchers.IO` with cooperative cancellation (`ensureActive()`). Recognizes `MT6765G` kernel hardware strings natively. |
| **GPU & Display** | PowerVR GE8320 • 6.5" 720×1600 HD+ | Zero `RenderEffect` blurs, zero heavy elevation shadows, zero infinite animation loops. Sparklines and gauges draw in a single lightweight `Canvas` pass. Compact spacing fits 720dp-scaled HD+ viewports cleanly. |
| **Physical RAM** | 4 GB LPDDR4X (~3.75–3.85 GB kernel-visible after modem/GPU carveout) | Health Analyzer RAM scoring thresholds calibrated specifically for 4 GB devices (`>= 1.05–1.4 GB` free = optimal, `< 550 MB` free = pressure). App icons are downsampled to `96×96` px in a strict **2 MB `LruCache`** that evicts immediately on `onTrimMemory`. |
| **Internal Storage** | 64 GB eMMC 5.1 (~50–52 GB user data partition) | Storage scoring flags eMMC write-amplification slowdowns when free headroom drops below 10–15% (`< 5.5–6 GB`). SAF traversal caps single-pass scans at 3,500 files and uses two-pass size-bucketed SHA-256 hashing so heap usage stays flat. |
| **Battery** | 6,000 mAh Li-Po (18W charging) | Monitors PMIC + battery sensor temperature (`EXTRA_TEMPERATURE`) and warns against concurrent AC charging + gaming when temperature approaches `38.5°C–40.0°C`. |
| **OS Compatibility** | Shipped with Realme UI 1.0 (Android 10 / API 29), upgradable to Realme UI 2.0 (Android 11 / API 30) | `minSdk = 29` supports Realme C15 out-of-the-box on both stock Android 10 and Android 11 updates, up through Android 15 (`targetSdk = 35`). |

---

## 2. Android Version Compatibility Matrix (API 29 – API 35)

| Android Version | API Level | Compatibility Details & Graceful Fallbacks |
| :--- | :---: | :--- |
| **Android 10** | API 29 | Full baseline support. Uses `ActivityManager.MemoryInfo`, `StatFs`, `BatteryManager`, `PowerManager.getCurrentThermalStatus()`, SAF `OpenDocumentTree`, and `AppOpsManager.unsafeCheckOpNoThrow`. Processor name falls back to `/proc/cpuinfo` (`MT6765G`) + `Build.HARDWARE`. |
| **Android 11** | API 30 | Full support. Scoped storage restrictions respected via user-authorized SAF folder selection (note: Android 11+ system picker restricts selecting root `/` or `Android/data`, so users select `Downloads` or user folders). Package visibility handled via `<queries>` `MAIN`/`LAUNCHER`. |
| **Android 12 / 12L** | API 31–32 | Full support. Enriches processor telemetry with `Build.SOC_MODEL` when populated by OEM firmware, and integrates smoothly with Android 12 native `SplashScreen` API (`androidx.core:core-splashscreen`). |
| **Android 13** | API 33 | Full support. Uses modern `PackageManager.PackageInfoFlags.of(0L)` and `ResolveInfoFlags.of(0L)` APIs without deprecated flag calls. |
| **Android 14 / 15** | API 34–35 | Full `targetSdk = 35` compliance. Modern `onTrimMemory(TRIM_MEMORY_UI_HIDDEN)` memory release callbacks and V1/V2/V3 APK signature schemes enabled. |

---

## 3. Hardware Abstraction Layer (HAL) Fallback Behavior

Low-end OEM firmwares occasionally omit or stub specific hardware sensors. Nuvora Boost handles every missing or restricted sensor gracefully:

- **Thermal HAL (`PowerManager.currentThermalStatus`)**: If the OEM thermal HAL returns `THERMAL_STATUS_NONE` even at >42°C or throws an exception, Nuvora Boost falls back transparently to battery-thermistor-derived thermal states and labels the UI source (`Thermal HAL: Fallback`).
- **Battery Health & Voltage**: If `EXTRA_HEALTH` reports `BATTERY_HEALTH_UNKNOWN` or `EXTRA_VOLTAGE` is `<= 0`, the UI explicitly displays `"Not reported"` rather than inventing mAh degradation estimates. Kernel drivers reporting volts (e.g., `4`) instead of millivolts (`4000`) are normalized safely.
- **CPU Max Clock (`/sys/devices/system/cpu/.../cpuinfo_max_freq`)**: If SELinux blocks sysfs frequency reads on a custom ROM, processor core count and SoC identifier still render cleanly without frequency suffix.

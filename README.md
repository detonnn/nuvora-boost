# Nuvora Boost

**Nuvora Boost** (`com.nuvora.boost`) is a standalone, native Android 10+ device diagnostics, safe storage cleanup, and practical usability optimization application engineered specifically around the hardware constraints of 4 GB RAM / 64 GB eMMC smartphones such as the **Realme C15** (MediaTek Helio G35 / PowerVR GE8320).

---

## Core Engineering Principles

1. **Honest Telemetry Only:** Every metric comes directly from official Android system APIs (`ActivityManager.MemoryInfo`, `StatFs`, `BatteryManager`, `PowerManager`, `PackageManager`, `StorageStatsManager`, `UsageStatsManager`, and Storage Access Framework `DocumentFile`). Zero hardcoded demonstration numbers.
2. **No Fake Boosters:** Nuvora Boost never claims to expand physical RAM, overclock CPU/GPU frequencies, bypass thermal protection, or run background `killBackgroundProcesses` loops (which degrade battery life and cause respawn thrashing on 4 GB RAM devices).
3. **Zero Background Overhead:** No foreground services, no background polling timers, no wake locks. All live telemetry flows use lifecycle-aware `SharingStarted.WhileSubscribed(5_000)` and stop automatically when screens close.
4. **100% Local Privacy:** `AndroidManifest.xml` declares **no `android.permission.INTERNET`**. Zero telemetry, ads, trackers, or external servers.

---

## Project Architecture (13 Gradle Modules)

```text
NuvoraBoost/
├── app/                     # Entry point, MainActivity, Navigation shell, manual DI container, Splash Screen
├── core/                    # Dark Navy + Cyan Material 3 theme, custom vector icons, reusable gauges/charts, LRU icon cache
├── domain/                  # Pure Kotlin models, repository contracts, DeviceHealthAnalyzer, StorageFileClassifier
├── data/                    # Android API integrations, SAF scanner + SHA-256 duplicate engine, Room DB, DataStore
├── features/
│   ├── dashboard/           # Hardware summary, Health Score gauge, Scan Device, Safe Optimize, live telemetry cards
│   ├── ram/                 # Physical RAM breakdown, kernel LMK threshold buffer, active session sparkline
│   ├── storage/             # SAF folder inspector, Large/Downloads/Duplicates/Temp detection, Cleanup Confirmation screen
│   ├── battery/             # Charge state, temperature sparkline, PowerManager thermal HAL state, thermal warnings
│   ├── apps/                # Installed app list, package-visibility compliant, Usage Access stats, App Info & Uninstall
│   ├── gaming/              # Daily / Balanced / Gaming profiles, pre-session readiness checklist, DND & quick launcher
│   ├── analyzer/            # Transparent 0–100 diagnostic breakdown (RAM 30%, Storage 30%, Thermal 25%, Workload 15%)
│   ├── history/             # Local Room SQLite log of scans, storage cleanups, deltas, and history deletion
│   └── settings/            # Profile defaults, large-file & thermal thresholds, SAF reset, privacy summary
├── signing/                 # Local personal release PKCS12 keystore (overridable via keystore.properties)
├── release/                 # Signed, R8-minified Release APK output
├── scripts/                 # Realme C15 ADB cold-start, PSS RAM, wake-lock, and background service verification script
└── docs/                    # Permissions & Privacy, Device Compatibility, and QA & Phase Report
```

---

## Technology Stack

- **Language:** Kotlin 2.0.21 (JVM Target 17)
- **UI:** Jetpack Compose (BOM `2024.12.01`) + Material 3 + AndroidX Core SplashScreen
- **Architecture:** Clean Modular MVVM + Unidirectional StateFlow + Coroutines (`1.9.0`)
- **Persistence:** Jetpack DataStore Preferences (`1.1.1`) for user settings; Room (`2.6.1` via KSP) strictly for structured local diagnostic/cleanup history
- **SDK Levels:** `minSdk = 29` (Android 10), `targetSdk = 35`, `compileSdk = 35`
- **Build System:** Gradle 8.10.2 Kotlin DSL + Android Gradle Plugin 8.7.3 + R8 Full Mode

---

## Building & Running

### Prerequisites
- JDK 17 (e.g., Eclipse Temurin 17)
- Android SDK Platform 35 & Build-Tools 35.0.0 (`ANDROID_HOME` or `sdk.dir` in `local.properties`)

### Build Debug & Run Unit Tests
```powershell
.\gradlew.bat :domain:test testDebugUnitTest assembleDebug
```

### Build Signed & Minified Release APK
1. *(Optional)* Copy `keystore.properties.example` to `keystore.properties` and configure your private keystore path and credentials (or set `NUVORA_KEYSTORE_PATH`, `NUVORA_KEYSTORE_PASSWORD`, `NUVORA_KEY_ALIAS`, `NUVORA_KEY_PASSWORD`). If omitted, Gradle signs with `signing/nuvora-release-demo.keystore` for immediate personal device installation.
2. Run:
```powershell
.\gradlew.bat assembleRelease
```
The signed release APK is output to `app/build/outputs/apk/release/app-release.apk` and copied to `release/nuvora-boost-v1.0.0-release.apk`.

### On-Device Verification on Realme C15
Connect your Realme C15 with USB Debugging enabled and run:
```powershell
.\scripts\verify-realme-c15.ps1
```
This installs the release APK and measures cold startup time (`< 2s` target), idle foreground PSS memory (`< 40 MB` target), active background services (`0`), and held wake locks (`0`).

---

## Documentation
- [Permissions & Privacy Documentation](docs/PERMISSIONS_AND_PRIVACY.md)
- [Device Compatibility Documentation](docs/DEVICE_COMPATIBILITY.md)
- [QA & Phased Engineering Report](docs/QA_REPORT.md)

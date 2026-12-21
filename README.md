# Nuvora Boost

<p align="center">
  <img src="app/src/main/res/drawable-nodpi/ic_nuvora_logo.png"
     alt="Nuvora Boost Logo"
     width="220"/>
</p>

<h3 align="center">Boost Your Device. Experience More.</h3>

<p align="center">
  A lightweight, privacy-first Android device diagnostics and optimization application.
</p>

<p align="center">
  <img src="https://img.shields.io/badge/Platform-Android-3DDC84?logo=android&logoColor=white" alt="Android"/>
  <img src="https://img.shields.io/badge/Language-Kotlin-7F52FF?logo=kotlin&logoColor=white" alt="Kotlin"/>
  <img src="https://img.shields.io/badge/Minimum%20Android-10-3DDC84" alt="Android 10+"/>
  <img src="https://img.shields.io/badge/API-29%2B-blue" alt="API 29+"/>
  <img src="https://img.shields.io/badge/Architecture-MVVM-00BCD4" alt="MVVM"/>
  <img src="https://img.shields.io/badge/Privacy-Local--First-success" alt="Local First"/>
  <img src="https://img.shields.io/badge/Root-Not%20Required-success" alt="No Root"/>
</p>

---

## Overview

**Nuvora Boost** (`com.nuvora.boost`) is a standalone native Android device diagnostics, safe storage cleanup, and practical performance optimization application.

It is engineered primarily around the hardware limitations of entry-level Android smartphones, with the **Realme C15 (MediaTek Helio G35 / PowerVR GE8320 / 4 GB RAM / 64 GB storage)** serving as its primary development and testing device.

Rather than relying on misleading RAM booster mechanisms, Nuvora Boost focuses on actual system telemetry, intelligent diagnostics, safe storage management, thermal awareness, and actionable optimization recommendations.

### Product Goals

- Make device resource usage easier to understand.
- Identify storage and memory-related bottlenecks.
- Help users safely reclaim unnecessary storage.
- Monitor battery and thermal conditions.
- Reduce unnecessary resource consumption by the optimizer itself.
- Provide practical recommendations based on actual device conditions.
- Maintain user privacy through local-only processing.

## Core Engineering Principles

### 1. Honest Telemetry Only

Every displayed system metric must originate from actual Android system APIs.

Primary integrations include:

- `ActivityManager.MemoryInfo`
- `StatFs`
- `BatteryManager`
- `PowerManager`
- `PackageManager`
- `StorageStatsManager`
- `UsageStatsManager`
- Storage Access Framework (`DocumentFile`)

No hardcoded demonstration measurements are permitted in production functionality.

When an API does not expose information, the application must display an unavailable state rather than inventing a value.

### 2. No Fake Boosters

Nuvora Boost does not claim to:

- Expand physical RAM.
- Increase CPU or GPU clock frequencies.
- Bypass Android thermal protection.
- Magically increase hardware performance.
- Universally clear third-party application caches.
- Improve performance by repeatedly killing background processes.

Android already manages application memory and process lifecycle. Aggressive process termination can cause applications to restart and increase resource consumption.

### 3. Lightweight by Design

The application avoids unnecessary background workloads.

Engineering practices include:

- No permanent foreground service.
- No continuous background polling.
- No unnecessary wake locks.
- Lifecycle-aware telemetry.
- `SharingStarted.WhileSubscribed(5_000)`.
- Background execution for expensive file scanning.
- Resource cleanup when screens are no longer active.

### 4. Local-First Privacy

Nuvora Boost is designed to operate entirely on the device.

Privacy commitments:

- No account registration.
- No external telemetry.
- No advertising SDK.
- No analytics SDK.
- No external server dependency.
- No `android.permission.INTERNET` declaration.
- Local diagnostic and cleanup history.

User-authorized file operations are performed only within the permitted Android storage boundaries.

---

## Features

| Module | Functionality |
|---|---|
| Dashboard | Device overview, health score, system metrics |
| RAM Intelligence | Memory monitoring and low-memory detection |
| Smart Storage Cleaner | File inspection, large-file detection, duplicate identification |
| Battery Monitor | Battery level, charging state, temperature |
| Thermal Monitor | Device thermal status and warnings |
| App Manager | Installed application information and management shortcuts |
| Gaming Mode | Daily, Balanced, and Gaming usage profiles |
| Device Health Analyzer | Transparent diagnostic score and recommendations |
| History | Local diagnostic and cleanup records |
| Settings | Optimization preferences, thresholds, privacy information |

### RAM Intelligence

Provides:

- Total physical memory.
- Available memory.
- Estimated used memory.
- Low-memory status.
- Active monitoring visualization.

The application uses Android system memory information rather than claiming to inspect inaccessible third-party process internals.

### Smart Storage Cleaner

Provides:

- Storage capacity overview.
- Accessible folder inspection.
- Large-file detection.
- Downloads inspection.
- Duplicate identification using SHA-256.
- User-selected file deletion.
- Cleanup confirmation.

Duplicate scanning and file hashing are performed only on accessible user-authorized files.

No automatic deletion of personal documents, photos, or videos.

### Battery & Thermal Monitor

Provides:

- Battery percentage.
- Charging state.
- Battery temperature when available.
- Thermal status where supported.
- Thermal warnings.
- Battery-related recommendations.

### App Manager

Provides:

- Installed application information.
- Package visibility compliant application listing.
- Usage statistics when Usage Access is granted.
- Application information shortcuts.
- Standard Android uninstall flow.

### Gaming Mode

Provides three usage profiles:

- Daily.
- Balanced.
- Gaming.

Profiles primarily manage Nuvora Boost's own monitoring behavior and provide gaming readiness recommendations.

They do not overclock hardware or bypass Android system restrictions.

### Device Health Analyzer

Provides a transparent diagnostic score from 0 to 100.

Initial scoring model:

| Indicator | Weight |
|---|---:|
| RAM | 30% |
| Storage | 30% |
| Thermal | 25% |
| Background Workload | 15% |
| **Total** | **100%** |

The score is an application-defined diagnostic indicator, not an official Android benchmark or hardware health certification.

---

## Target Device

### Primary Development Device

| Component | Specification |
|---|---|
| Device | Realme C15 |
| Processor | MediaTek Helio G35 |
| CPU | Octa-core |
| GPU | PowerVR GE8320 |
| RAM | 4 GB LPDDR4X |
| Storage | 64 GB |
| Operating System | Android 10 |
| API Level | 29 |

### Compatibility

- Minimum supported Android version: Android 10.
- Minimum SDK: API 29.
- Target SDK: API 35.
- Primary QA device: Realme C15.

Compatibility with other Android devices depends on available system APIs, manufacturer customizations, and permission restrictions.

---

## Project Architecture

The project uses a modular Clean MVVM architecture with 13 Gradle modules.

```text
nuvora-boost/
│
├── .github/
│   └── workflows/
│       └── release.yml                      # Build, unit test & GitHub Release workflow
│
├── app/                                     # Entry point & navigation host
│   ├── build.gradle.kts
│   ├── proguard-rules.pro
│   └── src/main/
│       ├── AndroidManifest.xml
│       ├── kotlin/com/nuvora/boost/
│       │   ├── MainActivity.kt
│       │   ├── NuvoraApp.kt
│       │   └── ui/SplashScreen.kt
│       └── res/
│           ├── drawable/
│           ├── mipmap-anydpi-v26/
│           └── values/ (strings.xml, themes.xml)
│
├── core/                                    # Shared Material 3 theme, UI & utilities
│   ├── build.gradle.kts
│   └── src/main/kotlin/com/nuvora/boost/core/
│       ├── ui/components/
│       │   ├── AsyncAppIcon.kt
│       │   └── NuvoraComponents.kt
│       ├── ui/icons/NuvoraIcons.kt
│       ├── ui/theme/NuvoraTheme.kt
│       └── util/
│           ├── DispatcherProvider.kt
│           └── Formatters.kt
│
├── domain/                                  # Pure Kotlin models, policies & contracts
│   ├── build.gradle.kts
│   └── src/main/kotlin/com/nuvora/boost/domain/
│       ├── analyzer/
│       │   ├── DeviceHealthAnalyzer.kt
│       │   ├── StorageFileClassifier.kt
│       │   └── ThermalClassifier.kt
│       ├── model/
│       │   ├── CacheCleanModels.kt
│       │   ├── DeviceReadings.kt
│       │   ├── DeviceSnapshots.kt
│       │   ├── FeatureModels.kt
│       │   ├── HealthAndProfiles.kt
│       │   └── MonitoringPolicy.kt
│       └── repository/
│           ├── DeviceRepositories.kt
│           └── Repositories.kt
│
├── data/                                    # Android APIs, SAF, Room & DataStore
│   ├── build.gradle.kts
│   ├── consumer-rules.pro
│   └── src/main/kotlin/com/nuvora/boost/data/
│       ├── apps/AndroidAppManagerRepository.kt
│       ├── history/NuvoraHistoryDatabase.kt
│       ├── monitor/
│       │   ├── AndroidBatteryRepository.kt
│       │   ├── AndroidDeviceMonitorRepository.kt
│       │   ├── AndroidDeviceRepository.kt
│       │   ├── AndroidMemoryRepository.kt
│       │   ├── AndroidStorageRepository.kt
│       │   └── AndroidThermalRepository.kt
│       ├── settings/PreferencesSettingsRepository.kt
│       └── storage/SafStorageCleanerRepository.kt
│
├── features/                                # 9 modular MVVM feature modules
│   ├── analyzer/  (AnalyzerScreen, AnalyzerViewModel)
│   ├── apps/      (AppsScreen, AppsViewModel)
│   ├── battery/   (BatteryScreen, BatteryViewModel)
│   ├── dashboard/ (DashboardScreen, DashboardViewModel)
│   ├── gaming/    (GamingScreen, GamingViewModel)
│   ├── history/   (HistoryScreen, HistoryViewModel)
│   ├── ram/       (RamScreen, RamViewModel)
│   ├── settings/  (SettingsScreen, SettingsViewModel)
│   └── storage/   (StorageScreen, StorageViewModel)
│
├── gradle/
│   ├── libs.versions.toml
│   └── wrapper/
│
├── signing/
│   └── nuvora-release-demo.keystore
│
├── release/
│   ├── nuvora-boost-v1.0.0-release.apk
│   ├── nuvora-boost-v1.0.1-release.apk
│   └── nuvora-boost-v1.0.1-release.apk.sha256
│
├── scripts/
│   └── verify-realme-c15.ps1
│
├── docs/
│   ├── assets/
│   │   └── nuvora-boost-logo.png
│   ├── DEVICE_COMPATIBILITY.md
│   ├── PERMISSIONS_AND_PRIVACY.md
│   └── QA_REPORT.md
│
├── build.gradle.kts
├── gradle.properties
├── gradlew / gradlew.bat
├── keystore.properties.example
├── LICENSE
├── README.md
└── settings.gradle.kts
```

### Architecture Principles

- Separation of UI, domain, and data layers.
- Repository-based system API integrations.
- Unidirectional state management.
- Lifecycle-aware monitoring.
- Explicit permission handling.
- Local data persistence.
- Graceful handling of unavailable system information.

---

## Technology Stack

| Component | Technology |
|---|---|
| Language | Kotlin 2.0.21 |
| JVM Target | Java 17 |
| UI | Jetpack Compose |
| Design System | Material 3 |
| Architecture | Clean Modular MVVM |
| State Management | StateFlow |
| Async | Kotlin Coroutines 1.9.0 |
| Preferences | DataStore 1.1.1 |
| Database | Room 2.6.1 |
| Dependency Processing | KSP |
| Minimum SDK | API 29 |
| Target SDK | API 35 |
| Compile SDK | API 35 |
| Gradle | 8.10.2 |
| Android Gradle Plugin | 8.7.3 |
| Optimization | R8 |

---

## Building & Running

### Prerequisites

Required development environment:

- JDK 17 (Eclipse Temurin 17 recommended).
- Android SDK Platform 35.
- Android Build-Tools 35.0.0.
- Android SDK configured through `ANDROID_HOME` or `local.properties`.
- Windows PowerShell or another supported Gradle environment.

### Clone the Repository

```bash
git clone https://github.com/YOUR_USERNAME/NuvoraBoost.git
cd NuvoraBoost
```

Replace `YOUR_USERNAME` with the actual repository owner.

### Build Debug APK and Run Unit Tests

On Windows PowerShell:

```powershell
.\gradlew.bat :domain:test testDebugUnitTest assembleDebug
```

### Build Release APK

Configure your private release signing credentials first.

Supported configuration:

- `keystore.properties`
- `NUVORA_KEYSTORE_PATH`
- `NUVORA_KEYSTORE_PASSWORD`
- `NUVORA_KEY_ALIAS`
- `NUVORA_KEY_PASSWORD`

Then run:

```powershell
.\gradlew.bat assembleRelease
```

Expected APK output:

```text
app/build/outputs/apk/release/app-release.apk
```

The project may also copy the final artifact into:

```text
release/nuvora-boost-v1.0.0-release.apk
```

**Signing security:** Never commit private production keystores, passwords, or signing credentials to Git. Keep the signing configuration local and maintain a secure backup of the production keystore.

A demo keystore is intended only for personal testing and must never be treated as a production release identity.

---

## Installation

1. Build or obtain the signed APK.
2. Transfer the APK to the Android device.
3. Open the APK.
4. Allow installation from the relevant trusted source if Android requests it.
5. Complete installation.
6. Launch Nuvora Boost.

Some optional modules may request additional permissions when first used.

The application must explain why each permission is needed before directing users to Android Settings.

---

## Realme C15 Device Verification

The Realme C15 is the primary physical-device QA target.

Enable USB Debugging and connect the device to a development computer.

Run:

```powershell
.\scripts\verify-realme-c15.ps1
```

The verification workflow is intended to inspect:

- APK installation.
- Application startup.
- Foreground process memory (PSS).
- Background service activity.
- Wake-lock activity.
- General application stability.

### Engineering Performance Targets

| Metric | Initial Target |
|---|---|
| APK size | Below 15 MB |
| Idle application RAM | Below 40 MB |
| Dashboard startup | Below 2 seconds |
| Unnecessary background services | 0 |
| Unnecessary held wake locks | 0 |

These values are engineering targets, not verified performance results.

Actual measurements must be recorded on the physical Realme C15 under documented testing conditions.

### QA Requirements

- Android 10 installation compatibility.
- Accurate memory information.
- Accurate storage information.
- Battery information availability.
- Thermal API fallback behavior.
- Permission denial handling.
- Safe storage deletion.
- Duplicate scan correctness.
- Repeated scan stability.
- Background resource consumption.
- Application startup performance.

---

## Privacy & Security

Nuvora Boost follows a local-first architecture.

The application does not require a user account or external server.

Diagnostic history and preferences remain on the device.

Users remain in control of storage access, optional usage permissions, and cleanup operations.

No personal files should be deleted without explicit user confirmation.

For further details, see:

- [Permissions & Privacy](docs/PERMISSIONS_AND_PRIVACY.md)
- [Device Compatibility](docs/DEVICE_COMPATIBILITY.md)

---

## Documentation

- [Permissions & Privacy Documentation](docs/PERMISSIONS_AND_PRIVACY.md)
- [Device Compatibility Documentation](docs/DEVICE_COMPATIBILITY.md)
- [QA & Engineering Report](docs/QA_REPORT.md)

---

## Development Status

Nuvora Boost is developed as a dedicated personal Android optimization project.

Feature completion, device compatibility, and performance claims must be based on actual implementation and physical-device verification.

See the QA report for the latest validated development status.

---

## License

Personal-use project.

Unless a separate license is added to this repository, all rights are reserved by the project owner.

---

<p align="center">
  <img src="docs/assets/nuvora-boost-logo.png" alt="Nuvora Boost" width="90"/>
</p>

<h3 align="center">Nuvora Boost</h3>

<p align="center">
  <i>Boost Your Device. Experience More.</i>
</p>

<p align="center">
  Part of the Nuvora ecosystem.
</p>

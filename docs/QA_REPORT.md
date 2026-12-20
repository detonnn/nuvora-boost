# Nuvora Boost — QA, Performance & Phased Engineering Report

**Application:** Nuvora Boost (`com.nuvora.boost`) v1.0.0  
**Target Reference Hardware:** Realme C15 (4 GB RAM / 64 GB eMMC / MediaTek Helio G35 `MT6765G` / PowerVR GE8320)  
**Minimum / Target SDK:** Android 10 (`API 29`) → Android 15 (`API 35`)  
**Build Environment:** JDK 17.0.21.1 (Temurin), Gradle 8.10.2, AGP 8.7.3, Kotlin 2.0.21, R8 Full Mode  

---

## 1. Phased Implementation & Verification Log

| Phase | Scope Delivered | Key Modules / Files | Build & Test Status |
| :---: | :--- | :--- | :--- |
| **Phase 1** | Multi-module Gradle setup (13 modules), dark Material 3 design system, custom vector icon set, domain models & health analyzer, DataStore & Room persistence, real Android system monitor repository, Splash Screen, and Dashboard. | `settings.gradle.kts`, `gradle/libs.versions.toml`, `:domain`, `:core`, `:data`, `:features:dashboard`, `:app` | **PASS** (`assembleDebug`, `DeviceHealthAnalyzerTest`, `DashboardViewModelTest`) |
| **Phase 2** | RAM Intelligence (session history ring buffer + sparkline), SAF Smart Storage Cleaner (folder traversal, large-file/Downloads/temporary classifier, two-pass SHA-256 duplicate detection, confirmation screen), Battery & Thermal Monitor. | `:data` (`SafStorageCleanerRepository`), `:features:ram`, `:features:storage`, `:features:battery` | **PASS** (`assembleDebug`, `RamViewModelTest`, `StorageFileClassifierTest`, `StorageViewModelTest`, `BatteryViewModelTest`) |
| **Phase 3** | Device Health Analyzer screen (weighted 4-component breakdown + safe optimization execution) and local History screen (filters, cumulative reclaimed bytes, individual & full deletion). | `:features:analyzer`, `:features:history` | **PASS** (`assembleDebug`, `AnalyzerViewModelTest`, `HistoryViewModelTest`) |
| **Phase 4** | App Manager (`PackageManager` + `<queries>` launcher visibility + optional `UsageStatsManager` / `StorageStatsManager` + 2 MB `LruCache` icon loader + App Info & system uninstall), Gaming Mode & Performance Profiles (`Daily`, `Balanced`, `Gaming`), Settings screen. | `:data` (`AndroidAppManagerRepository`), `:features:apps`, `:features:gaming`, `:features:settings` | **PASS** (`assembleDebug`, `AppsViewModelTest`, `GamingViewModelTest`, `SettingsViewModelTest`) |
| **Phase 5** | Realme C15 hardware profile edge-case tests, zero/corrupt sensor resilience tests, SAF permission-revoked failure handling, `WhileSubscribed(5_000)` background cancellation verification, full Android Lint audit & cleanup across all 12 Android modules, and ADB on-device script (`scripts/verify-realme-c15.ps1`). | `EdgeCaseResilienceTest`, `FormattersTest`, `PermissionAndLifecycleVerificationTest`, `scripts/verify-realme-c15.ps1` | **PASS** (`:domain:test`, `testDebugUnitTest`, `lintDebug` — 0 errors, all 4 minor code lint warnings resolved) |
| **Phase 6** | PKCS12 release keystore generation, configurable `keystore.properties` signing pipeline, full R8 minification & resource shrinking, `apksigner` cryptographic verification, merged manifest permission audit, and complete documentation suite. | `signing/nuvora-release-demo.keystore`, `release/nuvora-boost-v1.0.0-release.apk`, `README.md`, `docs/*` | **PASS** (`assembleRelease`, `lintVitalRelease`, `apksigner verify`) |

---

## 2. Automated Test & Scenario Coverage Matrix

| Required QA Scenario | Verification Method | Result |
| :--- | :--- | :---: |
| **Android 10 (API 29) Compatibility** | `minSdk = 29` compile & Android Lint (`NewApi` / `InlinedApi` across all 12 Android modules) | **PASS** |
| **Realme C15 4 GB / 64 GB Calibration** | `EdgeCaseResilienceTest` (3,820 MB kernel-visible RAM / 51.5 GB user partition / `MT6765G` SoC mapping) | **PASS** |
| **Permission Denied / Revoked Scenarios** | `AppsViewModelTest` (`PACKAGE_USAGE_STATS` denied fallback) + `PermissionAndLifecycleVerificationTest` (SAF `SecurityException` revoked folder access) | **PASS** |
| **Low Storage Scenarios (< 5% free & 0-byte edge)** | `DeviceHealthAnalyzerTest` + `EdgeCaseResilienceTest` (critical storage recommendation, zero division guard) | **PASS** |
| **Low RAM Scenarios (`lowMemory = true`)** | `RamViewModelTest` + `DeviceHealthAnalyzerTest` (kernel LMK flag detection & buffer calculation) | **PASS** |
| **Battery & Thermal Monitoring** | `BatteryViewModelTest` + `EdgeCaseResilienceTest` (elevated temperature alert, hot charging warning, non-nominal battery health, Battery Saver prompt) | **PASS** |
| **Storage Cleanup Confirmation & Safety** | `StorageViewModelTest` (verifies 0 files auto-selected after scan, `image/*` & `video/*` excluded from safe-temp helper, mandatory confirmation state before deletion) | **PASS** |
| **Large File & Duplicate Detection** | `StorageFileClassifierTest` (two-pass size-bucketed SHA-256 content hash grouping & temp extension classifier) | **PASS** |
| **Lifecycle & Background Behavior** | `PermissionAndLifecycleVerificationTest` (proves `SharingStarted.WhileSubscribed(5_000)` terminates upstream polling within 5s of UI unsubscription) + Manifest audit (0 background services, 0 wake locks) | **PASS** |

---

## 3. Release Artifact & Performance Budget Measurements

### Measured Build & Binary Metrics (Verified on Host)
- **Release APK Path:** `release/nuvora-boost-v1.0.0-release.apk`
- **Measured Release APK Size:** **`2,739,315 bytes` (`2.61 MB`)** — **PASS** (Target: `< 15 MB`; achieved **82.6% below target** by avoiding `material-icons-extended`, omitting reflection/network/analytics libraries, and enabling R8 full mode + resource shrinking).
- **APK Signature Verification (`apksigner verify --verbose --print-certs`):**
  - `Verified using v3 scheme (APK Signature Scheme v3): true` (optimal native signature scheme for `minSdk = 29` Android 10+).
  - Signer RSA-2048 SHA-256 Certificate Digest: `657bca00ab2ec9242482eaedf7bb06e09f9d171f88d2635488005c4d58c958a6`.
- **Merged Release Manifest Permissions:**
  - `android.permission.PACKAGE_USAGE_STATS` (optional user-toggled App Ops)
  - `android.permission.REQUEST_DELETE_PACKAGES` (system-confirmed uninstall)
  - `com.nuvora.boost.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` (AndroidX internal receiver isolation)
  - **Confirmed 0 Internet, 0 Wake Lock, 0 Foreground Service, 0 Broad Storage permissions.**

### Memory & Startup Engineering Safeguards
- **Splash Screen Latency:** Lightweight Compose transition (`280 ms`) paired with `androidx.core:core-splashscreen`; zero blocking main-thread disk or database I/O during `Application.onCreate()` or `MainActivity.onCreate()` (all repositories initialize lazily and dispatch I/O to `Dispatchers.IO`).
- **Heap Bounds:**
  - `AppIconCache`: Downsamples app icons to `96×96` px (`~36 KB` per icon) inside a strict **2 MB `LruCache`**, automatically evicted on `Application.onTrimMemory(TRIM_MEMORY_UI_HIDDEN)` and `onLowMemory()`.
  - Session Sparklines: Capped at 30 `Float` points (RAM) and 24 `Float` points (Temperature).
  - Room History DB: Automatically pruned to the 200 most recent records (`pruneOldRecords()`).

---

## 4. Remaining Limitations & Honest Hardware Disclosure

1. **Physical Realme C15 USB/ADB Runtime Measurement:** During this build session, `adb devices -l` confirmed **no physical Realme C15 was attached to the build machine**. Per project rules (*"Do not fabricate device measurements"*), on-device runtime numbers (exact cold-start millisecond stopwatch and live `dumpsys meminfo` PSS kilobytes on physical Helio G35 silicon) are **not fabricated** in this report. Connect the Realme C15 over USB Debugging and run `.\scripts\verify-realme-c15.ps1` to capture live hardware `am start -W` and `dumpsys meminfo` measurements against the `< 2s` startup and `< 40 MB` idle PSS targets.
2. **Android 10+ Scoped Storage & Third-Party Cache Sandboxing:** Unrooted Android 10+ apps cannot programmatically wipe third-party apps' private cache directories or inspect restricted `/Android/data` trees on Android 11+. Nuvora Boost respects these OS security boundaries, using SAF user-authorized folder cleanup plus direct per-app `ACTION_APPLICATION_DETAILS_SETTINGS` shortcuts in App Manager.
3. **Per-Process RSS Visibility:** Android 10+ restricts `ActivityManager.getRunningAppProcesses()` to the calling app's own UID. RAM Intelligence therefore reports accurate system-wide `ActivityManager.MemoryInfo` telemetry rather than claiming third-party per-process RAM inspection.

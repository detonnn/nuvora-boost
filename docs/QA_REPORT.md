# Nuvora Boost v1.0.1 — Host Verification & Manual QA Report

**Application:** Nuvora Boost (`com.nuvora.boost`)  
**Version:** `1.0.1` (`versionCode = 2`)  
**Target Reference Device:** Realme C15 (4 GB RAM / MediaTek Helio G35 / Android 10–11, API 29–30)  
**Testing Strategy:** Manual on-device APK installation and QA (USB/ADB not required)  
**Date:** 2026-12-20  

---

## 1. Release Artifacts (v1.0.1)

| Field | Value |
| :--- | :--- |
| **Release APK** | `release/nuvora-boost-v1.0.1-release.apk` |
| **SHA-256 Checksum File** | `release/nuvora-boost-v1.0.1-release.apk.sha256` |
| **SHA-256 Hash** | `42c81daceb64c272f58e562cd45d560a7056bb1f5fb00abe4d0d01681842d854` |
| **APK Size** | `2,788,466 bytes` (`2.66 MB`) — `+32,770 bytes` (`+1.2%`) vs. v1.0.0 (`2,755,696 bytes`) |
| **Package ID** | `com.nuvora.boost` |
| **Version** | `versionName = 1.0.1`, `versionCode = 2` |
| **SDK Levels** | `minSdkVersion = 29`, `targetSdkVersion = 35`, `compileSdkVersion = 35` |
| **Launch Activity** | `com.nuvora.boost.MainActivity` |

> The previous `release/nuvora-boost-v1.0.0-release.apk` is preserved alongside v1.0.1. Both APKs share the exact same signing certificate so v1.0.1 installs as a clean in-place upgrade over v1.0.0.

---

## 2. Signing, Alignment & Permissions Verification

| Check | Result |
| :--- | :---: |
| **`zipalign -c 4`** | **Passed** (exit code `0`) |
| **`apksigner verify --verbose --print-certs`** | **Passed** (`Verifies`, APK Signature Scheme **v3: `true`**, 1 signer) |
| **Signer Certificate** | RSA 2048-bit (SHA-256 digest `657bca00ab2ec9242482eaedf7bb06e09f9d171f88d2635488005c4d58c958a6` — matches v1.0.0) |
| **Merged Permissions** | `PACKAGE_USAGE_STATS` (optional AppOps), `REQUEST_DELETE_PACKAGES` (system-confirmed), `com.nuvora.boost.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` |
| **Disallowed Permissions** | **Zero** `INTERNET`, `MANAGE_EXTERNAL_STORAGE`, `WAKE_LOCK`, `FOREGROUND_SERVICE`, `AccessibilityService`, or broad storage permissions |

---

## 3. What Changed in 1.0.1

### Phase 1 — App Manager & Honest Cache Cleaner
- Added **individual Clear Cache** action on every app card (displays cache size when Usage Access is granted and opens Android's official `ACTION_APPLICATION_DETAILS_SETTINGS` screen so the user can tap **Storage → Clear Cache** without touching account data or logins).
- Added **per-app selection checkboxes** for cache management and a **Largest Cache** sort order.
- Added a prominent **Quick Clean** section with a **Review Quick Clean** screen, category toggles (`Nuvora Boost Cache`, `Installed App Caches (Guided)`, and direct link to `Smart Storage Cleaner`), and an honest results card distinguishing **Scanned**, **Attempted**, **Direct**, **Guided**, and **Freed Bytes**.
- Implemented real direct cleanup for Nuvora Boost's own internal/external cache + `AppIconCache` (`getOwnCacheSizeBytes()` / `clearOwnCache()`).
- Refused `MANAGE_EXTERNAL_STORAGE` (required for `StorageManager.ACTION_CLEAR_APP_CACHE` on Android 11+), explaining the limitation honestly in the UI.

### Phase 2 — Daily Mode: Ultra Lightweight (`MonitoringPolicy`)
- Added centralized `MonitoringPolicy` in `:domain` linked to `PerformanceProfile`:
  - **Daily Mode:** `allowLivePolling = false`, `autoStorageScan = false`, `proactiveCalculations = false`, `continuousGraphUpdates = false`, `minimizeHistoryWrites = true`, `useCachedReadings = true`, `minRefreshGapMillis = 15s`, `snapshotCacheTtlMillis = 120s`, `appListCacheTtlMillis = 5 min`, `maxRamHistoryPoints = 12`, `maxTempHistoryPoints = 10`.
  - **Balanced Mode:** `minRefreshGapMillis = 3.5s`, `snapshotCacheTtlMillis = 30s`, `appListCacheTtlMillis = 60s`, optional RAM live sampling.
  - **Gaming Mode:** `minRefreshGapMillis = 2.5s`, `snapshotCacheTtlMillis = 10s`, `appListCacheTtlMillis = 30s`, fresh readings prioritized.
- Updated `AndroidDeviceMonitorRepository`, `AndroidAppManagerRepository`, `RamViewModel`, and `BatteryViewModel` to honor `MonitoringPolicy`.

### Phase 3 — Premium Midnight / Electric Cyan / Deep Teal Color Grading
- Updated `NuvoraColors`, `NuvoraDarkColorScheme`, card surface gradients, and `themes.xml` splash/system bar colors to `#070B14`, `#10182A`, `#151F35`, `#16D9EA`, `#10BFA5`, `#327CF5`, `#20C997`, `#F4B942`, `#EF626C`, `#F1F5FA`, `#94A3B8`, and `#253550`.

### Phase 4 — Performance Optimizations
- Added TTL-backed in-memory caching for installed app metadata (`AndroidAppManagerRepository`) so returning to App Manager doesn't re-query 230+ packages unnecessarily.
- Added cancellation of obsolete `reloadJob` calls in `AppsViewModel`.
- Fixed redundant `settingsFlow` re-subscriptions in `BatteryViewModel` and `RamViewModel` using `map { it.activeProfile }.distinctUntilChanged()`.
- Added in-memory `SystemSnapshot` TTL caching in `AndroidDeviceMonitorRepository`.

---

## 4. Host Build & Unit Test Results

Command:
```powershell
.\gradlew.bat :domain:test testDebugUnitTest lintDebug assembleDebug assembleRelease
```
- **Result:** **BUILD SUCCESSFUL** in `3m 22s` (`1028 actionable tasks: 263 executed, 765 up-to-date`).
- **`lintDebug`:** Passed (0 errors).
- **Unit Tests:** **27 tests run, 0 failures, 0 errors, 0 skipped** (up from 24 in v1.0.0; new tests: `MonitoringPolicyTest`, `AppsViewModelTest` Quick Clean & TTL test, `RamViewModelTest` Daily Mode suppression & profile switch test).

---

## 5. Before/After Host Measurements

| Metric | v1.0.0 | v1.0.1 | Change |
| :--- | :---: | :---: | :---: |
| **Release APK Size** | `2,755,696 bytes` (2.63 MB) | `2,788,466 bytes` (2.66 MB) | `+32,770 bytes` (+1.2%) |
| **Unit Tests Passing** | 24 / 24 | 27 / 27 | +3 tests |
| **App Manager `onResume` Full Query (230+ apps)** | Every resume | Cached up to 5 min (Daily) / 60s (Balanced) / 30s (Gaming) | Eliminates redundant IPC |
| **Daily Mode `minRefreshGapMillis`** | 6,000 ms | 15,000 ms (no live polling) | 2.5× longer throttle |
| **Daily Mode Graph Buffer Cap** | 30 RAM / 24 Temp points | 12 RAM / 10 Temp points | ~58–60% fewer stored points |

> **On-device CPU/RAM/battery measurements (e.g., verifying ~50% lower app-side resource usage in Daily vs. Balanced Mode on Realme C15)** have **not** been fabricated and must be checked manually on the physical device.

---

## 6. Known Limitations & Manual Installation / QA Checklist

- **Physical-device QA status:** **NOT YET TESTED ON REALME C15.**
- **Third-party cache clearing:** Non-system Android apps cannot delete another app's private cache directly without root, Accessibility hacks, or `MANAGE_EXTERNAL_STORAGE` (for `StorageManager.ACTION_CLEAR_APP_CACHE` on Android 11+). Nuvora Boost clears its own cache directly and guides users to Android's official per-app **App Info** screen for third-party caches.
- **Manual Upgrade / Install:** Transfer `release/nuvora-boost-v1.0.1-release.apk` to your Realme C15, optionally verify SHA-256 against `release/nuvora-boost-v1.0.1-release.apk.sha256`, open it from **File Manager**, allow unknown app install if prompted, and tap **Update / Install**.
- **Manual checks to run on Realme C15:**
  1. Verify v1.0.1 installs cleanly and opens with the updated `#070B14` Midnight / `#16D9EA` Cyan / `#10BFA5` Teal palette.
  2. Open **App Manager**, confirm smooth scrolling, test **Largest Cache** sort, test individual **Clear Cache** (opens App Info safely), and run **Review Quick Clean** (confirm direct own-cache freed bytes are reported separately from guided third-party apps).
  3. Switch to **Daily Mode** in **Gaming Mode** or **Settings**, open **RAM Monitor**, and verify **Live sampling** stays suppressed and app list stays cached on resume.
  4. Switch to **Balanced Mode** and confirm **Live sampling** toggle works and stops when leaving the screen.
  5. Test **Storage Cleaner** link from Quick Clean and confirm SAF deletion confirmation screen never pre-selects personal files.

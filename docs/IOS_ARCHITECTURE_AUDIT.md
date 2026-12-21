# Nuvora Boost — iOS Platform Expansion & Architecture Audit (Phase 0)

## 1. Executive Summary

Nuvora Boost is expanding from Android (`com.nuvora.boost`) to a native **iOS (iPhone)** application (`com.nuvora.boost.ios`) while leaving the existing Android codebase, Jetpack Compose UI, and release signing configuration completely untouched.

- **Android**: Existing Kotlin + Jetpack Compose (`minSdk 29`, `targetSdk 35`)
- **iOS**: Native Swift + SwiftUI (`iOS 16.0+`, MVVM + Swift Concurrency)
- **Bundle Identifier**: `com.nuvora.boost.ios`
- **Build Host Note**: This workspace runs on Windows. The complete SwiftUI project, XcodeGen spec (`ios/project.yml`), Privacy Manifest (`PrivacyInfo.xcprivacy`), and unit tests are prepared here; compiling, signing, and running on Simulator/iPhone require macOS with Xcode 15+.

---

## 2. Existing Android Module Reuse Audit

| Android Module | Contents | iOS Reuse Strategy |
| :--- | :--- | :--- |
| `:domain` | Pure Kotlin models (`FeatureModels`, `DeviceSnapshots`, `AiFileAgentModels`), `StorageFileClassifier`, `AiActionValidator`, `FolderOrganizerEngine`, `DeviceHealthAnalyzer` | **High reuse potential** (conceptually mirrored 1:1 in Swift now; strong candidate for Kotlin Multiplatform later without changing Android). |
| `:core` | `NuvoraTheme` palettes, `Formatters`, Compose UI components, custom vector icons | **Design tokens reused** (`#8BCF35` / `#A1D94A` lime accent, Light/Dark palettes, typography). UI implemented natively in SwiftUI using SF Symbols. |
| `:data` | `ActivityManager`, `StatFs`, `BatteryManager`, `PackageManager`, `StorageStatsManager`, `DocumentFile`, `SharedStorageScanner`, `AndroidKeyStore`, Room, DataStore | **Platform-specific** — replaced on iOS with `ProcessInfo`, `UIDevice`, `URLResourceKey`, `FileManager` (sandbox + security-scoped `UIDocumentPicker`), `Security` Keychain, `UserDefaults`. |
| `:data/ai` | `GroqAiStorageAssistant` HTTP JSON contract + consent model | **Shared API contract** — implemented cleanly in Swift with `URLSession` + `KeychainSecretStore`. Zero hardcoded API keys. |
| `:features:*` | Jetpack Compose screens & Android ViewModels | **Native SwiftUI views** under `ios/NuvoraBoost/Features/`. |

---

## 3. Kotlin Multiplatform (KMP) Evaluation

- **Verdict**: Keep the existing Android app untouched and ship a **native SwiftUI iOS target** now.
- **Why not convert `:domain` to KMP immediately?** Converting `:domain` requires altering Gradle plugins, target declarations, and adding a macOS CI build matrix. Our Swift `Core/` models mirror the exact `:domain` contracts so they can later be swapped to a KMP `shared` XCFramework with minimal UI churn.

---

## 4. Honest iOS vs Android Platform Capabilities

iOS enforces much stricter sandboxing than Android. Nuvora Boost never fakes unavailable telemetry:

| Feature | Android (`com.nuvora.boost`) | iOS (`com.nuvora.boost.ios`) |
| :--- | :--- | :--- |
| **Total / Free Storage** | `StatFs` | `URLResourceKey.volumeTotalCapacityKey` & `volumeAvailableCapacityForImportantUsageKey` |
| **Shared Storage Scan** | `MANAGE_EXTERNAL_STORAGE` / SAF | **Security-scoped folder picker (`UIDocumentPickerViewController`)** + App Sandbox (`Caches`, `tmp`, `Documents`). No unrestricted filesystem access exists on non-jailbroken iOS. |
| **Photos / Videos** | Excluded from cleanup | Excluded from cleanup by default. |
| **Audio Cleaner** | Full shared storage audio scan | Inspects user-selected folders via Files picker (`MP3`, `M4A`, `AAC`, `WAV`, `FLAC`, `OGG`, `OPUS`, etc.). |
| **Installed Apps Inventory** | `PackageManager` + `StorageStatsManager` | **Not available on iOS** — Apple prohibits third-party apps from enumerating installed apps or reading their cache sizes. Displays honest explanation + link to iOS Settings (`Storage`). |
| **RAM / Memory** | `ActivityManager.MemoryInfo` | `ProcessInfo.processInfo.physicalMemory` + Mach `host_statistics64` / `os_proc_available_memory` (app-accessible headroom). |
| **Battery & Thermal** | `BatteryManager` + `PowerManager` | `UIDevice.current.batteryLevel`, `batteryState`, `ProcessInfo.processInfo.isLowPowerModeEnabled`, and `ProcessInfo.processInfo.thermalState`. Exact battery °C is not exposed by public iOS APIs. |
| **AI Secret Storage** | Android Keystore AES-256-GCM | **iOS Keychain Services** (`kSecClassGenericPassword`, `kSecAttrAccessibleWhenUnlockedThisDeviceOnly`). |
| **Groq AI Assistant** | `HttpURLConnection` | `URLSession` HTTPS POST to `https://api.groq.com/openai/v1/chat/completions` with explicit user consent & zero hardcoded keys. |

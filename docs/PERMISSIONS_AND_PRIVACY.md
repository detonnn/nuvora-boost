# Permissions, Security & Privacy Documentation

Nuvora Boost enforces a strict minimum-permission and local-only privacy architecture. Every permission present in the merged Release `AndroidManifest.xml` has been audited and mapped to an explicit user-facing feature.

---

## 1. Declared Permissions & Feature Justifications

| Permission / Declaration | Protection Level | Required? | Exact Feature Justification | Behavior When Denied |
| :--- | :--- | :--- | :--- | :--- |
| `android.permission.PACKAGE_USAGE_STATS` | AppOps / Special Access (User must toggle manually in Android Settings) | **Optional** | Used exclusively in **App Manager** (`AndroidAppManagerRepository`) to query 7-day foreground screen time (`UsageStatsManager`) and full app+data+cache storage breakdown (`StorageStatsManager`). | App Manager still works cleanly, displaying installed apps with accessible base/split APK file sizes and an optional non-blocking banner to grant Usage Access. |
| `android.permission.REQUEST_DELETE_PACKAGES` | Normal (User confirms every action via system dialog) | Standard | Used exclusively in **App Manager** when the user taps **Uninstall** on a non-system app, launching Android's official system uninstall confirmation prompt (`ACTION_UNINSTALL_PACKAGE` / `ACTION_DELETE`). | No app can ever be uninstalled silently; Android OS handles confirmation or cancellation. |
| `<queries>` (`ACTION_MAIN` + `CATEGORY_LAUNCHER`) | Package Visibility Declaration (Android 11+ / API 30+) | Standard | Allows **App Manager** and **Gaming Mode Quick Launch** to list user-launchable applications without requesting the invasive `QUERY_ALL_PACKAGES` permission. | System apps can still be filtered if visible to the package manager. |
| Storage Access Framework (`ACTION_OPEN_DOCUMENT_TREE`) | User-scoped folder URI grant (no manifest storage permission needed) | **Optional** | Powers **Smart Storage Cleaner** (`SafStorageCleanerRepository`). The user chooses the specific folder (e.g., `Downloads`) via the Android system picker. | Storage overview (`StatFs`) and Nuvora Boost's own cache inspection remain available; folder scanning waits until the user selects a folder. |

---

## 2. Explicitly Prohibited Capabilities (Verified Absent)

Auditing the merged Release manifest (`app/build/intermediates/merged_manifests/release/processReleaseManifest/AndroidManifest.xml`) confirms that Nuvora Boost **does NOT request or include**:

- `android.permission.INTERNET` or `ACCESS_NETWORK_STATE` — **Physically impossible for the app to transmit device telemetry externally.**
- Root (`su`) shell execution.
- `AccessibilityService` automation (never scrapes or auto-clicks Android Settings buttons).
- `DeviceAdminReceiver` / Device Administrator privileges.
- `MANAGE_EXTERNAL_STORAGE` / `READ_EXTERNAL_STORAGE` / `WRITE_EXTERNAL_STORAGE`.
- `QUERY_ALL_PACKAGES`.
- `WAKE_LOCK` or `FOREGROUND_SERVICE`.
- Location (`ACCESS_FINE_LOCATION` / `ACCESS_COARSE_LOCATION`), Contacts, SMS, Call Logs, Camera, or Microphone.
- Third-party advertising, crash-reporting, or analytics SDKs.

---

## 3. File Deletion Safety Guarantees

1. **Zero Automatic Deletion:** Scanning a folder in Smart Storage Cleaner never pre-selects user files for deletion.
2. **Media Guard on Helper Selection:** The *"Select Safe Temporary Only"* helper strictly filters for recognized temporary residual extensions (`.tmp`, `.temp`, `.crdownload`, `.part`, `.log`, `.bak`, `thumbs.db`, `.exo`) and explicitly excludes `image/*` and `video/*` MIME types.
3. **Mandatory Confirmation Screen:** Before any `DocumentFile.delete()` call executes, the user is routed to a dedicated **Confirm File Deletion** screen listing every file name, relative path, byte size, and cumulative space to be freed.
4. **Honest Cache Scope:** Android 10+ sandboxes third-party `/data/data/<pkg>/cache` and `/Android/data/<pkg>/cache` directories. Nuvora Boost never claims universal one-tap third-party cache wiping; instead, App Manager provides direct one-tap links (`ACTION_APPLICATION_DETAILS_SETTINGS`) to each app's system storage page when manual per-app cache clearing is desired.

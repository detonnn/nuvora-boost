package com.nuvora.boost.data.apps

import android.app.AppOpsManager
import android.app.usage.StorageStatsManager
import android.app.usage.UsageStats
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import android.os.Process
import android.os.storage.StorageManager
import com.nuvora.boost.core.util.DispatcherProvider
import com.nuvora.boost.domain.model.InstalledAppItem
import com.nuvora.boost.domain.repository.AppManagerRepository
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File

class AndroidAppManagerRepository(
    private val appContext: Context,
    private val dispatchers: DispatcherProvider
) : AppManagerRepository {

    override fun hasUsageStatsPermission(): Boolean {
        val appOps = appContext.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager
            ?: return false
        val mode = appOps.unsafeCheckOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS,
            Process.myUid(),
            appContext.packageName
        )
        return mode == AppOpsManager.MODE_ALLOWED
    }

    override suspend fun getInstalledApps(includeSystemApps: Boolean): List<InstalledAppItem> =
        withContext(dispatchers.io) {
            val pm = appContext.packageManager
            val hasUsageAccess = hasUsageStatsPermission()
            val usageByPkg = if (hasUsageAccess) queryRecentUsageMap() else emptyMap()
            val storageStatsManager = if (hasUsageAccess) {
                appContext.getSystemService(Context.STORAGE_STATS_SERVICE) as? StorageStatsManager
            } else {
                null
            }

            // Respects Android 11+ package visibility via <queries> launcher intent
            val launcherIntent = Intent(Intent.ACTION_MAIN, null).apply {
                addCategory(Intent.CATEGORY_LAUNCHER)
            }
            val visiblePackages = mutableMapOf<String, PackageInfo>()

            runCatching {
                val activities = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pm.queryIntentActivities(
                        launcherIntent,
                        PackageManager.ResolveInfoFlags.of(0L)
                    )
                } else {
                    @Suppress("DEPRECATION")
                    pm.queryIntentActivities(launcherIntent, 0)
                }
                for (resolveInfo in activities) {
                    val pkgName = resolveInfo.activityInfo?.packageName ?: continue
                    if (pkgName == appContext.packageName) continue
                    if (!visiblePackages.containsKey(pkgName)) {
                        getPackageInfoSafely(pm, pkgName)?.let { visiblePackages[pkgName] = it }
                    }
                }
            }

            // Also include any visible installed packages returned on Android 10 or within visibility rules
            runCatching {
                val installed = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pm.getInstalledPackages(PackageManager.PackageInfoFlags.of(0L))
                } else {
                    @Suppress("DEPRECATION")
                    pm.getInstalledPackages(0)
                }
                for (pkgInfo in installed) {
                    val pkgName = pkgInfo.packageName ?: continue
                    if (pkgName == appContext.packageName) continue
                    visiblePackages.putIfAbsent(pkgName, pkgInfo)
                }
            }

            val items = ArrayList<InstalledAppItem>(visiblePackages.size)
            for ((pkgName, pkgInfo) in visiblePackages) {
                currentCoroutineContext().ensureActive()
                val appInfo = pkgInfo.applicationInfo ?: continue
                val isSystem = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0 &&
                    (appInfo.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0

                if (!includeSystemApps && isSystem) continue

                val label = runCatching {
                    pm.getApplicationLabel(appInfo).toString().ifBlank { pkgName }
                }.getOrDefault(pkgName)

                val apkSize = computeAccessibleApkBytes(appInfo)
                var totalAuthorizedBytes: Long? = null
                var cacheBytes: Long? = null

                if (storageStatsManager != null) {
                    runCatching {
                        val uuid = appInfo.storageUuid ?: StorageManager.UUID_DEFAULT
                        val stats = storageStatsManager.queryStatsForPackage(
                            uuid,
                            pkgName,
                            Process.myUserHandle()
                        )
                        totalAuthorizedBytes = stats.appBytes + stats.dataBytes
                        cacheBytes = stats.cacheBytes
                    }
                }

                val usage = usageByPkg[pkgName]

                items += InstalledAppItem(
                    appName = label,
                    packageName = pkgName,
                    versionName = pkgInfo.versionName ?: "1.0",
                    isSystemApp = isSystem,
                    apkSizeBytes = apkSize,
                    totalAuthorizedSizeBytes = totalAuthorizedBytes,
                    cacheSizeBytes = cacheBytes,
                    lastTimeUsedMillis = usage?.lastTimeUsed?.takeIf { it > 0L },
                    foregroundTimeLast7DaysMillis = usage?.totalTimeInForeground?.takeIf { it > 0L },
                    firstInstallTimeMillis = pkgInfo.firstInstallTime,
                    lastUpdateTimeMillis = pkgInfo.lastUpdateTime
                )
            }

            items.sortedByDescending { it.totalAuthorizedSizeBytes ?: it.apkSizeBytes }
        }

    private fun getPackageInfoSafely(pm: PackageManager, packageName: String): PackageInfo? = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0L))
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageInfo(packageName, 0)
        }
    }.getOrNull()

    private fun computeAccessibleApkBytes(appInfo: ApplicationInfo): Long {
        var total = 0L
        appInfo.sourceDir?.let { path ->
            total += runCatching { File(path).length() }.getOrDefault(0L)
        }
        appInfo.splitSourceDirs?.forEach { splitPath ->
            total += runCatching { File(splitPath).length() }.getOrDefault(0L)
        }
        return total
    }

    private fun queryRecentUsageMap(): Map<String, UsageStats> = runCatching {
        val usm = appContext.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
            ?: return@runCatching emptyMap()
        val end = System.currentTimeMillis()
        val start = end - 7L * 24L * 60L * 60L * 1000L // Last 7 days
        usm.queryAndAggregateUsageStats(start, end)
    }.getOrDefault(emptyMap())
}

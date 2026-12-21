package com.nuvora.boost

import android.app.Application
import com.nuvora.boost.core.ui.components.AppIconCache
import com.nuvora.boost.core.util.DefaultDispatcherProvider
import com.nuvora.boost.data.ai.GroqAiStorageAssistant
import com.nuvora.boost.data.ai.SecureAiKeyStore
import com.nuvora.boost.data.apps.AndroidAppManagerRepository
import com.nuvora.boost.data.device.AndroidDeviceProfileProvider
import com.nuvora.boost.data.history.RoomHistoryRepository
import com.nuvora.boost.data.monitor.AndroidBatteryRepository
import com.nuvora.boost.data.monitor.AndroidDeviceMonitorRepository
import com.nuvora.boost.data.monitor.AndroidDeviceRepository
import com.nuvora.boost.data.monitor.AndroidMemoryRepository
import com.nuvora.boost.data.monitor.AndroidStorageRepository
import com.nuvora.boost.data.monitor.AndroidThermalRepository
import com.nuvora.boost.domain.ai.AiStorageAssistant
import com.nuvora.boost.domain.repository.BatteryRepository
import com.nuvora.boost.domain.repository.DeviceRepository
import com.nuvora.boost.domain.repository.MemoryRepository
import com.nuvora.boost.domain.repository.StorageRepository
import com.nuvora.boost.domain.repository.ThermalRepository
import com.nuvora.boost.data.settings.PreferencesSettingsRepository
import com.nuvora.boost.data.storage.SafStorageCleanerRepository
import com.nuvora.boost.domain.analyzer.DeviceHealthAnalyzer
import com.nuvora.boost.domain.repository.AppManagerRepository
import com.nuvora.boost.domain.repository.DeviceMonitorRepository
import com.nuvora.boost.domain.repository.HistoryRepository
import com.nuvora.boost.domain.repository.SettingsRepository
import com.nuvora.boost.domain.repository.StorageCleanerRepository

class AppContainer(application: Application) {
    val dispatchers = DefaultDispatcherProvider
    val analyzer = DeviceHealthAnalyzer()

    val settingsRepository: SettingsRepository by lazy {
        PreferencesSettingsRepository(application.applicationContext)
    }

    val historyRepository: HistoryRepository by lazy {
        RoomHistoryRepository.create(application.applicationContext, dispatchers)
    }

    val memoryRepository: MemoryRepository by lazy {
        AndroidMemoryRepository(application.applicationContext, dispatchers)
    }
    val storageRepository: StorageRepository by lazy { AndroidStorageRepository(dispatchers) }
    val batteryRepository: BatteryRepository by lazy {
        AndroidBatteryRepository(application.applicationContext, dispatchers)
    }
    val thermalRepository: ThermalRepository by lazy {
        AndroidThermalRepository(application.applicationContext, dispatchers)
    }
    val deviceRepository: DeviceRepository by lazy { AndroidDeviceRepository() }

    val monitorRepository: DeviceMonitorRepository by lazy {
        AndroidDeviceMonitorRepository(
            appContext = application.applicationContext,
            memoryRepository = memoryRepository,
            storageRepository = storageRepository,
            batteryRepository = batteryRepository,
            thermalRepository = thermalRepository,
            deviceRepository = deviceRepository,
            analyzer = analyzer,
            dispatchers = dispatchers
        )
    }

    val deviceProfileProvider: AndroidDeviceProfileProvider by lazy {
        AndroidDeviceProfileProvider(application.applicationContext)
    }

    val storageCleanerRepository: StorageCleanerRepository by lazy {
        SafStorageCleanerRepository(
            appContext = application.applicationContext,
            monitorRepository = monitorRepository,
            dispatchers = dispatchers,
            deviceProfileProvider = deviceProfileProvider
        )
    }

    val appManagerRepository: AppManagerRepository by lazy {
        AndroidAppManagerRepository(
            appContext = application.applicationContext,
            dispatchers = dispatchers
        )
    }

    val aiKeyStore: SecureAiKeyStore by lazy {
        SecureAiKeyStore(application.applicationContext)
    }

    val aiStorageAssistant: AiStorageAssistant by lazy {
        GroqAiStorageAssistant(
            keyStore = aiKeyStore,
            dispatchers = dispatchers
        )
    }
}

class NuvoraApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= TRIM_MEMORY_UI_HIDDEN || level >= TRIM_MEMORY_BACKGROUND) {
            AppIconCache.clear()
        }
    }

    override fun onLowMemory() {
        super.onLowMemory()
        AppIconCache.clear()
    }
}

package com.nuvora.boost.domain.device

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UniversalDeviceProfileTest {

    @Test
    fun `detects all major Android OEM families accurately`() {
        assertEquals(OemSkinFamily.SAMSUNG_ONE_UI, DeviceProfileClassifier.detectOemFamily("samsung", "samsung"))
        assertEquals(OemSkinFamily.XIAOMI_HYPEROS_MIUI, DeviceProfileClassifier.detectOemFamily("Xiaomi", "Redmi"))
        assertEquals(OemSkinFamily.XIAOMI_HYPEROS_MIUI, DeviceProfileClassifier.detectOemFamily("Xiaomi", "POCO"))
        assertEquals(OemSkinFamily.OPPO_COLOROS, DeviceProfileClassifier.detectOemFamily("OPPO", "OPPO"))
        assertEquals(OemSkinFamily.REALME_UI, DeviceProfileClassifier.detectOemFamily("realme", "realme"))
        assertEquals(OemSkinFamily.VIVO_FUNTOUCH_ORIGIN, DeviceProfileClassifier.detectOemFamily("vivo", "iQOO"))
        assertEquals(OemSkinFamily.ONEPLUS_OXYGENOS, DeviceProfileClassifier.detectOemFamily("OnePlus", "OnePlus"))
        assertEquals(OemSkinFamily.GOOGLE_PIXEL, DeviceProfileClassifier.detectOemFamily("Google", "google"))
        assertEquals(OemSkinFamily.GENERIC_AOSP, DeviceProfileClassifier.detectOemFamily("Motorola", "motorola"))
    }

    @Test
    fun `classifies memory tiers and scales scanner limits dynamically`() {
        val gb = 1024L * 1024L * 1024L
        val low = DeviceProfileClassifier.classifyMemoryTier(2 * gb)
        val entry = DeviceProfileClassifier.classifyMemoryTier(4 * gb)
        val mid = DeviceProfileClassifier.classifyMemoryTier(8 * gb)
        val flagship = DeviceProfileClassifier.classifyMemoryTier(12 * gb)

        assertEquals(DeviceMemoryTier.LOW_RAM, low)
        assertEquals(DeviceMemoryTier.ENTRY, entry)
        assertEquals(DeviceMemoryTier.MID_RANGE, mid)
        assertEquals(DeviceMemoryTier.FLAGSHIP, flagship)
        assertTrue(low.recommendedHashConcurrency < flagship.recommendedHashConcurrency)
        assertTrue(low.recommendedMaxScanFiles < flagship.recommendedMaxScanFiles)
    }

    @Test
    fun `classifies screen form factors across phones tablets and foldables`() {
        assertEquals(ScreenFormFactor.COMPACT_PHONE, DeviceProfileClassifier.classifyScreenFormFactor(320, 320))
        assertEquals(ScreenFormFactor.STANDARD_PHONE, DeviceProfileClassifier.classifyScreenFormFactor(360, 390))
        assertEquals(ScreenFormFactor.LARGE_PHONE, DeviceProfileClassifier.classifyScreenFormFactor(412, 440))
        assertEquals(ScreenFormFactor.TABLET_OR_FOLDABLE, DeviceProfileClassifier.classifyScreenFormFactor(720, 800))
    }

    @Test
    fun `evaluates API 29 vs API 30+ capabilities accurately`() {
        val api29Granted = DeviceProfileClassifier.evaluateCapabilities(
            sdkInt = 29,
            hasAllFilesAccess = false,
            hasLegacyStoragePermission = true,
            hasUsageStatsPermission = false,
            hasThermalHal = false,
            hasBatteryTempSensor = true
        )
        assertEquals(
            FeatureSupportStatus.PARTIALLY_SUPPORTED,
            api29Granted.first { it.feature == NuvoraFeatureKey.FULL_SHARED_STORAGE_SCAN }.status
        )
        assertEquals(
            FeatureSupportStatus.PERMISSION_REQUIRED,
            api29Granted.first { it.feature == NuvoraFeatureKey.APP_STORAGE_STATS }.status
        )
        assertEquals(
            FeatureSupportStatus.PARTIALLY_SUPPORTED,
            api29Granted.first { it.feature == NuvoraFeatureKey.THERMAL_HAL }.status
        )

        val api34Granted = DeviceProfileClassifier.evaluateCapabilities(
            sdkInt = 34,
            hasAllFilesAccess = true,
            hasLegacyStoragePermission = false,
            hasUsageStatsPermission = true,
            hasThermalHal = true,
            hasBatteryTempSensor = true
        )
        assertEquals(
            FeatureSupportStatus.SUPPORTED,
            api34Granted.first { it.feature == NuvoraFeatureKey.FULL_SHARED_STORAGE_SCAN }.status
        )
        assertEquals(
            FeatureSupportStatus.SUPPORTED,
            api34Granted.first { it.feature == NuvoraFeatureKey.APP_STORAGE_STATS }.status
        )
    }
}

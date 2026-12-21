package com.nuvora.boost.domain.analyzer

import com.nuvora.boost.domain.ai.AiConsentState
import com.nuvora.boost.domain.ai.LocalOfflineAiStorageAssistant
import com.nuvora.boost.domain.model.ScannableFileItem
import com.nuvora.boost.domain.model.StorageFileCategory
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FullStorageScannerClassifierTest {

    @Test
    fun `strictly excludes images videos and thumbnail directories`() {
        assertTrue(StorageFileClassifier.isExcludedImageOrVideo("IMG_20261221.jpg", "image/jpeg"))
        assertTrue(StorageFileClassifier.isExcludedImageOrVideo("clip.mp4", null))
        assertTrue(StorageFileClassifier.isExcludedImageOrVideo("photo.heic", null))
        assertTrue(StorageFileClassifier.isExcludedImageOrVideo("movie.mkv", null))
        assertTrue(StorageFileClassifier.isExcludedImageOrVideo("unknown_ext.bin", "image/webp"))
        assertTrue(StorageFileClassifier.isExcludedMediaDirectory("DCIM", isTopLevel = true))
        assertTrue(StorageFileClassifier.isExcludedMediaDirectory("Pictures", isTopLevel = true))
        assertTrue(StorageFileClassifier.isExcludedMediaDirectory(".thumbnails", isTopLevel = false))
        assertFalse(StorageFileClassifier.isExcludedImageOrVideo("report.pdf", "application/pdf"))
        assertFalse(StorageFileClassifier.isExcludedImageOrVideo("app.apk", "application/vnd.android.package-archive"))
    }

    @Test
    fun `identifies protected Android data obb and system paths`() {
        assertTrue(StorageFileClassifier.isProtectedPath("Android/data/com.example/files/db.sqlite"))
        assertTrue(StorageFileClassifier.isProtectedPath("Android/obb/com.game/main.obb"))
        assertTrue(StorageFileClassifier.isProtectedPath("/data/data/com.other/cache"))
        assertTrue(StorageFileClassifier.isProtectedPath("/system/app/SystemUI.apk"))
        assertFalse(StorageFileClassifier.isProtectedPath("Download/installer.apk"))
        assertFalse(StorageFileClassifier.isProtectedPath("Documents/notes.pdf"))
    }

    @Test
    fun `classifies apk archive document old download and residual files`() {
        val now = 100L * 24L * 60L * 60L * 1000L
        val oldTime = now - (45L * 24L * 60L * 60L * 1000L)

        val apkCats = StorageFileClassifier.classifyFile("0", "Download/app.apk", "app.apk", 60_000_000L, oldTime, 50_000_000L, now)
        assertTrue(StorageFileCategory.APK_INSTALLER in apkCats)
        assertTrue(StorageFileCategory.LARGE_FILE in apkCats)
        assertTrue(StorageFileCategory.OLD_DOWNLOAD in apkCats)

        val archiveCats = StorageFileClassifier.classifyFile("0", "Download/backup.zip", "backup.zip", 10_000L, now, 50_000_000L, now)
        assertTrue(StorageFileCategory.ARCHIVE in archiveCats)
        assertFalse(StorageFileCategory.OLD_DOWNLOAD in archiveCats)

        val docCats = StorageFileClassifier.classifyFile("0", "Documents/thesis.pdf", "thesis.pdf", 2_000_000L, now, 50_000_000L, now)
        assertTrue(StorageFileCategory.DOCUMENT in docCats)

        val residualCats = StorageFileClassifier.classifyFile("0", "SomeApp/logs/error.log", "error.log", 5_000L, now, 50_000_000L, now)
        assertTrue(StorageFileCategory.APP_RESIDUAL in residualCats)
        assertTrue(StorageFileCategory.TEMPORARY in residualCats)
    }

    @Test
    fun `duplicate detector skips images and videos even with matching size`() {
        val img1 = ScannableFileItem("file:///a.jpg", "a.jpg", "DCIM/a.jpg", 10_000L, 1L, "image/jpeg", emptySet())
        val img2 = ScannableFileItem("file:///b.jpg", "b.jpg", "DCIM/b.jpg", 10_000L, 2L, "image/jpeg", emptySet())
        var hashCalls = 0
        val (_, redundant) = StorageFileClassifier.attachDuplicates(
            rawItems = listOf(img1, img2),
            hashProvider = {
                hashCalls++
                "should_not_be_called"
            }
        )
        assertEquals(0, hashCalls)
        assertEquals(0L, redundant)
    }

    @Test
    fun `offline AI assistant stub reports unavailable and never throws unexpectedly`() = runTest {
        val stub = LocalOfflineAiStorageAssistant()
        assertFalse(stub.getCapability().isAvailable)
        val item = ScannableFileItem("file:///x.bin", "x.bin", "Download/x.bin", 1024L, 1L, null, emptySet())
        val res = stub.explainFile(item, AiConsentState())
        assertTrue(res.isFailure)
    }
}

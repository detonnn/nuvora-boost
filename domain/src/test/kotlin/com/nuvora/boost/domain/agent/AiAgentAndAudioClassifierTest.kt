package com.nuvora.boost.domain.agent

import com.nuvora.boost.domain.analyzer.StorageFileClassifier
import com.nuvora.boost.domain.model.ScannableFileItem
import com.nuvora.boost.domain.model.StorageFileCategory
import com.nuvora.boost.domain.model.StorageScanMode
import com.nuvora.boost.domain.model.StorageScanResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AiAgentAndAudioClassifierTest {

    private val now = 100L * 24L * 60L * 60L * 1000L
    private val oldTime = now - 45L * 24L * 60L * 60L * 1000L

    @Test
    fun `audio files are never excluded as image or video and get proper audio categories`() {
        val exts = listOf("mp3", "m4a", "aac", "wav", "flac", "ogg", "opus", "wma", "amr", "midi")
        exts.forEach { ext ->
            assertFalse("Expected .$ext NOT excluded", StorageFileClassifier.isExcludedImageOrVideo("track.$ext"))
            assertTrue("Expected .$ext recognized as audio", StorageFileClassifier.isAudioFile("track.$ext"))
        }

        val oldDlAudio = StorageFileClassifier.classifyFile("0", "Download/song.mp3", "song.mp3", 5_000_000L, oldTime, 50_000_000L, now, "audio/mpeg")
        assertTrue(StorageFileCategory.AUDIO_DOWNLOADED in oldDlAudio)
        assertTrue(StorageFileCategory.AUDIO_OLD_DOWNLOAD in oldDlAudio)

        val personalAudio = StorageFileClassifier.classifyFile("0", "Recordings/voice1.m4a", "voice1.m4a", 1_000_000L, oldTime, 50_000_000L, now, "audio/mp4")
        assertTrue(StorageFileCategory.AUDIO_OTHER in personalAudio)
        assertTrue(StorageFileClassifier.isPersonalAudioPath("Recordings/voice1.m4a"))
    }

    @Test
    fun `duplicate detector tags duplicate audio files with AUDIO_DUPLICATE`() {
        val a1 = ScannableFileItem("file:///Download/a.mp3", "a.mp3", "Download/a.mp3", 50_000L, 1L, "audio/mpeg", setOf(StorageFileCategory.AUDIO_DOWNLOADED), fileId = "f_1")
        val a2 = ScannableFileItem("file:///Download/a_copy.mp3", "a_copy.mp3", "Download/a_copy.mp3", 50_000L, 2L, "audio/mpeg", setOf(StorageFileCategory.AUDIO_DOWNLOADED), fileId = "f_2")
        val (enriched, redundant) = StorageFileClassifier.attachDuplicates(listOf(a1, a2)) { "same_hash_123456" }
        assertEquals(50_000L, redundant)
        assertTrue(enriched.all { StorageFileCategory.AUDIO_DUPLICATE in it.categories })
    }

    @Test
    fun `validator rejects invented fileIds stale sizes traversal paths and media files`() {
        val apk = ScannableFileItem("file:///Download/app.apk", "app.apk", "Download/app.apk", 20_000_000L, 1000L, null, setOf(StorageFileCategory.APK_INSTALLER), fileId = "f_apk")
        val photo = ScannableFileItem("file:///DCIM/pic.jpg", "pic.jpg", "DCIM/pic.jpg", 3_000_000L, 2000L, "image/jpeg", emptySet(), fileId = "f_img")
        val scan = StorageScanResult("Shared", "file:///", 2, 23_000_000L, listOf(apk, photo), 0, 0, 0, 0, now, scanMode = StorageScanMode.FULL_SHARED_STORAGE)

        val rawPlan = AgentActionPlan(
            planId = "p1",
            title = "Test",
            summary = "Test",
            actions = listOf(
                // Invented fileId -> MUST reject
                AgentProposedAction("a1", AgentActionType.DELETE_FILE, "f_fake", "Download/fake.apk", sizeBytes = 418_000_000L, reason = "fake", riskLevel = AgentRiskLevel.HIGH),
                // Stale size mismatch -> MUST reject
                AgentProposedAction("a2", AgentActionType.DELETE_FILE, "f_apk", "Download/app.apk", sizeBytes = 99_999L, reason = "stale", riskLevel = AgentRiskLevel.MEDIUM),
                // Protected photo -> MUST reject
                AgentProposedAction("a3", AgentActionType.DELETE_FILE, "f_img", "DCIM/pic.jpg", sizeBytes = 3_000_000L, reason = "img", riskLevel = AgentRiskLevel.HIGH),
                // Path traversal -> MUST reject
                AgentProposedAction("a4", AgentActionType.MOVE_FILE, "f_apk", "Download/app.apk", destinationFolderRelativePath = "../system", reason = "evil", riskLevel = AgentRiskLevel.HIGH),
                // Valid action -> MUST accept
                AgentProposedAction("a5", AgentActionType.DELETE_FILE, "f_apk", "Download/app.apk", sizeBytes = 20_000_000L, lastModifiedMillis = 1000L, reason = "ok", riskLevel = AgentRiskLevel.MEDIUM)
            )
        )

        val validated = AiActionValidator.validatePlan(rawPlan, scan)
        assertEquals(1, validated.actions.size)
        assertEquals("a5", validated.actions.first().actionId)
        assertEquals(4, validated.rejectedReasons.size)
    }

    @Test
    fun `validator resolves filename collisions safely`() {
        val f1 = ScannableFileItem("file:///Download/a.apk", "a.apk", "Download/a.apk", 10_000L, 1L, null, setOf(StorageFileCategory.APK_INSTALLER), fileId = "f_1")
        val existing = ScannableFileItem("file:///Download/Installers/a.apk", "a.apk", "Download/Installers/a.apk", 10_000L, 1L, null, setOf(StorageFileCategory.APK_INSTALLER), fileId = "f_2")
        val scan = StorageScanResult("Shared", "file:///", 2, 20_000L, listOf(f1, existing), 0, 0, 0, 0, now)

        val plan = AgentActionPlan(
            planId = "p2",
            title = "Move",
            summary = "Move",
            actions = listOf(
                AgentProposedAction("m1", AgentActionType.MOVE_FILE, "f_1", "Download/a.apk", targetName = "a.apk", destinationFolderRelativePath = "Download/Installers", sizeBytes = 10_000L, reason = "org", riskLevel = AgentRiskLevel.MEDIUM)
            )
        )
        val validated = AiActionValidator.validatePlan(plan, scan)
        assertEquals(1, validated.actions.size)
        assertNotNull(validated.actions.first().collisionResolvedName)
        assertEquals("a (1).apk", validated.actions.first().collisionResolvedName)
    }

    @Test
    fun `indonesian prompt builds real validated plans and consistent overview metrics`() {
        val emptyDir = ScannableFileItem("file:///EmptyDir", "EmptyDir", "EmptyDir", 0L, 1L, "inode/directory", setOf(StorageFileCategory.EMPTY_DIRECTORY), isDirectory = true, fileId = "f_dir")
        val apk = ScannableFileItem("file:///Download/old.apk", "old.apk", "Download/old.apk", 12_000_000L, oldTime, null, setOf(StorageFileCategory.APK_INSTALLER, StorageFileCategory.DOWNLOAD), fileId = "f_apk")
        val scan = StorageScanResult("Shared", "file:///", 1, 12_000_000L, listOf(emptyDir, apk), 0, 12_000_000L, 0, 0, now)

        val overview = FolderOrganizerEngine.computeOverview(scan)
        assertEquals(1, overview.emptyFoldersCount)
        assertEquals(12_000_000L, overview.recoverableBytes)

        val emptyPlan = FolderOrganizerEngine.buildPlanForIntent("Cari folder kosong", scan)
        assertEquals(1, emptyPlan.actions.size)
        assertEquals(AgentActionType.DELETE_EMPTY_FOLDER, emptyPlan.actions.first().type)

        val orgPlan = FolderOrganizerEngine.buildPlanForIntent("Rapihin folder Downloads", scan)
        assertTrue(orgPlan.actions.any { it.type == AgentActionType.CREATE_FOLDER && it.destinationFolderRelativePath == "Download/Installers" })
        assertTrue(orgPlan.actions.any { it.type == AgentActionType.MOVE_FILE && it.fileId == "f_apk" })
    }
}

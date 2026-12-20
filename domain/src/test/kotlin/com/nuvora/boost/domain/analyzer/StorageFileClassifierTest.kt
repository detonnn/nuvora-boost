package com.nuvora.boost.domain.analyzer

import com.nuvora.boost.domain.model.ScannableFileItem
import com.nuvora.boost.domain.model.StorageFileCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StorageFileClassifierTest {

    @Test
    fun `identifies temporary filenames without flagging user photos or documents`() {
        assertTrue(StorageFileClassifier.isTemporaryFileName("update.apk.crdownload"))
        assertTrue(StorageFileClassifier.isTemporaryFileName("crash_dump.tmp"))
        assertTrue(StorageFileClassifier.isTemporaryFileName("thumbs.db"))
        assertFalse(StorageFileClassifier.isTemporaryFileName("IMG_20261220.jpg"))
        assertFalse(StorageFileClassifier.isTemporaryFileName("Thesis_Final.pdf"))
    }

    @Test
    fun `attachDuplicates groups only matching size and matching content hashes`() {
        val f1 = ScannableFileItem("content://1", "a.bin", "Download/a.bin", 10_000L, 1L, null, emptySet())
        val f2 = ScannableFileItem("content://2", "a_copy.bin", "Download/a_copy.bin", 10_000L, 2L, null, emptySet())
        val f3 = ScannableFileItem("content://3", "different.bin", "Download/different.bin", 10_000L, 3L, null, emptySet())
        val f4 = ScannableFileItem("content://4", "unique_size.bin", "Download/unique_size.bin", 25_000L, 4L, null, emptySet())

        val hashes = mapOf(
            "content://1" to "sha256_same_hash_123456",
            "content://2" to "sha256_same_hash_123456",
            "content://3" to "sha256_other_hash_999999"
        )

        val (enriched, redundantBytes) = StorageFileClassifier.attachDuplicates(
            rawItems = listOf(f1, f2, f3, f4),
            hashProvider = { hashes[it.uriString] }
        )

        assertEquals(10_000L, redundantBytes)
        val dups = enriched.filter { StorageFileCategory.DUPLICATE in it.categories }
        assertEquals(2, dups.size)
        assertTrue(dups.any { it.uriString == "content://1" })
        assertTrue(dups.any { it.uriString == "content://2" })
    }
}

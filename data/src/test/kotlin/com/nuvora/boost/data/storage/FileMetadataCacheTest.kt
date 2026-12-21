package com.nuvora.boost.data.storage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FileMetadataCacheTest {

    @Test
    fun `returns cached hash only when size and modified time match`() {
        val cache = FileMetadataCache(maxEntries = 2)
        cache.put("/storage/emulated/0/Download/a.zip", 1024L, 5000L, "abc123")

        assertEquals("abc123", cache.getIfValid("/storage/emulated/0/Download/a.zip", 1024L, 5000L))
        assertNull(cache.getIfValid("/storage/emulated/0/Download/a.zip", 2048L, 5000L))
        assertNull(cache.getIfValid("/storage/emulated/0/Download/a.zip", 1024L, 9999L))
    }

    @Test
    fun `evicts oldest entry when maxEntries exceeded`() {
        val cache = FileMetadataCache(maxEntries = 2)
        cache.put("/a", 10L, 1L, "h1")
        cache.put("/b", 20L, 2L, "h2")
        cache.put("/c", 30L, 3L, "h3")

        assertEquals(2, cache.size())
        assertNull(cache.getIfValid("/a", 10L, 1L))
        assertEquals("h2", cache.getIfValid("/b", 20L, 2L))
        assertEquals("h3", cache.getIfValid("/c", 30L, 3L))
    }
}

package com.nuvora.boost.data.storage

/**
 * Memory-bounded LRU cache mapping canonical file path to its last verified metadata signature
 * and streaming SHA-256 hash. Prevents repeated expensive I/O hashing on low-end eMMC storage.
 */
class FileMetadataCache(
    private val maxEntries: Int = 2_000
) {
    data class Entry(
        val sizeBytes: Long,
        val lastModifiedMillis: Long,
        val sha256: String
    )

    private val lock = Any()
    private val cache = object : LinkedHashMap<String, Entry>(256, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Entry>?): Boolean {
            return size > maxEntries
        }
    }

    fun getIfValid(path: String, sizeBytes: Long, lastModifiedMillis: Long): String? = synchronized(lock) {
        val entry = cache[path] ?: return null
        return if (entry.sizeBytes == sizeBytes && entry.lastModifiedMillis == lastModifiedMillis) {
            entry.sha256
        } else {
            cache.remove(path)
            null
        }
    }

    fun put(path: String, sizeBytes: Long, lastModifiedMillis: Long, sha256: String) = synchronized(lock) {
        cache[path] = Entry(sizeBytes = sizeBytes, lastModifiedMillis = lastModifiedMillis, sha256 = sha256)
    }

    fun clear() = synchronized(lock) {
        cache.clear()
    }

    fun size(): Int = synchronized(lock) {
        cache.size
    }
}

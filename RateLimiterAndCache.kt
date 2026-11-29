package com.tmmdroid.ultimate.core.scraper

import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ScraperRateLimiter @Inject constructor() {
    private val hostLocks = ConcurrentHashMap<String, Mutex>()
    private val lastRequestMs = ConcurrentHashMap<String, Long>()

    suspend fun <T> throttle(hostKey: String, minIntervalMs: Long = 260L, block: suspend () -> T): T {
        val mutex = hostLocks.getOrPut(hostKey) { Mutex() }
        mutex.withLock {
            val now = System.currentTimeMillis()
            val last = lastRequestMs[hostKey] ?: 0L
            val wait = minIntervalMs - (now - last)
            if (wait > 0) delay(wait)
            lastRequestMs[hostKey] = System.currentTimeMillis()
        }
        return block()
    }
}

@Singleton
class ScraperResponseCache @Inject constructor() {
    private data class CacheEntry(val payload: String, val expiresAtMs: Long)
    private val map = ConcurrentHashMap<String, CacheEntry>()

    fun get(key: String): String? {
        val entry = map[key] ?: return null
        if (System.currentTimeMillis() > entry.expiresAtMs) {
            map.remove(key)
            return null
        }
        return entry.payload
    }

    fun put(key: String, payload: String, ttlMs: Long = 6 * 60 * 60 * 1000L) {
        if (map.size > 500) map.clear()
        map[key] = CacheEntry(payload, System.currentTimeMillis() + ttlMs)
    }
}

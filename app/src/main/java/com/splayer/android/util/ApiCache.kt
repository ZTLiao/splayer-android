package com.splayer.android.util

import android.content.Context
import android.util.Log
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * API 响应磁盘缓存。
 *
 * 参考 SPlayer 的 getCacheData 策略：带 TTL 的接口缓存，命中直接返回，
 * 避免每次冷启动/进入首页都重复请求全部接口。过期数据不立即删除，
 * 网络失败时作为 stale 兜底，保证首页离线也能展示。
 */
class ApiCache(context: Context) {

    data class Stats(val count: Int, val expiredCount: Int, val sizeBytes: Long)

    private data class Entry(val expire: Long, val fileName: String)
    private val dir = File(context.applicationContext.filesDir, "api-cache").also {
        runCatching { if (!it.exists()) it.mkdirs() }
    }

    // key -> 缓存文件信息（含已过期的，用于 stale 降级）
    private val index = ConcurrentHashMap<String, Entry>()

    init {
        runCatching {
            dir.listFiles()?.forEach { file ->
                val name = file.name.removeSuffix(".json")
                val parts = name.split("~", limit = 2)
                if (parts.size == 2) {
                    val expire = parts[0].toLongOrNull() ?: return@forEach
                    index[parts[1]] = Entry(expire, file.name)
                }
            }
        }
    }

    /** 读取未过期缓存；未命中或过期返回 null。 */
    fun get(key: String): String? {
        val entry = index[key] ?: return null
        if (entry.expire <= System.currentTimeMillis()) return null
        return read(entry)
    }

    /** 读取缓存（含过期），网络失败时降级使用。 */
    fun getStale(key: String): String? = index[key]?.let { read(it) }

    private fun read(entry: Entry): String? =
        runCatching { File(dir, entry.fileName).readText(Charsets.UTF_8) }.getOrNull()

    /** 写入缓存，ttlMs 为有效期。 */
    fun put(key: String, json: String, ttlMs: Long) {
        val expire = System.currentTimeMillis() + ttlMs
        val fileName = "$expire~${sanitize(key)}.json"
        runCatching {
            val tmp = File(dir, "$fileName.tmp")
            tmp.writeText(json, Charsets.UTF_8)
            val target = File(dir, fileName)
            // 删除旧文件
            index[key]?.fileName?.let { old -> if (old != fileName) runCatching { File(dir, old).delete() } }
            runCatching { target.delete() }
            tmp.renameTo(target)
            index[key] = Entry(expire, fileName)
        }.onFailure { Log.w("ApiCache", "写入缓存失败: $key", it) }
    }

    /** 缓存条目数、过期条目数与总占用，供设置页展示。 */
    fun stats(): Stats {
        val now = System.currentTimeMillis()
        val entries = index.values.toList()
        return Stats(
            count = entries.size,
            expiredCount = entries.count { it.expire <= now },
            sizeBytes = runCatching { dir.listFiles()?.sumOf { it.length() } ?: 0L }.getOrDefault(0L)
        )
    }

    /** 定时清理长期过期缓存，保留近期 stale 数据用于断网兜底。 */
    fun clearExpired(maxAgeMs: Long = 7 * 24 * 60 * 60 * 1000L) {
        val now = System.currentTimeMillis()
        val expired = index.entries.filter { (_, entry) -> entry.expire + maxAgeMs < now }
        expired.forEach { (key, entry) ->
            if (runCatching { File(dir, entry.fileName).delete() }.getOrDefault(true)) {
                index.remove(key, entry)
            }
        }
    }

    fun clear() {
        index.clear()
        runCatching { dir.listFiles()?.forEach { it.delete() } }
    }

    private fun sanitize(key: String): String =
        key.replace(Regex("[^A-Za-z0-9._-]"), "_").take(120)

    companion object {
        const val TTL_SHORT = 10 * 60 * 1000L      // 10 分钟：推荐/榜单类
        const val TTL_MEDIUM = 30 * 60 * 1000L     // 30 分钟：雷达/歌单详情
        const val TTL_LONG = 12 * 60 * 60 * 1000L  // 12 小时：banner 等静态内容
    }
}

package com.splayer.android.util

import android.util.Log
import okhttp3.Dns
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.Inet4Address
import java.net.InetAddress
import java.util.Collections
import java.util.LinkedHashMap
import java.util.concurrent.TimeUnit

/**
 * DNS over HTTPS 解析器。
 *
 * 背景：部分真机在移动数据下系统 DNS 无法解析 vercel.app / uncley.cc 等 API 域名，
 * 报 "Unable to resolve host ... No address associated with hostname"。
 * 本解析器通过 HTTPS 查询公共 DoH 服务获取 IP，绕过失效的系统 DNS；
 * DoH 不可用时回退系统默认 DNS。证书链本身正常，无需改动网络安全配置。
 */
class DohDns : Dns {

    companion object {
        /** 全局共享实例，供所有 OkHttp 客户端复用解析缓存。 */
        val shared = DohDns()

        private const val TAG = "DohDns"
        // DoH 服务列表，逐个尝试
        private val DOH_SERVERS = listOf(
            "https://dns.alidns.com/resolve",
            "https://doh.pub/dns-query",
            "https://cloudflare-dns.com/dns-query"
        )
        private const val CACHE_MAX = 128
        private const val CACHE_TTL_MS = 5 * 60 * 1000L
    }

    // DoH 查询专用客户端，短超时避免拖慢正常请求
    private val dohClient = OkHttpClient.Builder()
        .connectTimeout(3, TimeUnit.SECONDS)
        .readTimeout(4, TimeUnit.SECONDS)
        .writeTimeout(4, TimeUnit.SECONDS)
        .build()

    // 系统 DNS 兜底
    private val systemDns = Dns.SYSTEM

    private data class CacheEntry(val addresses: List<InetAddress>, val time: Long)
    private val cache = object : LinkedHashMap<String, CacheEntry>(CACHE_MAX, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CacheEntry>?): Boolean = size > CACHE_MAX
    }

    @Synchronized
    override fun lookup(hostname: String): List<InetAddress> {
        // 跳过 IP 字面量与 localhost
        if (hostname == "localhost" || hostname.all { it.isDigit() || it == '.' || it == ':' }) {
            return systemDns.lookup(hostname)
        }

        val cached = cache[hostname]
        if (cached != null && System.currentTimeMillis() - cached.time < CACHE_TTL_MS) {
            return cached.addresses
        }

        // 1) 先尝试 DoH
        for (server in DOH_SERVERS) {
            val result = query(hostname, server)
            if (result.isNotEmpty()) {
                cache[hostname] = CacheEntry(result, System.currentTimeMillis())
                Log.d(TAG, "DoH 解析成功 $hostname -> ${result.map { it.hostAddress }} via $server")
                return result
            }
        }

        // 2) DoH 全部失败，回退系统 DNS
        return try {
            val result = systemDns.lookup(hostname)
            Log.w(TAG, "DoH 失败，使用系统 DNS $hostname -> ${result.map { it.hostAddress }}")
            if (result.isNotEmpty()) cache[hostname] = CacheEntry(result, System.currentTimeMillis())
            result
        } catch (e: Exception) {
            Log.e(TAG, "系统 DNS 也失败: $hostname", e)
            throw e
        }
    }

    private fun query(hostname: String, server: String): List<InetAddress> {
        return try {
            val url = ("$server?name=$hostname&type=A").toHttpUrlOrNull() ?: return emptyList()
            val request = Request.Builder()
                .url(url)
                .header("accept", "application/dns-json")
                .build()
            dohClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return emptyList()
                val body = response.body?.string().orEmpty()
                val json = JSONObject(body)
                val answers = json.optJSONArray("Answer") ?: return emptyList()
                val addresses = mutableListOf<InetAddress>()
                for (i in 0 until answers.length()) {
                    val item = answers.optJSONObject(i) ?: continue
                    val type = item.optInt("type", -1)
                    val data = item.optString("data", "")
                    if (type == 1 && data.matches(Regex("\\d+\\.\\d+\\.\\d+\\.\\d+"))) {
                        runCatching { addresses.add(Inet4Address.getByName(data)) }
                    }
                }
                addresses
            }
        } catch (e: Exception) {
            Log.d(TAG, "DoH $server 查询失败: ${e.message}")
            emptyList()
        }
    }

    /** 清空缓存，便于设置页切换 API 地址后重新解析。 */
    @Synchronized
    fun clearCache() {
        cache.clear()
    }
}

package com.splayer.android.data.prefs

import android.content.Context
import com.google.gson.Gson
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl

data class StoredCookie(
    val name: String = "",
    val value: String = "",
    val domain: String = "",
    val path: String = "/",
    val expiresAt: Long = 0,
    val secure: Boolean = false,
    val httpOnly: Boolean = false,
    val hostOnly: Boolean = false
)

class PersistentCookieJar(context: Context) : CookieJar {
    private val prefs = context.getSharedPreferences("splayer_cookies", Context.MODE_PRIVATE)
    private val gson = Gson()
    private val lock = Any()

    private fun load(): MutableList<StoredCookie> = runCatching {
        val raw = prefs.getString("cookies", null) ?: return mutableListOf()
        gson.fromJson(raw, Array<StoredCookie>::class.java)?.toMutableList() ?: mutableListOf()
    }.getOrDefault(mutableListOf())

    private fun persist(list: List<StoredCookie>) {
        prefs.edit().putString("cookies", gson.toJson(list)).apply()
    }

    private fun toStored(c: Cookie): StoredCookie = StoredCookie(
        name = c.name, value = c.value, domain = c.domain, path = c.path,
        expiresAt = c.expiresAt, secure = c.secure, httpOnly = c.httpOnly, hostOnly = c.hostOnly
    )

    private fun toCookie(s: StoredCookie): Cookie? = runCatching {
        Cookie.Builder()
            .name(s.name).value(s.value).domain(s.domain).path(s.path)
            .expiresAt(s.expiresAt)
            .apply {
                if (s.secure) secure()
                if (s.httpOnly) httpOnly()
                if (!s.hostOnly && s.domain.startsWith(".")) domain(s.domain)
            }
            .build()
    }.getOrNull()

    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        synchronized(lock) {
            val list = load().filterNot { old ->
                cookies.any { it.name == old.name && it.domain == old.domain && it.path == old.path }
            }.toMutableList()
            list.addAll(cookies.map(::toStored))
            persist(list)
        }
    }

    override fun loadForRequest(url: HttpUrl): List<Cookie> {
        synchronized(lock) {
            val now = System.currentTimeMillis()
            val list = load().filter { it.expiresAt == 0L || it.expiresAt > now }
            return list.mapNotNull(::toCookie).filter { c ->
                val host = url.host
                val domainMatch = host == c.domain || host.endsWith(c.domain.trimStart('.'))
                val pathMatch = url.encodedPath.startsWith(c.path)
                domainMatch && pathMatch && (!c.secure || url.isHttps)
            }
        }
    }

    fun cookieHeader(): String = synchronized(lock) {
        load().joinToString("; ") { "${it.name}=${it.value}" }
    }

    fun setCookieString(raw: String) {
        synchronized(lock) {
            val list = load().toMutableList()
            raw.split(";").forEach { part ->
                val pair = part.trim().split("=", limit = 2)
                if (pair.size == 2 && pair[0].isNotBlank()) {
                    val idx = list.indexOfFirst { it.name == pair[0] }
                    val stored = StoredCookie(
                        name = pair[0], value = pair[1],
                        domain = ".music.163.com", path = "/",
                        expiresAt = System.currentTimeMillis() + 365L * 24 * 3600 * 1000
                    )
                    if (idx >= 0) list[idx] = stored else list.add(stored)
                }
            }
            persist(list)
        }
    }

    fun clear() = prefs.edit().remove("cookies").apply()

    fun hasLogin(): Boolean = synchronized(lock) {
        load().any { it.name == "MUSIC_U" && (it.expiresAt == 0L || it.expiresAt > System.currentTimeMillis()) }
    }

    fun musicU(): String? = synchronized(lock) {
        load().firstOrNull { it.name == "MUSIC_U" }?.value
    }

    fun export(): String = cookieHeader()
}
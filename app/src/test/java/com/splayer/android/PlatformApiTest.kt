package com.splayer.android

import com.splayer.android.data.api.PlatformApi
import com.splayer.android.data.api.PlatformCrypto
import com.splayer.android.lyric.LyricParser
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlatformApiTest {

    private val api = PlatformApi(OkHttpClient())

    @Test
    fun qqSignIsStableAndPrefixed() {
        val first = PlatformCrypto.qqSign("""{"comm":{"ct":11}}""")
        val second = PlatformCrypto.qqSign("""{"comm":{"ct":11}}""")
        assertEquals(first, second)
        assertTrue(first.startsWith("zzc"))
        assertTrue(first.length > 40)
    }

    @Test
    fun kgSignaturesAreStable() {
        val params = linkedMapOf("hash" to "abc", "quality" to "128")
        assertEquals(PlatformCrypto.kgSign(params), PlatformCrypto.kgSign(params))
        assertEquals(32, PlatformCrypto.kgSign(params).length)
        assertEquals(32, PlatformCrypto.kgSignKey("abc", "123").length)
    }

    @Test
    fun parsesKrcWordByWord() {
        val raw = "[1000,4000]<0,900,0>你<900,900,0>好<1800,1100,0>世<2900,1100,0>界"
        val parsed = api.parseKrc(raw) ?: error("KRC 解析失败")
        val qrc = parsed.get("qrc").asString
        val doc = LyricParser.parse(null, null, null, null, qrc)
        assertEquals(1, doc.lines.size)
        assertEquals("你好世界", doc.lines[0].text)
        assertEquals(4, doc.lines[0].words.size)
        assertEquals("qrc", doc.source)
    }

    @Test
    fun stableIdIsPositive() {
        assertTrue(PlatformApi.stableId("002Il7Ya1tZ6UZ") > 0)
    }
}

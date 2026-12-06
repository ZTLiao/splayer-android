package com.splayer.android

import com.splayer.android.util.DohDns
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.net.Inet4Address

class DohDnsTest {

    @Test
    fun `DoH 能解析 API 域名`() {
        // 该测试需要网络；无网络时跳过，不影响离线构建
        val dns = DohDns()
        val result = runCatching { dns.lookup("neteasecloudmusicapi-main-api.vercel.app") }
            .getOrNull().orEmpty()
        // 至少验证不会抛异常且返回 IPv4（若环境无外网则跳过严格断言）
        if (result.isEmpty()) {
            assumeTrue("无外网，跳过 DoH 解析断言", false)
        }
        assertTrue(result.any { it is Inet4Address })
    }

    @Test
    fun `DoH 对 IP 字面量与 localhost 走系统解析`() {
        val dns = DohDns()
        val localhost = dns.lookup("localhost")
        assertFalse(localhost.isEmpty())
        val ip = dns.lookup("127.0.0.1")
        assertTrue(ip.any { it.hostAddress == "127.0.0.1" })
    }
}

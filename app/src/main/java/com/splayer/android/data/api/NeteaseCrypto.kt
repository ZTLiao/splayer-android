package com.splayer.android.data.api

import android.util.Base64
import java.math.BigInteger
import java.security.KeyFactory
import java.security.MessageDigest
import java.security.spec.X509EncodedKeySpec
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec
import kotlin.random.Random

/**
 * 网易云官方 API 加密层，移植自 SPlayer-Next（electron/main/apis/netease/core/crypto.ts）。
 *
 * 支持 weapi / eapi 两种协议，直接请求 music.163.com 官方接口，
 * 不再依赖第三方 NeteaseCloudMusicApi 中转服务，显著降低延迟。
 */
internal object NeteaseCrypto {
    private const val PRESET_KEY = "0CoJUm6Qyw8W8jud"
    private const val IV = "0102030405060708"
    private const val EAPI_KEY = "e82ckenh8dichen8"
    private const val BASE62 = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789"

    private const val PUBLIC_KEY_B64 =
        "MIGfMA0GCSqGSIb3DQEBAQUAA4GNADCBiQKBgQDgtQn2JZ34ZC28NWYpAUd98iZ37BUrX/aKzmFbt7clFSs6sXqHauqKWqdtLkF2KexO40H1YTX8z2lSgBBOAxLsvaklV8k4cBFK9snQXE9/DDaFt6Rr7iVZMldczhC0JNgTz+SHXT6CBHuX3e9SdB1Ua44oncaTWz7OBGLbCiK45wIDAQAB"

    private val publicKey by lazy {
        KeyFactory.getInstance("RSA").generatePublic(
            X509EncodedKeySpec(Base64.decode(PUBLIC_KEY_B64, Base64.DEFAULT))
        )
    }

    private fun md5(input: ByteArray): String {
        val bytes = MessageDigest.getInstance("MD5").digest(input)
        return bytes.joinToString("") { "%02x".format(it) }
    }

    /** 供登录密码与官方 API 缓存 key 使用。 */
    internal fun md5Hex(text: String): String = md5(text.toByteArray(Charsets.UTF_8))

    private fun aesCbc(text: ByteArray, key: ByteArray): ByteArray {
        val padded = pkcs7Pad(text)
        val cipher = Cipher.getInstance("AES/CBC/NoPadding").apply {
            init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), IvParameterSpec(IV.toByteArray()))
        }
        return cipher.doFinal(padded)
    }

    private fun aesEcbHex(text: ByteArray, key: ByteArray): String {
        val cipher = Cipher.getInstance("AES/ECB/PKCS5Padding").apply {
            init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"))
        }
        return cipher.doFinal(text).joinToString("") { "%02X".format(it) }
    }

    private fun pkcs7Pad(data: ByteArray): ByteArray {
        val pad = 16 - data.size % 16
        return data + ByteArray(pad) { pad.toByte() }
    }

    /** 裸 RSA：明文左侧补 0 到 128 字节，模幂输出 128 字节 hex。 */
    private fun rsaNoPadding(data: ByteArray): String {
        val input = ByteArray(128)
        System.arraycopy(data, 0, input, 128 - data.size, data.size)
        val cipher = Cipher.getInstance("RSA/ECB/NoPadding").apply { init(Cipher.ENCRYPT_MODE, publicKey) }
        return cipher.doFinal(input).joinToString("") { "%02x".format(it) }
    }

    /** weapi：AES-CBC 两次加密 + 倒序 secretKey 的裸 RSA。 */
    fun weapi(params: String): Pair<String, String> {
        val secretKey = buildString {
            repeat(16) { append(BASE62[Random.nextInt(BASE62.length)]) }
        }.toByteArray()
        val first = Base64.encodeToString(aesCbc(params.toByteArray(), PRESET_KEY.toByteArray()), Base64.NO_WRAP)
        val second = Base64.encodeToString(aesCbc(first.toByteArray(), secretKey), Base64.NO_WRAP)
        val encSecKey = rsaNoPadding(secretKey.reversedArray())
        return second to encSecKey
    }

    /** eapi：url + 明文 + 固定盐的 MD5 签名，整串 AES-ECB(hex)。 */
    fun eapi(path: String, params: String): String {
        val message = "nobody${path}use${params}md5forencrypt"
        val digest = md5(message.toByteArray())
        val data = "$path-36cd479b6b5-$params-36cd479b6b5-$digest"
        return aesEcbHex(data.toByteArray(), EAPI_KEY.toByteArray())
    }

    /** eapi 响应解密（若服务端返回加密体）。 */
    fun eapiDecrypt(hex: String): String? = runCatching {
        val cipher = Cipher.getInstance("AES/ECB/PKCS5Padding").apply {
            init(Cipher.DECRYPT_MODE, SecretKeySpec(EAPI_KEY.toByteArray(), "AES"))
        }
        val bytes = hex.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
        String(cipher.doFinal(bytes), Charsets.UTF_8)
    }.getOrNull()
}

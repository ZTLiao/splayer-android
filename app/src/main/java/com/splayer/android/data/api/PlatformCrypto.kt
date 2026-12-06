package com.splayer.android.data.api

import java.math.BigInteger
import java.util.Base64
import java.security.KeyFactory
import java.security.MessageDigest
import java.security.spec.X509EncodedKeySpec
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

/** QQ 音乐 / 酷狗第三方音源协议所需的签名与加解密工具。 */
internal object PlatformCrypto {

    private const val KG_SIGN_SALT = "OIlwieks28dk2k092lksi2UIkp"
    private const val KG_SIGN_KEY_SALT = "57ae12eb6890223e355ccfcb74edf70d"
    private const val KG_PUBLIC_KEY_B64 =
        "MIGfMA0GCSqGSIb3DQEBAQUAA4GNADCBiQKBgQDIAG7QOELSYoIJvTFJhMpe1s/gbjDJX51HBNnEl5HXqTW6lQ7LC8jr9fWZTwusknp+sVGzwd40MwP6U5yDE27M/X1+UR4tvOGOqp94TJtQ1EPnWGWXngpeIW5GxoQGao1rmYWAu6oi1z9XkChrsUdC6DJE5E221wf/4WLFxwAtRQIDAQAB"

    private val kgPublicKey by lazy {
        KeyFactory.getInstance("RSA").generatePublic(
            X509EncodedKeySpec(Base64.getDecoder().decode(KG_PUBLIC_KEY_B64))
        )
    }

    fun md5Hex(text: String): String = MessageDigest.getInstance("MD5")
        .digest(text.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }

    fun sha1Hex(text: String): String = MessageDigest.getInstance("SHA-1")
        .digest(text.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }

    /** QQ 音乐 musics.fcg 的 zzc 签名，基于实际发送的 JSON 字节。 */
    fun qqSign(body: String): String {
        val hash = sha1Hex(body)
        val prefix = intArrayOf(23, 14, 6, 36, 16, 7, 19).joinToString("") { hash[it].toString() }
        val suffix = intArrayOf(16, 1, 32, 12, 19, 27, 8, 5).joinToString("") { hash[it].toString() }
        val mask = intArrayOf(
            89, 39, 179, 150, 218, 82, 58, 252, 177, 52,
            186, 123, 120, 64, 242, 133, 143, 161, 121, 179
        )
        val bytes = ByteArray(mask.size) { index ->
            (mask[index] xor hash.substring(index * 2, index * 2 + 2).toInt(16)).toByte()
        }
        val middle = Base64.getEncoder().encodeToString(bytes).replace(Regex("[/+=]"), "")
        return "zzc$prefix$middle$suffix".lowercase()
    }

    /** QQ 系 CSRF token：hash33(musicKey, 5381)。 */
    fun qqHash33(text: String, seed: Int = 5381): Int {
        var hash = seed
        for (ch in text) hash = ((hash shl 5) + hash + ch.code).toLong().toInt()
        return hash and Int.MAX_VALUE
    }

    /** 酷狗 Android 网关签名。 */
    fun kgSign(params: Map<String, String>, body: String = ""): String {
        val joined = params.entries.sortedBy { it.key }
            .joinToString("") { "${it.key}=${it.value}" }
        return md5Hex(KG_SIGN_SALT + joined + body + KG_SIGN_SALT)
    }

    fun kgSignKey(hash: String, mid: String, appId: Int = 1005, userId: Long = 0): String =
        md5Hex("$hash$KG_SIGN_KEY_SALT$appId$mid$userId")

    fun kgDeviceMid(guid: String): String {
        val digest = MessageDigest.getInstance("MD5").digest(guid.toByteArray(Charsets.UTF_8))
        return BigInteger(1, digest).toString()
    }

    fun randomGuid(): String = UUID.randomUUID().toString().replace("-", "")

    fun kgRandomKey(): String {
        val bytes = ByteArray(3)
        java.util.Random().nextBytes(bytes)
        return bytes.joinToString("") { "%02x".format(it) }
    }

    fun kgEncryptDevice(plain: String, key: String): String {
        val digest = md5Hex(key)
        val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
        cipher.init(
            Cipher.ENCRYPT_MODE,
            SecretKeySpec(digest.substring(0, 16).toByteArray(), "AES"),
            IvParameterSpec(digest.substring(16, 32).toByteArray())
        )
        return Base64.getEncoder().encodeToString(cipher.doFinal(plain.toByteArray(Charsets.UTF_8)))
    }

    fun kgDecryptDevice(encoded: String, key: String): String? = runCatching {
        val digest = md5Hex(key)
        val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
        cipher.init(
            Cipher.DECRYPT_MODE,
            SecretKeySpec(digest.substring(0, 16).toByteArray(), "AES"),
            IvParameterSpec(digest.substring(16, 32).toByteArray())
        )
        String(cipher.doFinal(Base64.getDecoder().decode(encoded)), Charsets.UTF_8)
    }.getOrNull()

    fun kgRsaPkcs1(plain: String): String {
        val cipher = Cipher.getInstance("RSA/ECB/PKCS1Padding")
        cipher.init(Cipher.ENCRYPT_MODE, kgPublicKey)
        return cipher.doFinal(plain.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
    }
}

package com.splayer.android.data.local

import android.content.Context
import android.net.Uri
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.charset.Charset
import java.nio.charset.StandardCharsets

data class AudioTags(
    val title: String = "",
    val artist: String = "",
    val album: String = "",
    val coverBytes: ByteArray? = null,
    val coverMime: String = "image/jpeg"
) {
    override fun equals(other: Any?): Boolean = this === other
    override fun hashCode(): Int = System.identityHashCode(this)
}

class TagEditor(private val context: Context) {

    fun read(file: File): AudioTags {
        return when (file.extension.lowercase()) {
            "mp3" -> readMp3(file)
            "flac" -> readFlac(file)
            else -> AudioTags(title = file.nameWithoutExtension)
        }
    }

    fun write(file: File, tags: AudioTags, newCover: ByteArray?, coverMime: String?): Result<Unit> = runCatching {
        when (file.extension.lowercase()) {
            "mp3" -> writeMp3(file, tags, newCover, coverMime)
            "flac" -> writeFlac(file, tags, newCover, coverMime)
            else -> error("暂不支持编辑 .${file.extension} 格式的标签")
        }
    }

    fun readCoverFromUri(uri: Uri): Pair<ByteArray, String>? = runCatching {
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return null
        val mime = context.contentResolver.getType(uri) ?: "image/jpeg"
        bytes to mime
    }.getOrNull()

    // ---------------- MP3 / ID3v2 ----------------

    private fun readMp3(file: File): AudioTags {
        val bytes = file.readBytes()
        if (bytes.size < 10 || bytes[0] != 'I'.code.toByte() || bytes[1] != 'D'.code.toByte() || bytes[2] != '3'.code.toByte()) {
            return AudioTags(title = file.nameWithoutExtension)
        }
        val version = bytes[3].toInt() and 0xff
        val tagSize = if (version >= 4) syncSafe(bytes, 6, 4) else readInt(bytes, 6, 4)
        val end = (10 + tagSize).coerceAtMost(bytes.size)
        var pos = 10
        var title = ""
        var artist = ""
        var album = ""
        var cover: ByteArray? = null
        var coverMime = "image/jpeg"
        while (pos + 10 <= end) {
            val id = String(bytes, pos, 4, StandardCharsets.ISO_8859_1)
            if (id.all { it == '\u0000' }) break
            val size = if (version >= 4) syncSafe(bytes, pos + 4, 4) else readInt(bytes, pos + 4, 4)
            if (size <= 0 || pos + 10 + size > end) break
            val content = bytes.copyOfRange(pos + 10, pos + 10 + size)
            when (id) {
                "TIT2" -> title = decodeTextFrame(content)
                "TPE1" -> artist = decodeTextFrame(content)
                "TALB" -> album = decodeTextFrame(content)
                "APIC" -> parseApic(content)?.let { (mime, data) ->
                    cover = data
                    coverMime = mime.ifBlank { "image/jpeg" }
                }
            }
            pos += 10 + size
        }
        return AudioTags(title, artist, album, cover, coverMime)
    }

    private fun writeMp3(file: File, tags: AudioTags, newCover: ByteArray?, coverMime: String?) {
        val original = file.readBytes()
        val hasId3 = original.size >= 10 && original[0] == 'I'.code.toByte() &&
            original[1] == 'D'.code.toByte() && original[2] == '3'.code.toByte()
        val version = if (hasId3) original[3].toInt() and 0xff else 3
        val tagSize = if (hasId3) {
            if (version >= 4) syncSafe(original, 6, 4) else readInt(original, 6, 4)
        } else 0
        val audioStart = if (hasId3) (10 + tagSize).coerceAtMost(original.size) else 0
        val audio = original.copyOfRange(audioStart, original.size)

        val preserved = mutableListOf<ByteArray>()
        if (hasId3) {
            var pos = 10
            val end = audioStart
            while (pos + 10 <= end) {
                val id = String(original, pos, 4, StandardCharsets.ISO_8859_1)
                if (id.all { it == '\u0000' }) break
                val size = if (version >= 4) syncSafe(original, pos + 4, 4) else readInt(original, pos + 4, 4)
                if (size <= 0 || pos + 10 + size > end) break
                if (id !in setOf("TIT2", "TPE1", "TALB", "APIC")) {
                    preserved.add(buildFrame(id, original.copyOfRange(pos + 10, pos + 10 + size)))
                }
                pos += 10 + size
            }
        }

        val out = ByteArrayOutputStream()
        val frames = ByteArrayOutputStream()
        if (tags.title.isNotBlank()) frames.write(buildTextFrame("TIT2", tags.title))
        if (tags.artist.isNotBlank()) frames.write(buildTextFrame("TPE1", tags.artist))
        if (tags.album.isNotBlank()) frames.write(buildTextFrame("TALB", tags.album))
        val cover = newCover ?: tags.coverBytes
        val mime = coverMime ?: tags.coverMime
        if (cover != null) frames.write(buildApic(cover, mime))
        preserved.forEach { frames.write(it) }

        val frameBytes = frames.toByteArray()
        val padding = ByteArray(1024)
        val header = ByteArray(10)
        header[0] = 'I'.code.toByte(); header[1] = 'D'.code.toByte(); header[2] = '3'.code.toByte()
        header[3] = 3; header[4] = 0; header[5] = 0
        intBytes(frameBytes.size + padding.size, 4).copyInto(header, 6)
        out.write(header)
        out.write(frameBytes)
        out.write(padding)
        out.write(audio)
        val tmp = File(file.parentFile, file.name + ".tagtmp")
        tmp.writeBytes(out.toByteArray())
        if (!tmp.renameTo(file)) {
            file.writeBytes(out.toByteArray())
            tmp.delete()
        }
    }

    private fun buildTextFrame(id: String, value: String): ByteArray {
        val text = value.toByteArray(StandardCharsets.UTF_16LE)
        val content = ByteArray(1 + 2 + text.size)
        content[0] = 1
        content[1] = 0xFF.toByte(); content[2] = 0xFE.toByte()
        text.copyInto(content, 3)
        return buildFrame(id, content)
    }

    private fun buildApic(data: ByteArray, mime: String): ByteArray {
        val mimeBytes = mime.ifBlank { "image/jpeg" }.toByteArray(StandardCharsets.ISO_8859_1)
        val out = ByteArrayOutputStream()
        out.write(0)
        out.write(mimeBytes); out.write(0)
        out.write(3)
        out.write(0)
        out.write(data)
        return buildFrame("APIC", out.toByteArray())
    }

    private fun buildFrame(id: String, content: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(id.toByteArray(StandardCharsets.ISO_8859_1))
        out.write(intBytes(content.size, 4))
        out.write(0); out.write(0)
        out.write(content)
        return out.toByteArray()
    }

    private fun parseApic(content: ByteArray): Pair<String, ByteArray>? {
        if (content.isEmpty()) return null
        val encoding = content[0].toInt() and 0xff
        var pos = 1
        val mimeEnd = content.indexOf(0, pos).takeIf { it > 0 } ?: return null
        val mime = String(content, pos, mimeEnd - pos, StandardCharsets.ISO_8859_1)
        pos = mimeEnd + 1
        if (pos >= content.size) return null
        pos++ // picture type
        pos = if (encoding == 1 || encoding == 2) {
            var i = pos
            while (i + 1 < content.size) {
                if (content[i].toInt() == 0 && content[i + 1].toInt() == 0) { i += 2; break }
                i += 2
            }
            i
        } else {
            content.indexOf(0, pos).takeIf { it > 0 }?.plus(1) ?: pos
        }
        if (pos >= content.size) return null
        return mime to content.copyOfRange(pos, content.size)
    }

    private fun decodeTextFrame(content: ByteArray): String {
        if (content.size < 2) return ""
        val encoding = content[0].toInt() and 0xff
        val data = content.copyOfRange(1, content.size)
        return runCatching {
            when (encoding) {
                0 -> String(data, StandardCharsets.ISO_8859_1)
                1 -> String(data, Charsets.UTF_16)
                2 -> String(data, Charsets.UTF_16BE)
                3 -> String(data, StandardCharsets.UTF_8)
                else -> String(data, StandardCharsets.UTF_8)
            }.trimEnd('\u0000', ' ', '\n')
        }.getOrDefault("")
    }

    // ---------------- FLAC ----------------

    private fun readFlac(file: File): AudioTags {
        val bytes = file.readBytes()
        if (bytes.size < 8 || String(bytes, 0, 4, StandardCharsets.ISO_8859_1) != "fLaC") {
            return AudioTags(title = file.nameWithoutExtension)
        }
        var pos = 4
        var title = ""
        var artist = ""
        var album = ""
        var cover: ByteArray? = null
        var coverMime = "image/jpeg"
        while (pos + 4 <= bytes.size) {
            val header = bytes[pos].toInt() and 0xff
            val last = header and 0x80 != 0
            val type = header and 0x7f
            val length = readInt(bytes, pos + 1, 3)
            if (pos + 4 + length > bytes.size) break
            val content = bytes.copyOfRange(pos + 4, pos + 4 + length)
            when (type) {
                4 -> {
                    val comments = parseVorbisComments(content)
                    title = comments["TITLE"].orEmpty()
                    artist = comments["ARTIST"].orEmpty()
                    album = comments["ALBUM"].orEmpty()
                }
                6 -> {
                    parseFlacPicture(content)?.let { (mime, data) ->
                        cover = data
                        coverMime = mime
                    }
                }
            }
            pos += 4 + length
            if (last) break
        }
        return AudioTags(title, artist, album, cover, coverMime)
    }

    private fun writeFlac(file: File, tags: AudioTags, newCover: ByteArray?, coverMime: String?) {
        val bytes = file.readBytes()
        if (String(bytes, 0, 4, StandardCharsets.ISO_8859_1) != "fLaC") error("不是有效的 FLAC 文件")
        val blocks = mutableListOf<Pair<Int, ByteArray>>()
        var pos = 4
        while (pos + 4 <= bytes.size) {
            val header = bytes[pos].toInt() and 0xff
            val last = header and 0x80 != 0
            val type = header and 0x7f
            val length = readInt(bytes, pos + 1, 3)
            if (pos + 4 + length > bytes.size) break
            val content = bytes.copyOfRange(pos + 4, pos + 4 + length)
            if (type != 4 && type != 6) blocks.add(type to content)
            pos += 4 + length
            if (last) break
        }
        val audio = bytes.copyOfRange(pos, bytes.size)
        val existingCommentBlock = bytes.copyOfRange(0, 0)
        var commentBlockOld: ByteArray? = null
        run {
            var p = 4
            while (p + 4 <= bytes.size) {
                val h = bytes[p].toInt() and 0xff
                val last = h and 0x80 != 0
                val type = h and 0x7f
                val len = readInt(bytes, p + 1, 3)
                if (p + 4 + len > bytes.size) break
                if (type == 4) commentBlockOld = bytes.copyOfRange(p + 4, p + 4 + len)
                p += 4 + len
                if (last) break
            }
        }
        val existingComments = runCatching { parseVorbisComments(commentBlockOld ?: existingCommentBlock) }.getOrDefault(emptyMap())
        val comments = existingComments.toMutableMap()
        if (tags.title.isNotBlank()) comments["TITLE"] = tags.title else comments.remove("TITLE")
        if (tags.artist.isNotBlank()) comments["ARTIST"] = tags.artist else comments.remove("ARTIST")
        if (tags.album.isNotBlank()) comments["ALBUM"] = tags.album else comments.remove("ALBUM")
        val commentBlock = buildVorbisComment(comments)
        val cover = newCover ?: tags.coverBytes
        blocks.add(4 to commentBlock)
        if (cover != null) blocks.add(6 to buildFlacPicture(cover, coverMime ?: tags.coverMime))

        val out = ByteArrayOutputStream()
        out.write("fLaC".toByteArray(StandardCharsets.ISO_8859_1))
        blocks.forEachIndexed { index, (type, content) ->
            val lastFlag = if (index == blocks.lastIndex) 0x80 else 0
            out.write(lastFlag or type)
            out.write(intBytes(content.size, 3))
            out.write(content)
        }
        out.write(audio)
        val tmp = File(file.parentFile, file.name + ".tagtmp")
        tmp.writeBytes(out.toByteArray())
        if (!tmp.renameTo(file)) {
            file.writeBytes(out.toByteArray())
            tmp.delete()
        }
    }

    private fun parseVorbisComments(data: ByteArray): Map<String, String> {
        if (data.size < 8) return emptyMap()
        var pos = 0
        val vendorLen = readIntLe(data, pos, 4); pos += 4
        if (vendorLen < 0 || pos + vendorLen > data.size) return emptyMap()
        pos += vendorLen
        val count = readIntLe(data, pos, 4); pos += 4
        val map = linkedMapOf<String, String>()
        repeat(count.coerceAtMost(10_000)) {
            if (pos + 4 > data.size) return@repeat
            val len = readIntLe(data, pos, 4); pos += 4
            if (len < 0 || pos + len > data.size) return@repeat
            val entry = String(data, pos, len, StandardCharsets.UTF_8)
            pos += len
            val eq = entry.indexOf('=')
            if (eq > 0) map[entry.substring(0, eq).uppercase()] = entry.substring(eq + 1)
        }
        return map
    }

    private fun buildVorbisComment(comments: Map<String, String>): ByteArray {
        val out = ByteArrayOutputStream()
        val vendor = "SPlayer Android".toByteArray(StandardCharsets.UTF_8)
        out.write(intBytesLe(vendor.size, 4)); out.write(vendor)
        val entries = comments.entries.filter { it.value.isNotBlank() }
        out.write(intBytesLe(entries.size, 4))
        entries.forEach { (k, v) ->
            val bytes = "$k=$v".toByteArray(StandardCharsets.UTF_8)
            out.write(intBytesLe(bytes.size, 4)); out.write(bytes)
        }
        return out.toByteArray()
    }

    private fun parseFlacPicture(data: ByteArray): Pair<String, ByteArray>? {
        if (data.size < 8) return null
        var pos = 4 // skip picture type
        val mimeLen = readInt(data, pos, 4); pos += 4
        if (mimeLen <= 0 || pos + mimeLen > data.size) return null
        val mime = String(data, pos, mimeLen, StandardCharsets.US_ASCII); pos += mimeLen
        val descLen = readInt(data, pos, 4); pos += 4
        pos += descLen.coerceAtLeast(0)
        pos += 16
        if (pos + 4 > data.size) return null
        val dataLen = readInt(data, pos, 4); pos += 4
        if (dataLen <= 0 || pos + dataLen > data.size) return null
        return mime to data.copyOfRange(pos, pos + dataLen)
    }

    private fun buildFlacPicture(data: ByteArray, mime: String): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(intBytes(3, 4))
        val mimeBytes = mime.toByteArray(StandardCharsets.US_ASCII)
        out.write(intBytes(mimeBytes.size, 4)); out.write(mimeBytes)
        out.write(intBytes(0, 4))
        out.write(intBytes(0, 4)); out.write(intBytes(0, 4))
        out.write(intBytes(0, 4)); out.write(intBytes(0, 4))
        out.write(intBytes(data.size, 4)); out.write(data)
        return out.toByteArray()
    }

    // ---------------- helpers ----------------

    private fun syncSafe(bytes: ByteArray, offset: Int, length: Int): Int {
        var value = 0
        for (i in 0 until length) {
            value = (value shl 7) or (bytes[offset + i].toInt() and 0x7f)
        }
        return value
    }

    private fun writeSyncSafe(bytes: ByteArray, offset: Int, value: Int, length: Int) {
        for (i in length - 1 downTo 0) {
            bytes[offset + i] = ((value shr ((length - 1 - i) * 7)) and 0x7f).toByte()
        }
    }

    private fun readInt(bytes: ByteArray, offset: Int, length: Int): Int {
        var value = 0
        for (i in 0 until length) value = (value shl 8) or (bytes[offset + i].toInt() and 0xff)
        return value
    }

    private fun readIntLe(bytes: ByteArray, offset: Int, length: Int): Int {
        var value = 0
        for (i in length - 1 downTo 0) value = (value shl 8) or (bytes[offset + i].toInt() and 0xff)
        return value
    }

    private fun intBytes(value: Int, length: Int): ByteArray {
        val out = ByteArray(length)
        for (i in 0 until length) out[i] = ((value shr ((length - 1 - i) * 8)) and 0xff).toByte()
        return out
    }

    private fun intBytesLe(value: Int, length: Int): ByteArray {
        val out = ByteArray(length)
        for (i in 0 until length) out[i] = ((value shr (i * 8)) and 0xff).toByte()
        return out
    }

    private fun ByteArray.indexOf(byte: Int, start: Int): Int {
        for (i in start until size) if (this[i].toInt() and 0xff == byte) return i
        return -1
    }
}
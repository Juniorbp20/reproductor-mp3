package com.juniorbp20.reproductor

import android.content.Context
import android.net.Uri
import java.io.DataInputStream
import java.io.InputStream
import java.nio.charset.Charset

/** Una línea de letra sincronizada: empieza a sonar en [timeMs]. */
data class LrcLine(val timeMs: Long, val text: String)

/** Letra de una canción. Si trae marcas de tiempo (LRC), [synced] no es null. */
data class Lyrics(val text: String, val synced: List<LrcLine>?)

/**
 * Lee la letra guardada dentro del archivo de audio:
 * MP3 (ID3v2, marco USLT), FLAC y OGG/Opus (comentario LYRICS) y M4A (átomo ©lyr).
 */
object LyricsReader {

    private const val MAX_READ = 64 * 1024 * 1024

    fun read(context: Context, uri: Uri): Lyrics? = runCatching {
        val text = context.contentResolver.openInputStream(uri)?.use { readText(it) }
        text?.trim()?.takeIf { it.isNotEmpty() }?.let { parse(it) }
    }.getOrNull()

    private fun readText(input: InputStream): String? {
        val data = DataInputStream(input.buffered())
        val head = ByteArray(10)
        data.readFully(head, 0, 4)
        return when {
            head.startsWith("ID3") -> {
                data.readFully(head, 4, 6)
                val size = syncSafe(head, 6)
                val tag = ByteArray(size).also { data.readFully(it) }
                readId3(head[3].toInt(), head[5].toInt(), tag)
                    // Un FLAC puede llevar delante una etiqueta ID3 sin letra.
                    ?: run {
                        val magic = ByteArray(4)
                        runCatching { data.readFully(magic) }.getOrNull() ?: return null
                        if (magic.startsWith("fLaC")) readFlac(data) else null
                    }
            }
            head.startsWith("fLaC") -> readFlac(data)
            head.startsWith("OggS") -> readOgg(head.copyOf(4) + data.readNBytesCompat(4 * 1024 * 1024))
            else -> {
                val box = ByteArray(4).also { data.readFully(it) }
                if (box.startsWith("ftyp")) readMp4(head.copyOf(4) + box + data.readNBytesCompat(MAX_READ)) else null
            }
        }
    }

    // ---- ID3v2 ----

    private fun readId3(version: Int, flags: Int, raw: ByteArray): String? {
        var tag = raw
        // Desincronización de toda la etiqueta (habitual en v2.2/v2.3).
        if (flags and 0x80 != 0 && version < 4) tag = unsync(tag)
        var pos = 0
        if (flags and 0x40 != 0 && version >= 3) {
            pos = if (version == 4) syncSafe(tag, 0) else int32(tag, 0) + 4
        }
        val idLen = if (version == 2) 3 else 4
        val headerLen = if (version == 2) 6 else 10
        while (pos + headerLen <= tag.size) {
            val id = String(tag, pos, idLen, Charsets.ISO_8859_1)
            if (id[0] == '\u0000') break
            val size = when (version) {
                2 -> ((tag[pos + 3].toInt() and 0xFF) shl 16) or ((tag[pos + 4].toInt() and 0xFF) shl 8) or
                    (tag[pos + 5].toInt() and 0xFF)
                4 -> syncSafe(tag, pos + 4)
                else -> int32(tag, pos + 4)
            }
            val start = pos + headerLen
            if (size <= 0 || start + size > tag.size) break
            if (id == "USLT" || id == "ULT") {
                var body = tag.copyOfRange(start, start + size)
                if (version == 4 && tag[pos + 9].toInt() and 0x02 != 0) body = unsync(body)
                if (version == 4 && tag[pos + 9].toInt() and 0x01 != 0) body = body.copyOfRange(4, body.size)
                parseUslt(body)?.let { return it }
            }
            pos = start + size
        }
        return null
    }

    private fun parseUslt(body: ByteArray): String? {
        if (body.size < 5) return null
        val encoding = body[0].toInt()
        val charset = charsetFor(encoding)
        val wide = encoding == 1 || encoding == 2
        // Saltar idioma (3 bytes) y la descripción, terminada en 0 (o 00 00).
        var i = 4
        if (wide) {
            while (i + 1 < body.size && !(body[i].toInt() == 0 && body[i + 1].toInt() == 0)) i += 2
            i += 2
        } else {
            while (i < body.size && body[i].toInt() != 0) i++
            i += 1
        }
        if (i >= body.size) return null
        return String(body, i, body.size - i, charset).trimEnd('\u0000')
    }

    private fun charsetFor(encoding: Int): Charset = when (encoding) {
        1 -> Charsets.UTF_16
        2 -> Charsets.UTF_16BE
        3 -> Charsets.UTF_8
        else -> Charsets.ISO_8859_1
    }

    private fun unsync(b: ByteArray): ByteArray {
        val out = java.io.ByteArrayOutputStream(b.size)
        var i = 0
        while (i < b.size) {
            out.write(b[i].toInt())
            if (b[i].toInt() and 0xFF == 0xFF && i + 1 < b.size && b[i + 1].toInt() == 0) i++
            i++
        }
        return out.toByteArray()
    }

    // ---- FLAC ----

    private fun readFlac(data: DataInputStream): String? {
        while (true) {
            val header = data.readUnsignedByte()
            val last = header and 0x80 != 0
            val type = header and 0x7F
            val len = (data.readUnsignedByte() shl 16) or (data.readUnsignedByte() shl 8) or data.readUnsignedByte()
            if (type == 4) {
                val block = ByteArray(len).also { data.readFully(it) }
                return vorbisLyrics(block, 0)
            }
            data.skipFully(len)
            if (last) return null
        }
    }

    // ---- OGG (Vorbis / Opus) ----

    private fun readOgg(bytes: ByteArray): String? {
        // Se reconstruyen los paquetes a partir de las páginas; el 2.º trae los comentarios.
        val packet = java.io.ByteArrayOutputStream()
        var packets = 0
        var pos = 0
        while (pos + 27 <= bytes.size && bytes.startsWith("OggS", pos)) {
            val nSegs = bytes[pos + 26].toInt() and 0xFF
            var dataPos = pos + 27 + nSegs
            for (s in 0 until nSegs) {
                val len = bytes[pos + 27 + s].toInt() and 0xFF
                if (dataPos + len > bytes.size) return null
                packet.write(bytes, dataPos, len)
                dataPos += len
                if (len < 255) {
                    packets++
                    if (packets == 2) {
                        val p = packet.toByteArray()
                        return when {
                            p.startsWith("\u0003vorbis") -> vorbisLyrics(p, 7)
                            p.startsWith("OpusTags") -> vorbisLyrics(p, 8)
                            else -> null
                        }
                    }
                    packet.reset()
                }
            }
            pos = dataPos
        }
        return null
    }

    /** Busca LYRICS o UNSYNCEDLYRICS en un bloque de comentarios Vorbis. */
    private fun vorbisLyrics(b: ByteArray, offset: Int): String? {
        var pos = offset
        val vendorLen = int32le(b, pos)
        pos += 4 + vendorLen
        val count = int32le(b, pos)
        pos += 4
        repeat(count) {
            if (pos + 4 > b.size) return null
            val len = int32le(b, pos)
            pos += 4
            if (len < 0 || pos + len > b.size) return null
            val comment = String(b, pos, len, Charsets.UTF_8)
            pos += len
            val key = comment.substringBefore('=').uppercase()
            if (key == "LYRICS" || key == "UNSYNCEDLYRICS" || key == "UNSYNCED LYRICS") {
                return comment.substringAfter('=')
            }
        }
        return null
    }

    // ---- MP4 / M4A ----

    private fun readMp4(bytes: ByteArray): String? {
        val marker = byteArrayOf(0xA9.toByte(), 'l'.code.toByte(), 'y'.code.toByte(), 'r'.code.toByte())
        var i = indexOf(bytes, marker, 0)
        while (i >= 0) {
            val d = i + 4
            if (d + 16 <= bytes.size && bytes.startsWith("data", d + 4)) {
                val size = int32(bytes, d)
                val end = (d + size).coerceAtMost(bytes.size)
                if (size > 16) return String(bytes, d + 16, end - d - 16, Charsets.UTF_8)
            }
            i = indexOf(bytes, marker, i + 1)
        }
        return null
    }

    // ---- LRC ----

    private val timeTag = Regex("""\[(\d{1,3}):(\d{1,2})(?:[.:](\d{1,3}))?]""")

    fun parse(text: String): Lyrics {
        val normalized = text.replace("\r\n", "\n").replace('\r', '\n')
        val lines = mutableListOf<LrcLine>()
        normalized.lines().forEach { line ->
            val tags = timeTag.findAll(line).toList()
            if (tags.isEmpty() || tags.first().range.first != 0) return@forEach
            val content = line.substring(tags.last().range.last + 1).trim()
            tags.forEach { m ->
                val min = m.groupValues[1].toLong()
                val sec = m.groupValues[2].toLong()
                val frac = m.groupValues[3]
                val ms = when (frac.length) {
                    0 -> 0L
                    1 -> frac.toLong() * 100
                    2 -> frac.toLong() * 10
                    else -> frac.take(3).toLong()
                }
                lines += LrcLine(min * 60_000 + sec * 1000 + ms, content)
            }
        }
        return if (lines.size >= 3) {
            val sorted = lines.sortedBy { it.timeMs }
            Lyrics(sorted.joinToString("\n") { it.text }, sorted)
        } else {
            Lyrics(normalized.trim(), null)
        }
    }

    // ---- Utilidades ----

    private fun ByteArray.startsWith(s: String, at: Int = 0): Boolean {
        if (at + s.length > size) return false
        return s.indices.all { this[at + it] == s[it].code.toByte() }
    }

    private fun indexOf(b: ByteArray, pattern: ByteArray, from: Int): Int {
        outer@ for (i in from..b.size - pattern.size) {
            for (j in pattern.indices) if (b[i + j] != pattern[j]) continue@outer
            return i
        }
        return -1
    }

    private fun syncSafe(b: ByteArray, at: Int): Int =
        ((b[at].toInt() and 0x7F) shl 21) or ((b[at + 1].toInt() and 0x7F) shl 14) or
            ((b[at + 2].toInt() and 0x7F) shl 7) or (b[at + 3].toInt() and 0x7F)

    private fun int32(b: ByteArray, at: Int): Int =
        ((b[at].toInt() and 0xFF) shl 24) or ((b[at + 1].toInt() and 0xFF) shl 16) or
            ((b[at + 2].toInt() and 0xFF) shl 8) or (b[at + 3].toInt() and 0xFF)

    private fun int32le(b: ByteArray, at: Int): Int =
        (b[at].toInt() and 0xFF) or ((b[at + 1].toInt() and 0xFF) shl 8) or
            ((b[at + 2].toInt() and 0xFF) shl 16) or ((b[at + 3].toInt() and 0xFF) shl 24)

    private fun DataInputStream.skipFully(n: Int) {
        var left = n.toLong()
        while (left > 0) {
            val s = skip(left)
            if (s <= 0) {
                read().takeIf { it >= 0 } ?: return
                left--
            } else left -= s
        }
    }

    private fun InputStream.readNBytesCompat(max: Int): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(64 * 1024)
        var total = 0
        while (total < max) {
            val n = read(buf, 0, minOf(buf.size, max - total))
            if (n < 0) break
            out.write(buf, 0, n)
            total += n
        }
        return out.toByteArray()
    }
}

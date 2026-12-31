package com.example.player

import android.content.ContentResolver
import android.net.Uri
import android.os.ParcelFileDescriptor
import java.io.EOFException
import java.nio.ByteBuffer
import java.nio.channels.FileChannel

internal object OnyxSubtitleProbe {
    private const val EBML = 0x1A45DFA3L
    private const val SEGMENT = 0x18538067L
    private const val SEEK_HEAD = 0x114D9B74L
    private const val TRACKS = 0x1654AE6BL
    private const val CLUSTER = 0x1F43B675L

    private val PRIORITY = listOf("SRT", "ASS", "VTT", "PGS", "SUB")
    private val MP4_HANDLERS = setOf("sbtl", "subt", "text", "subp", "clcp")
    private val MP4_LEADING = setOf("ftyp", "moov", "mdat", "free", "wide", "skip")

    fun probe(resolver: ContentResolver, uri: Uri): String? = try {
        resolver.openFileDescriptor(uri, "r")?.let { descriptor ->
            ParcelFileDescriptor.AutoCloseInputStream(descriptor).use { stream ->
                parse(Source(stream.channel))
            }
        }
    } catch (_: Exception) {
        null
    }

    private fun parse(source: Source): String = when {
        source.length < 12L -> ""
        source.uint(0L, 4) == EBML -> matroska(source)
        source.ascii(4L, 4) in MP4_LEADING -> mp4(source)
        else -> ""
    }

    private fun best(tags: Collection<String>): String = PRIORITY.firstOrNull { it in tags } ?: ""

    private class Source(private val channel: FileChannel) {
        val length: Long = channel.size()
        private val buffer = ByteBuffer.allocate(16 * 1024)
        private var start = 0L
        private var filled = 0

        fun byte(position: Long): Int {
            if (position < start || position >= start + filled) {
                buffer.clear()
                start = position
                filled = 0
                while (buffer.hasRemaining()) {
                    val read = channel.read(buffer, start + filled)
                    if (read <= 0) break
                    filled += read
                }
                if (filled == 0) throw EOFException()
            }
            return buffer.array()[(position - start).toInt()].toInt() and 0xFF
        }

        fun uint(position: Long, count: Int): Long {
            var value = 0L
            for (index in 0 until count.coerceIn(0, 8)) {
                value = (value shl 8) or byte(position + index).toLong()
            }
            return value
        }

        fun ascii(position: Long, count: Int): String {
            val bytes = ByteArray(count.coerceIn(0, 64)) { byte(position + it).toByte() }
            return String(bytes, Charsets.US_ASCII)
        }
    }

    private class Element(val id: Long, val data: Long, val end: Long)

    private fun element(source: Source, position: Long, limit: Long): Element? {
        if (position >= limit) return null
        val idLength = Integer.numberOfLeadingZeros(source.byte(position)) - 23
        if (idLength > 4) return null
        val sizePosition = position + idLength
        val sizeLength = Integer.numberOfLeadingZeros(source.byte(sizePosition)) - 23
        if (sizeLength > 8) return null
        val mask = (1L shl (7 * sizeLength)) - 1L
        val size = source.uint(sizePosition, sizeLength) and mask
        val data = sizePosition + sizeLength
        val end = if (size == mask) limit else minOf(limit, data + size)
        return Element(source.uint(position, idLength), data, end)
    }

    private fun forEachElement(source: Source, from: Long, to: Long, action: (Element) -> Unit) {
        var position = from
        while (position < to) {
            val current = element(source, position, to) ?: return
            action(current)
            position = current.end
        }
    }

    private fun matroska(source: Source): String {
        var segment = element(source, 0L, source.length) ?: return ""
        while (segment.id != SEGMENT) {
            segment = element(source, segment.end, source.length) ?: return ""
        }

        var child = segment.data
        var seekTarget = -1L
        var scanned = 0
        while (scanned++ < 64) {
            val current = element(source, child, segment.end) ?: break
            if (current.id == TRACKS) return matroskaTracks(source, current)
            if (current.id == CLUSTER) break
            if (current.id == SEEK_HEAD) seekTarget = findTracks(source, current, segment.data)
            child = current.end
        }

        if (seekTarget < 0L) return ""
        val tracks = element(source, seekTarget, segment.end) ?: return ""
        return if (tracks.id == TRACKS) matroskaTracks(source, tracks) else ""
    }

    private fun findTracks(source: Source, seekHead: Element, segmentData: Long): Long {
        var found = -1L
        forEachElement(source, seekHead.data, seekHead.end) { seek ->
            var target = 0L
            var offset = -1L
            forEachElement(source, seek.data, seek.end) { field ->
                val size = (field.end - field.data).toInt()
                if (field.id == 0x53ABL) target = source.uint(field.data, size)
                if (field.id == 0x53ACL) offset = source.uint(field.data, size)
            }
            if (target == TRACKS && offset >= 0L) found = segmentData + offset
        }
        return found
    }

    private fun matroskaTracks(source: Source, tracks: Element): String {
        val tags = HashSet<String>()
        forEachElement(source, tracks.data, tracks.end) { entry ->
            if (entry.id == 0xAEL) {
                var type = 0L
                var codec = ""
                forEachElement(source, entry.data, entry.end) { field ->
                    val size = (field.end - field.data).toInt()
                    if (field.id == 0x83L) type = source.uint(field.data, size)
                    if (field.id == 0x86L) codec = source.ascii(field.data, size)
                }
                if (type == 0x11L) tags.add(matroskaTag(codec))
            }
        }
        return best(tags)
    }

    private fun matroskaTag(codec: String): String = when {
        codec.startsWith("S_TEXT/UTF8") || codec.startsWith("S_TEXT/ASCII") -> "SRT"
        codec.contains("ASS") || codec.contains("SSA") -> "ASS"
        codec.contains("WEBVTT") -> "VTT"
        codec.contains("PGS") -> "PGS"
        else -> "SUB"
    }

    private class Box(val type: String, val data: Long, val end: Long)

    private fun boxes(source: Source, from: Long, to: Long): List<Box> {
        val result = ArrayList<Box>()
        var position = from
        while (position + 8L <= to && result.size < 512) {
            var size = source.uint(position, 4)
            var header = 8L
            if (size == 1L) {
                size = source.uint(position + 8L, 8)
                header = 16L
            } else if (size == 0L) {
                size = to - position
            }
            if (size < header) break
            val end = minOf(to, position + size)
            result.add(Box(source.ascii(position + 4L, 4), position + header, end))
            position = end
        }
        return result
    }

    private fun child(source: Source, parent: Box, type: String): Box? =
        boxes(source, parent.data, parent.end).firstOrNull { it.type == type }

    private fun mp4(source: Source): String {
        val moov = boxes(source, 0L, source.length).firstOrNull { it.type == "moov" } ?: return ""
        val subtitles = HashMap<Long, String>()
        val chapters = HashSet<Long>()
        for (track in boxes(source, moov.data, moov.end)) {
            if (track.type != "trak") continue
            val parts = boxes(source, track.data, track.end)

            var trackId = 0L
            val header = parts.firstOrNull { it.type == "tkhd" }
            if (header != null) {
                val offset = if (source.byte(header.data) == 1) 20L else 12L
                trackId = source.uint(header.data + offset, 4)
            }

            val references = parts.firstOrNull { it.type == "tref" }
            val chapterReference = references?.let { child(source, it, "chap") }
            if (chapterReference != null) {
                var position = chapterReference.data
                while (position + 4L <= chapterReference.end) {
                    chapters.add(source.uint(position, 4))
                    position += 4L
                }
            }

            val media = parts.firstOrNull { it.type == "mdia" } ?: continue
            val handler = child(source, media, "hdlr") ?: continue
            if (source.ascii(handler.data + 8L, 4) !in MP4_HANDLERS) continue

            val description = child(source, media, "minf")
                ?.let { child(source, it, "stbl") }
                ?.let { child(source, it, "stsd") }
            val codec = if (description != null && description.data + 16L <= description.end) {
                source.ascii(description.data + 12L, 4)
            } else {
                ""
            }
            subtitles[trackId] = if (codec == "wvtt") "VTT" else "SUB"
        }
        return best(subtitles.filterKeys { it !in chapters }.values)
    }
}

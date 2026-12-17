package com.iread.parser.epub

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.nio.charset.Charset
import java.util.zip.ZipInputStream

internal object EpubArchive {

    suspend fun scan(open: suspend () -> InputStream, want: (String) -> Boolean): Map<String, ByteArray> =
        decodeNames(open) { charset -> scanOnce(open, want, charset) }

    private suspend inline fun decodeNames(
        open: suspend () -> InputStream,
        once: (Charset) -> ScanResult,
    ): Map<String, ByteArray> {

        val first = try {
            once(Charsets.UTF_8)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {

            val retry = try {
                once(gbk())
            } catch (e2: Exception) {
                throw e
            }
            if (retry.entries.isEmpty()) throw e
            return retry.entries
        }
        if (!first.brokenNames) return first.entries

        val retry = try {
            once(gbk())
        } catch (e: Exception) {
            null
        }

        return if (retry != null && retry.entries.isNotEmpty()) retry.entries else first.entries
    }

    private class ScanResult(val entries: Map<String, ByteArray>, val brokenNames: Boolean)

    private fun gbk(): Charset =
        runCatching { Charset.forName("GBK") }.getOrElse { Charset.forName("GB18030") }

    private suspend fun scanOnce(
        open: suspend () -> InputStream,
        want: (String) -> Boolean,
        charset: Charset,
    ): ScanResult {
        val result = LinkedHashMap<String, ByteArray>()
        var broken = false
        try {
            open().use { raw ->
                val zip = ZipInputStream(raw.buffered(), charset)
                while (true) {
                    val entry = zip.nextEntry ?: break
                    if (entry.isDirectory) {
                        zip.closeEntry()
                        continue
                    }
                    val name = entry.name.trimStart('/')
                    if (name.contains('\uFFFD')) broken = true
                    if (want(name)) {
                        result[name] = zip.readEntryBytes()
                    }
                    zip.closeEntry()
                }
            }
        } catch (e: EpubException) {
            throw e
        } catch (e: IOException) {

            throw EpubNotValidException("文件不完整或不是 EPUB（${e.message ?: "读取失败"}）")
        }
        return ScanResult(result, broken)
    }

    suspend fun forEachEntry(
        open: suspend () -> InputStream,
        want: (String) -> Boolean,
        sink: (String, ByteArray) -> Unit,
    ) {

        val utf8Broken = try {
            scanOnce(open, { false }, Charsets.UTF_8).brokenNames
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {

            true
        }
        val charset = if (utf8Broken) gbk() else Charsets.UTF_8
        try {
            open().use { raw ->
                val zip = ZipInputStream(raw.buffered(), charset)
                while (true) {
                    val entry = zip.nextEntry ?: break
                    if (entry.isDirectory) {
                        zip.closeEntry()
                        continue
                    }
                    val name = entry.name.trimStart('/')
                    if (want(name)) sink(name, zip.readEntryBytes())
                    zip.closeEntry()
                }
            }
        } catch (e: EpubException) {
            throw e
        } catch (e: IOException) {
            throw EpubNotValidException("文件不完整或不是 EPUB（${e.message ?: "读取失败"}）")
        }
    }

    private fun ZipInputStream.readEntryBytes(limit: Int = MAX_ENTRY_BYTES): ByteArray {
        val out = ByteArrayOutputStream(minOf(64 * 1024, limit))
        val buffer = ByteArray(32 * 1024)
        var total = 0
        while (true) {
            val n = read(buffer)
            if (n < 0) break
            total += n
            if (total > limit) throw IOException("EPUB 内部条目过大，已中止")
            out.write(buffer, 0, n)
        }
        return out.toByteArray()
    }

    fun resolve(baseDir: String, href: String): String {
        val noFragment = href.substringBefore('#')
        val decoded = decodePercent(noFragment.trim())
        val combined = when {
            decoded.startsWith("/") -> decoded.trimStart('/')
            baseDir.isEmpty() -> decoded
            else -> "$baseDir/$decoded"
        }
        val stack = ArrayList<String>()
        for (segment in combined.split('/')) {
            when (segment) {
                "", "." -> Unit
                ".." -> if (stack.isNotEmpty()) stack.removeAt(stack.lastIndex)
                else -> stack += segment
            }
        }
        return stack.joinToString("/")
    }

    fun dirOf(path: String): String = path.substringBeforeLast('/', "")

    private fun decodePercent(text: String): String {
        if ('%' !in text) return text
        val out = StringBuilder(text.length)
        var i = 0
        while (i < text.length) {
            val ch = text[i]
            if (ch == '%' && i + 2 < text.length) {
                val hex = text.substring(i + 1, i + 3).toIntOrNull(16)
                if (hex != null) {
                    out.append(hex.toChar())
                    i += 3
                    continue
                }
            }
            out.append(ch)
            i++
        }

        val bytes = out.toString().toByteArray(Charsets.ISO_8859_1)
        return String(bytes, Charsets.UTF_8)
    }

    private const val MAX_ENTRY_BYTES = 32 * 1024 * 1024
}

internal fun entryMatches(name: String, wantedLower: Set<String>): Boolean {
    val lower = name.lowercase()
    if (lower in wantedLower) return true

    var slash = lower.indexOf('/')
    while (slash >= 0) {
        if (lower.substring(slash + 1) in wantedLower) return true
        slash = lower.indexOf('/', slash + 1)
    }
    return false
}

internal class RealNameIndex(names: Collection<String>) {

    private val byLower = HashMap<String, String>(names.size).apply {

        names.forEach { putIfAbsent(it.lowercase(), it) }
    }

    fun resolve(wanted: String): String? {
        val lower = wanted.trimStart('/').lowercase()
        byLower[lower]?.let { return it }
        val tail = "/$lower"

        return byLower.entries.firstOrNull { it.key.endsWith(tail) }?.value
    }
}

internal fun naturalCompare(a: String, b: String): Int {
    var i = 0
    var j = 0
    while (i < a.length && j < b.length) {
        val ca = a[i]
        val cb = b[j]
        if (ca.isDigit() && cb.isDigit()) {
            val startA = i
            val startB = j
            while (i < a.length && a[i].isDigit()) i++
            while (j < b.length && b[j].isDigit()) j++
            val na = a.substring(startA, i).trimStart('0')
            val nb = b.substring(startB, j).trimStart('0')
            if (na.length != nb.length) return na.length - nb.length
            val byValue = na.compareTo(nb)
            if (byValue != 0) return byValue
        } else {
            val byChar = ca.lowercaseChar().compareTo(cb.lowercaseChar())
            if (byChar != 0) return byChar
            i++
            j++
        }
    }
    return (a.length - i) - (b.length - j)
}

internal fun isContentDocument(name: String): Boolean {
    val lower = name.lowercase()
    if (lower.startsWith("meta-inf/")) return false
    return lower.endsWith(".xhtml") || lower.endsWith(".html") || lower.endsWith(".htm")
}

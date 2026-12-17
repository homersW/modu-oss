package com.iread.parser.txt

import java.io.InputStream
import java.io.Reader

internal class Utf16RealignReader(
    private val input: InputStream,
    private val littleEndian: Boolean,
) : Reader() {

    private val realign = littleEndian

    private val byteBuffer = ByteArray(BYTE_BUFFER)
    private var bytePos = 0
    private var byteCount = 0
    private var eof = false

    private var lastConsumed = -1

    private var lastNewline = -1

    private var unitQueue = IntArray(QUEUE_INITIAL)
    private var queueHead = 0
    private var queueCount = 0

    private var pendingUnit = -1

    private val outBuffer = CharArray(OUT_BUFFER)
    private var outPos = 0
    private var outLen = 0

    override fun read(cbuf: CharArray, off: Int, len: Int): Int {
        if (len == 0) return 0
        if (outPos >= outLen && !refill()) return -1
        val n = minOf(len, outLen - outPos)
        System.arraycopy(outBuffer, outPos, cbuf, off, n)
        outPos += n
        return n
    }

    override fun close() = input.close()

    private fun refill(): Boolean {
        outPos = 0
        outLen = 0
        while (outLen < outBuffer.size) {
            val unit = nextUnit()
            if (unit < 0) break
            val ch = unit.toChar()
            when {
                ch.isHighSurrogate() -> {
                    val next = nextUnit()
                    if (next < 0) {
                        outBuffer[outLen++] = REPLACEMENT
                        break
                    }
                    val low = next.toChar()
                    if (low.isLowSurrogate()) {
                        if (outLen + 2 > outBuffer.size) {

                            outBuffer[outLen++] = ch
                            pendingUnit = next
                            return true
                        }
                        outBuffer[outLen++] = ch
                        outBuffer[outLen++] = low
                    } else {
                        outBuffer[outLen++] = REPLACEMENT
                        pendingUnit = next
                    }
                }
                ch.isLowSurrogate() -> outBuffer[outLen++] = REPLACEMENT
                else -> outBuffer[outLen++] = ch
            }
        }
        return outLen > 0
    }

    private fun nextUnit(): Int {
        if (pendingUnit >= 0) {
            val unit = pendingUnit
            pendingUnit = -1
            return unit
        }
        while (true) {
            if (queueHead < queueCount) {
                val unit = unitQueue[queueHead++]
                if (queueHead == queueCount) {
                    queueHead = 0
                    queueCount = 0
                }
                return unit
            }
            if (!ensure(2)) {

                return -1
            }
            val b0 = peek(0)
            if (b0 == NL_CR || b0 == NL_LF) {
                handleNewline()
                continue
            }
            val b1 = peek(1)
            consume(2)
            return if (littleEndian) (b1 shl 8) or b0 else (b0 shl 8) or b1
        }
    }

    private fun handleNewline() {
        lastNewline = -1
        while (true) {
            if (!ensure(1)) break
            val b0 = peek(0)
            if (b0 != NL_CR && b0 != NL_LF) break

            val width = if (ensure(2) && peek(1) == 0x00) 2 else 1
            lastNewline = b0
            enqueue(b0)
            consume(width)
        }
        if (!realign) return

        ensure(LOOKAHEAD)
        val scoreA = score(0)
        val hitsA = hitsOf(scoreA)
        val countA = countOf(scoreA)
        if (countA >= MIN_WINDOW && hitsA >= countA * HIT_MAX) return

        val hitsB = hitsOf(score(1))
        val nextByte = peek(0)

        var merged = -1
        var mergedHit = -1
        if (nextByte >= 0) {
            for (low in intArrayOf(lastNewline, lastConsumed)) {
                if (low < 0) continue
                val candidate = (nextByte shl 8) or low
                val h = hit(candidate, merged = true)
                if (h > mergedHit) {
                    mergedHit = h
                    merged = candidate
                }
            }
        }
        val hitsC = if (merged >= 0) mergedHit + hitsB else -1
        when {
            hitsC > hitsA + MARGIN -> {
                enqueue(merged)
                consume(1)
            }
            hitsB > hitsA + MARGIN -> consume(1)
            else -> Unit
        }
    }

    private fun score(from: Int): Long {
        var hits = 0
        var count = 0
        var i = from
        while (count < WINDOW) {
            val a = peek(i)
            val b = peek(i + 1)
            if (a < 0 || b < 0) break
            if (a == NL_CR || a == NL_LF) break
            hits += hit(if (littleEndian) (b shl 8) or a else (a shl 8) or b)
            i += 2
            count++
        }
        return (hits.toLong() shl 32) or count.toLong()
    }

    private fun hitsOf(packed: Long): Int = (packed ushr 32).toInt()

    private fun countOf(packed: Long): Int = (packed and 0xFFFF_FFFFL).toInt()

    private fun hit(unit: Int, merged: Boolean = false): Int = when {
        unit < 0 -> 0
        unit == NL_CR || unit == NL_LF || unit == 0x09 -> HIT_MAX
        merged && unit in CJK_START..CJK_END -> 1
        HIGH_FREQ_LOOKUP[unit] -> HIT_MAX
        unit in 0x3001..0x303F -> 1
        unit in 0xFF01..0xFF5E -> 1
        unit in 0x20..0x7E -> 1
        unit in 0x2010..0x201F -> 1
        else -> 0
    }

    private fun enqueue(unit: Int) {
        if (queueCount == unitQueue.size) {
            unitQueue = unitQueue.copyOf(unitQueue.size * 2)
        }
        unitQueue[queueCount++] = unit
    }

    private fun peek(offset: Int): Int {
        val index = bytePos + offset
        return if (index < byteCount) byteBuffer[index].toInt() and 0xFF else -1
    }

    private fun consume(count: Int) {
        lastConsumed = byteBuffer[bytePos + count - 1].toInt() and 0xFF
        bytePos += count
    }

    private fun ensure(n: Int): Boolean {
        while (byteCount - bytePos < n && !eof) {
            if (bytePos > 0) {
                System.arraycopy(byteBuffer, bytePos, byteBuffer, 0, byteCount - bytePos)
                byteCount -= bytePos
                bytePos = 0
            }
            if (byteCount >= byteBuffer.size) return false
            val read = input.read(byteBuffer, byteCount, byteBuffer.size - byteCount)
            if (read <= 0) {
                eof = true
                break
            }
            byteCount += read
        }
        return byteCount - bytePos >= n
    }

    private companion object {
        const val BYTE_BUFFER = 64 * 1024
        const val OUT_BUFFER = 8 * 1024
        const val REPLACEMENT = '\uFFFD'
        const val QUEUE_INITIAL = 64

        const val NL_CR = 0x0D
        const val NL_LF = 0x0A

        const val CJK_START = 0x4E00
        const val CJK_END = 0x9FFF

        const val HIT_MAX = 2

        const val WINDOW = 16

        const val MIN_WINDOW = 3

        const val MARGIN = 1

        const val LOOKAHEAD = WINDOW * 2 + 4

        val HIGH_FREQ_LOOKUP: BooleanArray = BooleanArray(0x10000).also { table ->
            for (ch in TxtEncodingDetector.HIGH_FREQ_CHARS) table[ch.code] = true
        }
    }
}

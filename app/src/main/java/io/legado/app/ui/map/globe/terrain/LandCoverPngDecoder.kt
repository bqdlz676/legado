package io.legado.app.ui.map.globe.terrain

import java.util.zip.Inflater
import kotlin.math.abs

/**
 * 覆盖图 PNG 解码器（纯 JVM，可单测）：8-bit 非隔行，支持灰度 / RGB / 灰度+Alpha / RGBA，
 * Alpha 视为不透明；16-bit 深、隔行、调色板返 null，由采样器回退程序化 fbm。CRC 不校验，坏像素
 * 由最近邻归类兜底。
 */
object LandCoverPngDecoder {

    private const val HARD_DIMENSION = 8192
    private const val HARD_PIXEL_CAP: Long = 8_000_000L

    /** 字节 → packed ARGB 栅格；空字节 / 签名错 / 畸形 / inflate 失败返 null。 */
    fun decode(bytes: ByteArray?): IntArray? {
        if (bytes == null || bytes.size < 8) return null
        val sig = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
        for (i in 0..7) if (bytes[i] != sig[i]) return null
        var offset = 8
        var width = 0
        var height = 0
        var bitDepth = 0
        var colorType = -1
        var interlace = 0
        val idat = java.io.ByteArrayOutputStream()
        while (offset + 8 <= bytes.size) {
            val length = readBE32(bytes, offset)
            val type = String(bytes, offset + 4, 4, Charsets.US_ASCII)
            val dataStart = offset + 8
            val dataEnd = dataStart + length
            if (length < 0 || dataEnd > bytes.size || dataEnd + 4 > bytes.size) return null
            when (type) {
                "IHDR" -> {
                    if (length < 13) return null
                    width = readBE32(bytes, dataStart)
                    height = readBE32(bytes, dataStart + 4)
                    bitDepth = bytes[dataStart + 8].toInt() and 0xFF
                    colorType = bytes[dataStart + 9].toInt() and 0xFF
                    interlace = bytes[dataStart + 12].toInt() and 0xFF
                }
                "IDAT" -> idat.write(bytes, dataStart, length)
                "IEND" -> break
            }
            offset = dataEnd + 4
        }
        if (width <= 0 || height <= 0 || interlace != 0 || bitDepth != 8) return null
        if (width > HARD_DIMENSION || height > HARD_DIMENSION ||
            width.toLong() * height > HARD_PIXEL_CAP
        ) return null
        val channels = channelsOf(colorType) ?: return null
        val expectedRaw = height * (1 + width * channels)
        val inflated = try {
            val inflater = Inflater(false)
            inflater.setInput(idat.toByteArray())
            val out = java.io.ByteArrayOutputStream()
            val buf = ByteArray(65536)
            while (!inflater.finished()) {
                if (inflater.needsInput()) return null
                val n = inflater.inflate(buf)
                if (n <= 0) return null
                out.write(buf, 0, n)
            }
            inflater.end()
            if (out.size() != expectedRaw) return null
            out.toByteArray()
        } catch (_: Throwable) { return null }
        val argb = IntArray(width * height)
        val stride = width * channels
        var prev = IntArray(stride)
        var curr = IntArray(stride)
        var rawOffset = 0
        for (row in 0 until height) {
            val filter = inflated[rawOffset].toInt() and 0xFF
            if (filter !in 0..4) return null
            rawOffset += 1
            for (i in 0 until stride) {
                val raw = inflated[rawOffset + i].toInt() and 0xFF
                curr[i] = reconstruct(filter, i, channels, raw, curr, prev)
            }
            for (col in 0 until width) {
                val (r, g, b) = rgbAt(colorType, col, stride, curr)
                argb[row * width + col] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
            }
            val swap = prev; prev = curr; curr = swap
            rawOffset += stride
        }
        return argb
    }

    private fun channelsOf(colorType: Int): Int? = when (colorType) {
        0 -> 1; 2 -> 3; 4 -> 2; 6 -> 4; else -> null
    }

    private fun rgbAt(colorType: Int, col: Int, stride: Int, line: IntArray): Triple<Int, Int, Int> =
        when (colorType) {
            0 -> { val v = line[col]; Triple(v, v, v) }
            4 -> { val v = line[col * 2]; Triple(v, v, v) }
            2 -> Triple(line[col * 3], line[col * 3 + 1], line[col * 3 + 2])
            else -> Triple(line[col * 4], line[col * 4 + 1], line[col * 4 + 2])
        }

    private fun reconstruct(
        filter: Int, i: Int, bpp: Int, raw: Int, curr: IntArray, prev: IntArray,
    ): Int {
        val left = if (i >= bpp) curr[i - bpp] else 0
        val up = prev[i]
        val upLeft = if (i >= bpp) prev[i - bpp] else 0
        val recon = when (filter) {
            0 -> raw; 1 -> raw + left; 2 -> raw + up
            3 -> raw + (left + up) / 2
            4 -> raw + paeth(left, up, upLeft)
            else -> return -1
        }
        return recon and 0xFF
    }

    private fun paeth(a: Int, b: Int, c: Int): Int {
        val p = a + b - c
        val pa = abs(p - a); val pb = abs(p - b); val pc = abs(p - c)
        return when { pa <= pb && pa <= pc -> a; pb <= pc -> b; else -> c }
    }

    private fun readBE32(bytes: ByteArray, offset: Int): Int =
        ((bytes[offset].toInt() and 0xFF) shl 24) or
            ((bytes[offset + 1].toInt() and 0xFF) shl 16) or
            ((bytes[offset + 2].toInt() and 0xFF) shl 8) or
            (bytes[offset + 3].toInt() and 0xFF)
}

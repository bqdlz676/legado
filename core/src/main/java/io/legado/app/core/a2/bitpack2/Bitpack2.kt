package io.legado.app.core.a2.bitpack2

import kotlin.math.min

/**
 * 定长位域 + 定长整数字段打包内核（纯算：只吃 ByteArray 与标量，无 IO / 流 / 线程 / 可变全局）。
 *
 * 为什么把位域与整数字段收在同一对象：上层排版缓存、字体度量等场景需要把多个小字段压进同一字节串，
 * 位域负责非 8 倍数宽，整数字段负责对齐的 16 / 32 位；两套口径共用同一套越界三态标注，便于对账。
 */
object Bitpack2 {

    /** 位宽上限：64 位对齐 Long 位模式；超出判 INVALID，不做运行时位宽扩展。 */
    private const val MAX_WIDTH = 64

    /**
     * 向缓冲区 [bitOffset] 位起写入 [width] 位域 [value]。
     * @return 三态标记；INVALID 时缓冲区不被改动。
     */
    fun writeField(buf: ByteArray, bitOffset: Int, width: Int, value: Long, order: BitOrder2): PackMark2 {
        if (buf.isEmpty()) return PackMark2.ASSUMED
        if (width !in 1..MAX_WIDTH) return PackMark2.INVALID
        if (bitOffset < 0 || bitOffset + width > buf.size * 8) return PackMark2.INVALID

        val mask = maskOf(width)
        var clamped = false
        var v = value
        if (value < 0 || (width < MAX_WIDTH && value > mask)) {
            v = value and mask
            clamped = true
        }
        when (order) {
            BitOrder2.LSB_FIRST -> writeLsb(buf, bitOffset, width, v)
            BitOrder2.MSB_FIRST -> writeMsb(buf, bitOffset, width, v)
        }
        return if (clamped) PackMark2.CLAMPED else PackMark2.PLAIN
    }

    /** 从 [bitOffset] 位起读出 [width] 位域；越界回执占位 0 并标 INVALID。 */
    fun readField(buf: ByteArray, bitOffset: Int, width: Int, order: BitOrder2): FieldRead2 {
        if (buf.isEmpty()) return FieldRead2(0, PackMark2.ASSUMED)
        if (width !in 1..MAX_WIDTH) return FieldRead2(0, PackMark2.INVALID)
        if (bitOffset < 0 || bitOffset + width > buf.size * 8) return FieldRead2(0, PackMark2.INVALID)
        val v = when (order) {
            BitOrder2.LSB_FIRST -> readLsb(buf, bitOffset, width)
            BitOrder2.MSB_FIRST -> readMsb(buf, bitOffset, width)
        }
        return FieldRead2(v, PackMark2.PLAIN)
    }

    /** 写入 16 位整数字段；[value] 超出无符号 16 位范围按低 16 位落盘并标 CLAMPED。 */
    fun writeInt16(buf: ByteArray, byteOffset: Int, value: Int, endian: Endian2): PackMark2 {
        if (buf.isEmpty()) return PackMark2.ASSUMED
        if (byteOffset < 0 || byteOffset + 2 > buf.size) return PackMark2.INVALID
        val clamped = value < 0 || value > 0xFFFF
        val v = value and 0xFFFF
        buf[byteOffset] = (v and 0xFF).toByte()
        buf[byteOffset + 1] = ((v ushr 8) and 0xFF).toByte()
        if (endian == Endian2.BE) swap(buf, byteOffset, 2)
        return if (clamped) PackMark2.CLAMPED else PackMark2.PLAIN
    }

    /** 读出 16 位整数字段，返回无符号 0..65535。 */
    fun readInt16(buf: ByteArray, byteOffset: Int, endian: Endian2): FieldRead2 {
        if (buf.isEmpty()) return FieldRead2(0, PackMark2.ASSUMED)
        if (byteOffset < 0 || byteOffset + 2 > buf.size) return FieldRead2(0, PackMark2.INVALID)
        val a = buf[byteOffset].toInt() and 0xFF
        val b = buf[byteOffset + 1].toInt() and 0xFF
        val v = if (endian == Endian2.LE) a or (b shl 8) else b or (a shl 8)
        return FieldRead2(v.toLong(), PackMark2.PLAIN)
    }

    /** 写入 32 位整数字段；按低 32 位两补码落盘。 */
    fun writeInt32(buf: ByteArray, byteOffset: Int, value: Int, endian: Endian2): PackMark2 {
        if (buf.isEmpty()) return PackMark2.ASSUMED
        if (byteOffset < 0 || byteOffset + 4 > buf.size) return PackMark2.INVALID
        val v = value
        buf[byteOffset] = (v and 0xFF).toByte()
        buf[byteOffset + 1] = ((v ushr 8) and 0xFF).toByte()
        buf[byteOffset + 2] = ((v ushr 16) and 0xFF).toByte()
        buf[byteOffset + 3] = ((v ushr 24) and 0xFF).toByte()
        if (endian == Endian2.BE) swap(buf, byteOffset, 4)
        return PackMark2.PLAIN
    }

    /** 读出 32 位整数字段，按无符号 32 位返回 Long。 */
    fun readInt32(buf: ByteArray, byteOffset: Int, endian: Endian2): FieldRead2 {
        if (buf.isEmpty()) return FieldRead2(0, PackMark2.ASSUMED)
        if (byteOffset < 0 || byteOffset + 4 > buf.size) return FieldRead2(0, PackMark2.INVALID)
        val a = buf[byteOffset].toInt() and 0xFF
        val b = buf[byteOffset + 1].toInt() and 0xFF
        val c = buf[byteOffset + 2].toInt() and 0xFF
        val d = buf[byteOffset + 3].toInt() and 0xFF
        val v = if (endian == Endian2.LE) {
            a or (b shl 8) or (c shl 16) or (d shl 24)
        } else {
            d or (c shl 8) or (b shl 16) or (a shl 24)
        }
        return FieldRead2(v.toLong() and 0xFFFFFFFFL, PackMark2.PLAIN)
    }

    /** 位宽掩码；width=64 时返回全 1 位模式（Long 本身即 64 位）。 */
    private fun maskOf(width: Int): Long =
        if (width == MAX_WIDTH) -1L else (1L shl width) - 1L

    private fun writeLsb(buf: ByteArray, bitOffset: Int, width: Int, value: Long) {
        var remaining = width
        var bitIdx = bitOffset
        var v = value
        while (remaining > 0) {
            val byteIdx = bitIdx ushr 3
            val bitInByte = bitIdx and 7
            val bits = min(remaining, 8 - bitInByte)
            val mask = (1 shl bits) - 1
            val chunk = (v and mask.toLong()).toInt()
            val old = buf[byteIdx].toInt() and 0xFF
            val cleared = old and (mask shl bitInByte).inv()
            buf[byteIdx] = (cleared or (chunk shl bitInByte)).toByte()
            v = v shr bits
            remaining -= bits
            bitIdx += bits
        }
    }

    private fun writeMsb(buf: ByteArray, bitOffset: Int, width: Int, value: Long) {
        // MSB 序等价于先把域内位序反转，再按 LSB 序落盘；反转在 Long 内完成，不碰缓冲区外存。
        var rev = 0L
        for (i in 0 until width) {
            val bit = (value ushr i) and 1L
            rev = rev or (bit shl (width - 1 - i))
        }
        writeLsb(buf, bitOffset, width, rev)
    }

    private fun readLsb(buf: ByteArray, bitOffset: Int, width: Int): Long {
        var remaining = width
        var bitIdx = bitOffset
        var out = 0L
        var shift = 0
        while (remaining > 0) {
            val byteIdx = bitIdx ushr 3
            val bitInByte = bitIdx and 7
            val bits = min(remaining, 8 - bitInByte)
            val mask = (1 shl bits) - 1
            val chunk = (buf[byteIdx].toInt() and 0xFF) shr bitInByte and mask
            out = out or (chunk.toLong() shl shift)
            remaining -= bits
            bitIdx += bits
            shift += bits
        }
        return out
    }

    private fun readMsb(buf: ByteArray, bitOffset: Int, width: Int): Long {
        val rev = readLsb(buf, bitOffset, width)
        var out = 0L
        for (i in 0 until width) {
            val bit = (rev ushr i) and 1L
            out = out or (bit shl (width - 1 - i))
        }
        return out
    }

    private fun swap(buf: ByteArray, offset: Int, size: Int) {
        for (i in 0 until size / 2) {
            val j = offset + size - 1 - i
            val tmp = buf[offset + i]
            buf[offset + i] = buf[j]
            buf[j] = tmp
        }
    }
}

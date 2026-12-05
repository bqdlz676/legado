package io.legado.app.core.a2.bitpack2

/**
 * 变长整数内核（LEB128 无符号 + ZigZag 有符号），纯算无流。
 *
 * 为什么单列辅助件：定长位域处理对齐小字段，varint 处理稀疏大整数；两者编码面不同，
 * 但解码回执共用 [VarintRead2] 三态口径，便于上层按同一画像对账。
 */
object Varint2 {

    /** 编码无符号 64 位整数；每字节低 7 位为载荷，最高位为续接位。 */
    fun encodeUVarint(value: Long): ByteArray {
        var v = value
        val out = ArrayList<Byte>()
        do {
            var byte = (v and 0x7F).toInt()
            v = v ushr 7
            if (v != 0L) byte = byte or 0x80
            out.add(byte.toByte())
        } while (v != 0L)
        return out.toByteArray()
    }

    /**
     * 从 [offset] 起解码无符号 varint。
     * 空缓冲 / 起点越界标 ASSUMED；续接位后无字节、载荷超 64 位标 INVALID。
     */
    fun decodeUVarint(bytes: ByteArray, offset: Int): VarintRead2 {
        if (bytes.isEmpty() || offset < 0 || offset >= bytes.size) {
            return VarintRead2(0, 0, PackMark2.ASSUMED)
        }
        var value = 0L
        var shift = 0
        var i = offset
        while (true) {
            if (i >= bytes.size) return VarintRead2(0, i - offset, PackMark2.INVALID)
            val b = bytes[i].toInt() and 0xFF
            if (shift >= 63 && (b and 0x7F) > 1) {
                return VarintRead2(0, i - offset + 1, PackMark2.INVALID)
            }
            value = value or ((b and 0x7F).toLong() shl shift)
            i++
            if (b and 0x80 == 0) return VarintRead2(value, i - offset, PackMark2.PLAIN)
            shift += 7
            if (shift > 63) return VarintRead2(0, i - offset, PackMark2.INVALID)
        }
    }

    /** ZigZag 映射：有符号整数折成无符号小值，0→0、-1→1、1→2、-2→3。 */
    fun zigzagEncode(value: Long): Long = (value shl 1) xor (value shr 63)

    /** ZigZag 逆映射。 */
    fun zigzagDecode(z: Long): Long = (z ushr 1) xor -(z and 1)

    /** 编码有符号整数：先 ZigZag 折成无符号，再走 LEB128。 */
    fun encodeZigzag(value: Long): ByteArray = encodeUVarint(zigzagEncode(value))

    /** 解码有符号 varint：先 LEB128 取出 ZigZag 值，再逆映射。 */
    fun decodeZigzag(bytes: ByteArray, offset: Int): VarintRead2 {
        val raw = decodeUVarint(bytes, offset)
        return if (raw.mark == PackMark2.PLAIN) {
            raw.copy(value = zigzagDecode(raw.value))
        } else {
            raw
        }
    }
}

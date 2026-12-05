package io.legado.app.core.a2.bitfield2

/**
 * 生成低位全 1 的位掩码：width=4 → `0b1111`。
 * width >= 64 时返回全 1 长值（-1L）；width <= 0 返回 0。
 */
fun mask(width: Int): Long = when {
    width >= 64 -> -1L
    width <= 0 -> 0L
    else -> (1L shl width) - 1L
}

/** 字节序列总位数 = 字节数 × 8。 */
fun totalBits(bytes: List<Int>): Int = bytes.size * 8

/** 取某字节序列中线性位序对应的字节下标。 */
fun byteIndexAt(bitStart: Int): Int = bitStart / 8

/** 取某线性位序在其字节内的位偏移（0 = 最低位）。 */
fun bitOffsetInByte(bitStart: Int): Int = bitStart % 8

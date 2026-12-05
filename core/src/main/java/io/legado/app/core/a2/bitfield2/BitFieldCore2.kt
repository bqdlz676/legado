package io.legado.app.core.a2.bitfield2

/**
 * 位域内核：位区间读写、跨字节合并、掩码生成、越界夹取与全零全一校验。
 * 纯函数无 IO 无线程；写入不改动入参数组，返回副本。
 *
 * 位序口径：字节内偏移 0 = 最低位（LSB）；跨字节按线性位序先低后高拼值。
 */
object BitFieldCore2 {

    /**
     * 按字节下标 + 字节内偏移读出位域。
     *
     * @param bytes 原始字节数组
     * @param byteIndex 起始字节下标
     * @param bitOffset 起始字节内偏移（0 = 最低位）
     * @param width 位宽
     */
    fun read(bytes: ByteArray, byteIndex: Int, bitOffset: Int, width: Int): BitRead2 =
        readAt(bytes.map { it.toInt() and 0xFF }, byteIndex * 8 + bitOffset, width)

    /**
     * 按线性位序读出位域。
     *
     * @param bytes 字节序列（0..255）
     * @param bitStart 起始线性位序
     * @param width 位宽；超出末尾夹取到剩余可用位
     */
    fun readAt(bytes: List<Int>, bitStart: Int, width: Int): BitRead2 {
        val total = totalBits(bytes)
        if (bytes.isEmpty()) {
            return BitRead2(0, 0, BitMark2.INVALID, "字节序列为空，无可读位域")
        }
        if (width < 1) {
            return BitRead2(0, 0, BitMark2.INVALID, "位宽小于 1")
        }
        if (bitStart < 0 || bitStart >= total) {
            return BitRead2(0, 0, BitMark2.INVALID, "起始位越界")
        }
        var effWidth = width
        var mark = BitMark2.PLAIN
        var issue: String? = null
        if (bitStart + width > total) {
            effWidth = total - bitStart
            mark = BitMark2.CLAMPED
            issue = "位域超出末尾，宽度夹取到 $effWidth"
        }
        var value = 0L
        for (k in 0 until effWidth) {
            val pos = bitStart + k
            val b = bytes[byteIndexAt(pos)]
            val bit = (b ushr bitOffsetInByte(pos)) and 1
            value = value or (bit.toLong() shl k)
        }
        return BitRead2(value, effWidth, mark, issue)
    }

    /**
     * 按字节下标 + 字节内偏移写入位域，返回字节序列副本。
     */
    fun write(bytes: ByteArray, byteIndex: Int, bitOffset: Int, width: Int, value: Long): BitWrite2 =
        writeAt(bytes.map { it.toInt() and 0xFF }, byteIndex * 8 + bitOffset, width, value)

    /**
     * 按线性位序写入位域；写入值先按生效位宽掩码截断，再逐位落盘。
     */
    fun writeAt(bytes: List<Int>, bitStart: Int, width: Int, value: Long): BitWrite2 {
        val total = totalBits(bytes)
        if (bytes.isEmpty()) {
            return BitWrite2(bytes, BitMark2.INVALID, "字节序列为空，无可写位域")
        }
        if (width < 1) {
            return BitWrite2(bytes, BitMark2.INVALID, "位宽小于 1")
        }
        if (bitStart < 0 || bitStart >= total) {
            return BitWrite2(bytes, BitMark2.INVALID, "起始位越界")
        }
        var effWidth = width
        var mark = BitMark2.PLAIN
        var issue: String? = null
        if (bitStart + width > total) {
            effWidth = total - bitStart
            mark = BitMark2.CLAMPED
            issue = "位域超出末尾，宽度夹取到 $effWidth"
        }
        val out = ArrayList(bytes)
        val masked = value and mask(effWidth)
        for (k in 0 until effWidth) {
            val bit = (masked ushr k) and 1
            val pos = bitStart + k
            val idx = byteIndexAt(pos)
            val off = bitOffsetInByte(pos)
            val cur = out[idx]
            out[idx] = if (bit == 1) cur or (1 shl off) else cur and (1 shl off).inv()
        }
        return BitWrite2(out, mark, issue)
    }

    /**
     * 校验位域填充状态：全零 / 全一互斥，混合态分列零位与一位计数。
     */
    fun checkField(bytes: List<Int>, bitStart: Int, width: Int): BitFieldCheck2 {
        val total = totalBits(bytes)
        if (bytes.isEmpty()) {
            return BitFieldCheck2(FieldState2.EMPTY, 0, 0, BitMark2.ASSUMED, "空位域基线，未读出任何位")
        }
        if (width < 1) {
            return BitFieldCheck2(FieldState2.EMPTY, 0, 0, BitMark2.INVALID, "位宽小于 1")
        }
        if (bitStart < 0 || bitStart >= total) {
            return BitFieldCheck2(FieldState2.EMPTY, 0, 0, BitMark2.INVALID, "起始位越界")
        }
        val effWidth = minOf(width, total - bitStart)
        var zeros = 0
        var ones = 0
        for (k in 0 until effWidth) {
            val pos = bitStart + k
            val bit = (bytes[byteIndexAt(pos)] ushr bitOffsetInByte(pos)) and 1
            if (bit == 1) ones++ else zeros++
        }
        val state = when {
            ones == 0 -> FieldState2.ALL_ZERO
            zeros == 0 -> FieldState2.ALL_ONE
            else -> FieldState2.MIXED
        }
        return BitFieldCheck2(state, zeros, ones, BitMark2.PLAIN, null)
    }
}

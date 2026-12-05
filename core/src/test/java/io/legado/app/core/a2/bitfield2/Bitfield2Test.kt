package io.legado.app.core.a2.bitfield2

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * bitfield2 四件（BitModel2 / BitRules2 / BitFieldCore2 / Bitfield2Stats2）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：位区间读写、跨字节合并、掩码生成；越界夹取记 CLAMPED；
 * 起始越界 / 位宽小于 1 记 INVALID；全零全一互斥分列计数；统计对账。
 */
class Bitfield2Test {

    /** 正例：最低位起第 1 位读出为 1（字节 0b00001010）。 */
    @Test
    fun readSingleBitLsb() {
        val out = BitFieldCore2.read(byteArrayOf(10), 0, 1, 1)
        assertEquals(1L, out.value)
        assertEquals(1, out.width)
        assertEquals(BitMark2.PLAIN, out.mark)
    }

    /** 正例：低 4 位拼出半字节值 10（LSB 先拼）。 */
    @Test
    fun readNibbleLsb() {
        val out = BitFieldCore2.read(byteArrayOf(10), 0, 0, 4)
        assertEquals(10L, out.value)
        assertEquals(4, out.width)
        assertEquals(BitMark2.PLAIN, out.mark)
    }

    /** 正例：跨字节位域合并，bitStart=6 宽 4 读出值 10。 */
    @Test
    fun readCrossByteMerge() {
        val bytes = listOf(177, 58)
        val out = BitFieldCore2.readAt(bytes, 6, 4)
        assertEquals(10L, out.value)
        assertEquals(4, out.width)
        assertEquals(BitMark2.PLAIN, out.mark)
    }

    /** 正例：单位置 1，副本第二位置位，原入参不改动。 */
    @Test
    fun writeSingleBit() {
        val out = BitFieldCore2.write(byteArrayOf(0, 0), 0, 1, 1, 1)
        assertEquals(listOf(2, 0), out.bytes)
        assertEquals(BitMark2.PLAIN, out.mark)
    }

    /** 正例：跨字节写入值 10，副本首字节 128、次字节 2。 */
    @Test
    fun writeCrossByte() {
        val out = BitFieldCore2.writeAt(listOf(0, 0), 6, 4, 10)
        assertEquals(listOf(128, 2), out.bytes)
        assertEquals(BitMark2.PLAIN, out.mark)
    }

    /** 边界：掩码生成 1 位 / 4 位 / 8 位全 1。 */
    @Test
    fun maskGeneration() {
        assertEquals(1L, mask(1))
        assertEquals(15L, mask(4))
        assertEquals(255L, mask(8))
    }

    /** 钳制：位宽超出末尾，夹取到剩余 8 位，值为整字节 170。 */
    @Test
    fun clampedWidthPastEnd() {
        val out = BitFieldCore2.readAt(listOf(170), 0, 12)
        assertEquals(170L, out.value)
        assertEquals(8, out.width)
        assertEquals(BitMark2.CLAMPED, out.mark)
    }

    /** 非法：起始位为负，回执占位不写入。 */
    @Test
    fun invalidNegativeStart() {
        val out = BitFieldCore2.readAt(listOf(1), -1, 1)
        assertEquals(0L, out.value)
        assertEquals(BitMark2.INVALID, out.mark)
    }

    /** 非法：位宽小于 1，回执占位不写入。 */
    @Test
    fun invalidWidthZero() {
        val out = BitFieldCore2.readAt(listOf(1), 0, 0)
        assertEquals(0L, out.value)
        assertEquals(BitMark2.INVALID, out.mark)
    }

    /** 校验：整字节全零，零位 8、一位 0，全零全一互斥。 */
    @Test
    fun checkAllZero() {
        val out = BitFieldCore2.checkField(listOf(0x00), 0, 8)
        assertEquals(FieldState2.ALL_ZERO, out.state)
        assertEquals(8, out.zeroBits)
        assertEquals(0, out.oneBits)
    }

    /** 校验：整字节全一，零位 0、一位 8，全零全一互斥。 */
    @Test
    fun checkAllOne() {
        val out = BitFieldCore2.checkField(listOf(0xFF.toInt()), 0, 8)
        assertEquals(FieldState2.ALL_ONE, out.state)
        assertEquals(0, out.zeroBits)
        assertEquals(8, out.oneBits)
    }

    /** 校验：高低半字节混合，零位 4、一位 4。 */
    @Test
    fun checkMixed() {
        val out = BitFieldCore2.checkField(listOf(0x0F), 0, 8)
        assertEquals(FieldState2.MIXED, out.state)
        assertEquals(4, out.zeroBits)
        assertEquals(4, out.oneBits)
    }

    /** 推定：空序列为空位域基线，记 ASSUMED，不冒充有效读出值。 */
    @Test
    fun checkEmptyAssumed() {
        val out = BitFieldCore2.checkField(emptyList(), 0, 8)
        assertEquals(FieldState2.EMPTY, out.state)
        assertEquals(BitMark2.ASSUMED, out.mark)
    }

    /** 正例：线性位序与字节下标 + 偏移两种读法等价，最高位读出为 1。 */
    @Test
    fun readLinearPositionNormalization() {
        val at = BitFieldCore2.readAt(listOf(177), 7, 1)
        val by = BitFieldCore2.read(byteArrayOf(177.toByte()), 0, 7, 1)
        assertEquals(1L, at.value)
        assertEquals(1L, by.value)
        assertEquals(BitMark2.PLAIN, at.mark)
    }

    /** 统计：读出 / 写入 / 校验与三态分项对账；Empty 基线全零。 */
    @Test
    fun statsRecorderSnapshotAndEmptyBaseline() {
        val recorder = Bitfield2Stats2Recorder()
        recorder.recordRead(BitMark2.PLAIN)
        recorder.recordCheck(BitMark2.ASSUMED)
        recorder.recordWrite(BitMark2.CLAMPED)
        recorder.recordRead(BitMark2.INVALID)
        val snap = recorder.snapshot()
        assertEquals(4, snap.rounds)
        assertEquals(2, snap.readCount)
        assertEquals(1, snap.writeCount)
        assertEquals(1, snap.checkCount)
        assertEquals(1, snap.plainCount)
        assertEquals(1, snap.assumedCount)
        assertEquals(1, snap.clampedCount)
        assertEquals(1, snap.invalidCount)
        assertEquals(Bitfield2Stats2.Empty, Bitfield2Stats2.snapshot(0, 0, 0, 0, 0, 0, 0, 0))
    }
}

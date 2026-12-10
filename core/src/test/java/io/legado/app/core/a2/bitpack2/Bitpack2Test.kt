package io.legado.app.core.a2.bitpack2

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * bitpack2 三件（Bitpack2 定长位域 / Varint2 变长整数 + BitpackStats2）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：LSB / MSB 两种位序、LE / BE 两种字节序固定期望值给十六进制；
 * 位宽与偏移越界标 INVALID 且缓冲区不改写；超位域范围掩码截断标 CLAMPED；空输入标 ASSUMED；
 * varint 续接截断 / 溢出标 INVALID。固定期望值由手工位模式回算。
 */
class Bitpack2Test {

    // —— 正例：定长位域 ——

    /** 正例：8 位域 LSB 序写入 0xAB，整字节落盘为 AB。 */
    @Test
    fun fieldLsbWritesByteValue() {
        val buf = ByteArray(1)
        val mark = Bitpack2.writeField(buf, 0, 8, 0xAB, BitOrder2.LSB_FIRST)
        assertEquals(PackMark2.PLAIN, mark)
        assertArrayEquals(byteArrayOf(0xAB.toByte()), buf)
    }

    /** 正例：4 位域 MSB 序写入 0xB（1011），位反转后低 nibble 为 0xD。 */
    @Test
    fun fieldMsbPackingOrder() {
        val buf = ByteArray(1)
        val mark = Bitpack2.writeField(buf, 0, 4, 0xB, BitOrder2.MSB_FIRST)
        assertEquals(PackMark2.PLAIN, mark)
        assertArrayEquals(byteArrayOf(0x0D), buf)
    }

    /** 正例：10 位域 LSB 序写读回环，读出值 0x3A5 与写入一致。 */
    @Test
    fun fieldReadRoundtripLsb() {
        val buf = ByteArray(2)
        assertEquals(PackMark2.PLAIN, Bitpack2.writeField(buf, 0, 10, 0x3A5, BitOrder2.LSB_FIRST))
        val back = Bitpack2.readField(buf, 0, 10, BitOrder2.LSB_FIRST)
        assertEquals(PackMark2.PLAIN, back.mark)
        assertEquals(0x3A5, back.value)
    }

    // —— 正例：定长整数字节序 ——

    /** 正例：16 位小端 0x1234 落盘为 34 12。 */
    @Test
    fun int16LittleEndianBytes() {
        val buf = ByteArray(2)
        assertEquals(PackMark2.PLAIN, Bitpack2.writeInt16(buf, 0, 0x1234, Endian2.LE))
        assertArrayEquals(byteArrayOf(0x34, 0x12), buf)
        assertEquals(0x1234, Bitpack2.readInt16(buf, 0, Endian2.LE).value)
    }

    /** 正例：16 位大端 0x1234 落盘为 12 34。 */
    @Test
    fun int16BigEndianBytes() {
        val buf = ByteArray(2)
        assertEquals(PackMark2.PLAIN, Bitpack2.writeInt16(buf, 0, 0x1234, Endian2.BE))
        assertArrayEquals(byteArrayOf(0x12, 0x34), buf)
        assertEquals(0x1234, Bitpack2.readInt16(buf, 0, Endian2.BE).value)
    }

    /** 正例：32 位小端 0x12345678 落盘为 78 56 34 12。 */
    @Test
    fun int32LittleEndianBytes() {
        val buf = ByteArray(4)
        assertEquals(PackMark2.PLAIN, Bitpack2.writeInt32(buf, 0, 0x12345678.toInt(), Endian2.LE))
        assertArrayEquals(byteArrayOf(0x78, 0x56, 0x34, 0x12), buf)
        assertEquals(0x12345678L, Bitpack2.readInt32(buf, 0, Endian2.LE).value)
    }

    /** 正例：32 位大端 0x12345678 落盘为 12 34 56 78。 */
    @Test
    fun int32BigEndianBytes() {
        val buf = ByteArray(4)
        assertEquals(PackMark2.PLAIN, Bitpack2.writeInt32(buf, 0, 0x12345678.toInt(), Endian2.BE))
        assertArrayEquals(byteArrayOf(0x12, 0x34, 0x56, 0x78), buf)
        assertEquals(0x12345678L, Bitpack2.readInt32(buf, 0, Endian2.BE).value)
    }

    // —— 正例：varint 固定期望值 ——

    /** 正例：无符号 varint 固定编码 0→00、127→7F、128→80 01、300→AC 02。 */
    @Test
    fun uvarintFixedEncodings() {
        assertArrayEquals(byteArrayOf(0x00), Varint2.encodeUVarint(0))
        assertArrayEquals(byteArrayOf(0x7F), Varint2.encodeUVarint(127))
        assertArrayEquals(byteArrayOf(0x80.toByte(), 0x01), Varint2.encodeUVarint(128))
        assertArrayEquals(byteArrayOf(0xAC.toByte(), 0x02), Varint2.encodeUVarint(300))
    }

    /** 正例：ZigZag 固定映射 0→00、-1→01、1→02、-2→03；03 逆映射回 -2。 */
    @Test
    fun zigzagFixedEncodings() {
        assertArrayEquals(byteArrayOf(0x00), Varint2.encodeZigzag(0))
        assertArrayEquals(byteArrayOf(0x01), Varint2.encodeZigzag(-1))
        assertArrayEquals(byteArrayOf(0x02), Varint2.encodeZigzag(1))
        assertArrayEquals(byteArrayOf(0x03), Varint2.encodeZigzag(-2))
        val back = Varint2.decodeZigzag(byteArrayOf(0x03), 0)
        assertEquals(PackMark2.PLAIN, back.mark)
        assertEquals(-2L, back.value)
        assertEquals(1, back.consumed)
    }

    /** 正例：大整数无符号 / 有符号 varint 写读回环，消费字节数与编码长度一致。 */
    @Test
    fun varintLargeRoundtrip() {
        val raw = Varint2.encodeUVarint(123456789L)
        val decoded = Varint2.decodeUVarint(raw, 0)
        assertEquals(PackMark2.PLAIN, decoded.mark)
        assertEquals(123456789L, decoded.value)
        assertEquals(raw.size, decoded.consumed)

        val z = Varint2.encodeZigzag(-987654L)
        val zBack = Varint2.decodeZigzag(z, 0)
        assertEquals(PackMark2.PLAIN, zBack.mark)
        assertEquals(-987654L, zBack.value)
        assertEquals(z.size, zBack.consumed)
    }

    // —— 边界：跨字节位域与钳制 ——

    /** 边界：12 位域从第 4 位起跨两字节，写读回环保持 0xFFF。 */
    @Test
    fun fieldSpanningTwoBytes() {
        val buf = ByteArray(2)
        assertEquals(PackMark2.PLAIN, Bitpack2.writeField(buf, 4, 12, 0xFFF, BitOrder2.LSB_FIRST))
        val back = Bitpack2.readField(buf, 4, 12, BitOrder2.LSB_FIRST)
        assertEquals(0xFFF, back.value)
    }

    /** 边界：4 位域写入超范围值 0x1F，掩码截断为 0xF，标 CLAMPED。 */
    @Test
    fun overflowValueClampedToMask() {
        val buf = ByteArray(1)
        val mark = Bitpack2.writeField(buf, 0, 4, 0x1F, BitOrder2.LSB_FIRST)
        assertEquals(PackMark2.CLAMPED, mark)
        assertEquals(0xF, Bitpack2.readField(buf, 0, 4, BitOrder2.LSB_FIRST).value)

        val wide = ByteArray(2)
        val wideMark = Bitpack2.writeInt16(wide, 0, 0x10000, Endian2.LE)
        assertEquals(PackMark2.CLAMPED, wideMark)
        assertEquals(0, Bitpack2.readInt16(wide, 0, Endian2.LE).value)
    }

    /** 边界：累加器三态分桶对账；Empty 基线全零，快照与分桶一致。 */
    @Test
    fun recorderSnapshotCounters() {
        val recorder = BitpackStats2Recorder()
        recorder.recordField(PackMark2.PLAIN)
        recorder.recordIntField(PackMark2.CLAMPED)
        recorder.recordVarint(PackMark2.INVALID)
        recorder.recordVarint(PackMark2.ASSUMED)
        val snap = recorder.snapshot()
        assertEquals(4, snap.rounds)
        assertEquals(1, snap.fieldOps)
        assertEquals(1, snap.intFieldOps)
        assertEquals(2, snap.varintOps)
        assertEquals(1, snap.assumedCount)
        assertEquals(1, snap.clampedCount)
        assertEquals(1, snap.invalidCount)
        assertEquals(BitpackStats2.Empty, BitpackStats2Recorder().snapshot())
    }

    // —— 非法：越界与坏编码 ——

    /** 非法：位宽 0 / 65、偏移负、偏移越界均标 INVALID，缓冲区保持全零不改写。 */
    @Test
    fun illegalWidthAndOffsetInvalid() {
        val buf = ByteArray(1)
        assertEquals(PackMark2.INVALID, Bitpack2.writeField(buf, 0, 0, 1, BitOrder2.LSB_FIRST))
        assertEquals(PackMark2.INVALID, Bitpack2.writeField(buf, 0, 65, 1, BitOrder2.LSB_FIRST))
        assertEquals(PackMark2.INVALID, Bitpack2.writeField(buf, -1, 8, 1, BitOrder2.LSB_FIRST))
        assertEquals(PackMark2.INVALID, Bitpack2.writeField(buf, 1, 8, 1, BitOrder2.LSB_FIRST))
        assertArrayEquals(ByteArray(1), buf)
        assertEquals(0, Bitpack2.readField(buf, 1, 8, BitOrder2.LSB_FIRST).value)
        assertEquals(PackMark2.INVALID, Bitpack2.readField(buf, 1, 8, BitOrder2.LSB_FIRST).mark)
    }

    /** 非法：空缓冲标 ASSUMED；varint 续接截断标 INVALID，ZigZag 继承坏态。 */
    @Test
    fun emptyAndTruncatedInputs() {
        val empty = ByteArray(0)
        assertEquals(PackMark2.ASSUMED, Bitpack2.writeField(empty, 0, 8, 1, BitOrder2.LSB_FIRST))
        assertEquals(PackMark2.ASSUMED, Bitpack2.readField(empty, 0, 8, BitOrder2.LSB_FIRST).mark)
        assertEquals(0, Bitpack2.readField(empty, 0, 8, BitOrder2.LSB_FIRST).value)

        val truncated = byteArrayOf(0x80.toByte())
        val cut = Varint2.decodeUVarint(truncated, 0)
        assertEquals(PackMark2.INVALID, cut.mark)
        assertEquals(1, cut.consumed)

        val emptyVarint = Varint2.decodeUVarint(empty, 0)
        assertEquals(PackMark2.ASSUMED, emptyVarint.mark)
        assertEquals(0, emptyVarint.consumed)

        val zCut = Varint2.decodeZigzag(truncated, 0)
        assertTrue(zCut.mark == PackMark2.INVALID)
    }
}

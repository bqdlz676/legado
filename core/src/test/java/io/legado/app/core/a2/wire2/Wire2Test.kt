package io.legado.app.core.a2.wire2

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * wire2 三包件（FrameCodec / WireCodec / WireStatsRecorder）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：长度前缀与实收不符标 truncated 丢弃该帧不死循环；
 * 零长度标 emptyFrame；非法 UTF-8 序列替换并计 replaced；统计支路与平均帧长对账。
 */
class Wire2Test {

    /** 正常：编码后整帧解回，载荷逐字节一致。 */
    @Test
    fun encodeDecodeRoundTripOk() {
        val payload = byteArrayOf(1, 2, 3, 4, 5)
        val frame = FrameCodec.encode(payload)
        val decoded = FrameCodec.decode(frame)
        assertEquals(1, decoded.size)
        assertEquals(FrameOutcome.FRAME_OK, decoded[0].outcome)
        assertArrayEquals(payload, decoded[0].payload)
        assertEquals(payload.size, decoded[0].declaredLength)
    }

    /** 边界：零长度载荷编出空帧，解码标 emptyFrame，载荷为空字节串。 */
    @Test
    fun zeroLengthFrameIsEmptyFrame() {
        val frame = FrameCodec.encode(ByteArray(0))
        val decoded = FrameCodec.decode(frame)
        assertEquals(1, decoded.size)
        assertEquals(FrameOutcome.EMPTY_FRAME, decoded[0].outcome)
        assertArrayEquals(ByteArray(0), decoded[0].payload)
    }

    /** 非法输入：声明长度大于实收，标 truncated，半截载荷随帧丢弃后停止扫描。 */
    @Test
    fun shortBufferIsTruncated() {
        val declared = 5
        val partial = byteArrayOf(9, 8, 7)
        val header = FrameCodec.encode(partial).copyOfRange(0, FrameCodec.HEADER_BYTES)
        // 手工把前缀改成 5，模拟声明 5 实收 3 的截断流。
        header[3] = declared.toByte()
        val stream = header + partial
        val decoded = FrameCodec.decode(stream)
        assertEquals(1, decoded.size)
        assertEquals(FrameOutcome.TRUNCATED, decoded[0].outcome)
        assertEquals(declared, decoded[0].declaredLength)
        assertArrayEquals(partial, decoded[0].payload)
    }

    /** 正常：缓冲内两帧首尾相接，顺序解出两条 OK。 */
    @Test
    fun concatenatedFramesDecodeInOrder() {
        val first = FrameCodec.encode(byteArrayOf(1))
        val second = FrameCodec.encode(byteArrayOf(2, 2))
        val decoded = FrameCodec.decode(first + second)
        assertEquals(2, decoded.size)
        assertEquals(FrameOutcome.FRAME_OK, decoded[0].outcome)
        assertEquals(FrameOutcome.FRAME_OK, decoded[1].outcome)
        assertEquals(1, decoded[0].payload.size)
        assertEquals(2, decoded[1].payload.size)
    }

    /** 边界：末尾不足一帧的残字节不判截断，留待下次拼接。 */
    @Test
    fun incompleteTrailingBytesAreHeld() {
        val decoded = FrameCodec.decode(byteArrayOf(0, 0))
        assertTrue(decoded.isEmpty())
    }

    /** 正常：ASCII 字符串编解码往返一致，零替换。 */
    @Test
    fun asciiEncodeDecodeRoundTrip() {
        val text = "hello, legado"
        val decoded = WireCodec.decode(WireCodec.encode(text))
        assertEquals(text, decoded.text)
        assertEquals(0, decoded.replaced)
        assertTrue(decoded.wellFormed)
    }

    /** 正常：合法中文 UTF-8 解码正确，零替换。 */
    @Test
    fun validUtf8ChineseDecodes() {
        val text = "落文阅读器"
        val decoded = WireCodec.decode(WireCodec.encode(text))
        assertEquals(text, decoded.text)
        assertEquals(0, decoded.replaced)
    }

    /** 非法输入：孤立续接字节判坏，替换符入串并计 replaced，wellFormed 为 false。 */
    @Test
    fun isolatedContinuationIsReplaced() {
        val decoded = WireCodec.decode(byteArrayOf(0x80.toByte()))
        assertEquals(1, decoded.replaced)
        assertFalse(decoded.wellFormed)
        assertTrue(decoded.text.contains('�'))
    }

    /** 非法输入：overlong 双字节编码判坏，不按伪造码点出字。 */
    @Test
    fun overlongSequenceIsReplaced() {
        val decoded = WireCodec.decode(byteArrayOf(0xC0.toByte(), 0x80.toByte()))
        assertEquals(1, decoded.replaced)
        assertFalse(decoded.wellFormed)
    }

    /** 非法输入：代理区码点（U+D800 的三字节编码）判坏并替换。 */
    @Test
    fun surrogateSequenceIsReplaced() {
        val decoded = WireCodec.decode(byteArrayOf(0xED.toByte(), 0xA0.toByte(), 0x80.toByte()))
        assertEquals(1, decoded.replaced)
        assertFalse(decoded.wellFormed)
    }

    /** 边界：空字节串返空文本，替换计数归零。 */
    @Test
    fun emptyBytesDecodeToEmpty() {
        val decoded = WireCodec.decode(ByteArray(0))
        assertEquals("", decoded.text)
        assertEquals(0, decoded.replaced)
        assertTrue(decoded.wellFormed)
    }

    /** 对账：三类帧支路与平均帧长对账；replaced 批量登记累加；Empty 归零。 */
    @Test
    fun statsRecorderMatchesBranches() {
        val recorder = WireStatsRecorder()
        recorder.recordFrame(FrameOutcome.FRAME_OK, 4)
        recorder.recordFrame(FrameOutcome.EMPTY_FRAME, 0)
        recorder.recordFrame(FrameOutcome.TRUNCATED, 2)
        recorder.recordReplaced(3)
        val stats = recorder.snapshot()
        assertEquals(3L, stats.frames)
        assertEquals(1L, stats.truncated)
        assertEquals(1L, stats.emptyFrames)
        assertEquals(3L, stats.replaced)
        assertEquals(2.0, stats.averagePayloadLength, 1e-9)
        assertFalse(WireStats.Empty === stats)
        assertEquals(0.0, WireStats.Empty.averagePayloadLength, 1e-9)
    }
}

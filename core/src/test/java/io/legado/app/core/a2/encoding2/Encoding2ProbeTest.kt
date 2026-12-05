package io.legado.app.core.a2.encoding2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.text.Charsets.UTF_8

/**
 * encoding2 三件（Encoding2Probe / Encoding2ByteGram / Encoding2Stats2）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：BOM 长前缀优先；无 BOM 先过 UTF-8 严格校验，再退
 * GBK 双字节校验；尾部半截字符标 CLAMPED；两头都不成立标 INVALID + UNKNOWN；
 * 统计快照按编码名与三态逐项对账。
 */
class Encoding2ProbeTest {

    // ── 正例 ──────────────────────────────────────────────────────────────

    /** 正常：纯 ASCII 样本判 UTF-8，无半截无非法字节。 */
    @Test
    fun asciiBytesAssumedUtf8() {
        val result = Encoding2Probe.probe(byteArrayOf(0x61, 0x62))
        assertEquals("UTF-8", result.encoding)
        assertEquals(Encoding2State.ASSUMED, result.state)
        assertEquals(0, result.halfCharCount)
        assertEquals(0, result.invalidByteCount)
        assertFalse(result.noSample)
    }

    /** 正常：UTF-8 三字节中文序列完整合法，判 UTF-8。 */
    @Test
    fun utf8ChineseValid() {
        val bytes = "你好".toByteArray(UTF_8)
        val result = Encoding2Probe.probe(bytes)
        assertEquals("UTF-8", result.encoding)
        assertEquals(Encoding2State.ASSUMED, result.state)
        assertEquals(0, result.invalidByteCount)
    }

    /** 正常：GBK 双字节“你好”（C4 E3 BA C3）判 GBK。 */
    @Test
    fun gbkChineseValid() {
        val result = Encoding2Probe.probe(
            byteArrayOf(0xC4.toByte(), 0xE3.toByte(), 0xBA.toByte(), 0xC3.toByte()),
        )
        assertEquals("GBK", result.encoding)
        assertEquals(Encoding2State.ASSUMED, result.state)
        assertEquals(0, result.invalidByteCount)
    }

    /** 正常：UTF-8 BOM 三字节头命中，记录 BOM 长度 3。 */
    @Test
    fun utf8BomDetected() {
        val result = Encoding2Probe.probe(
            byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte(), 0x61),
        )
        assertEquals("UTF-8", result.encoding)
        assertEquals(3, result.bomLength)
        assertEquals(Encoding2State.ASSUMED, result.state)
    }

    /** 正常：UTF-16LE BOM 两字节头命中，编码与长度分别落账。 */
    @Test
    fun utf16LeBomDetected() {
        val result = Encoding2Probe.probe(byteArrayOf(0xFF.toByte(), 0xFE.toByte()))
        assertEquals("UTF-16LE", result.encoding)
        assertEquals(2, result.bomLength)
        assertEquals(Encoding2State.ASSUMED, result.state)
    }

    /** 正常：ASCII 同时满足两套规则时优先归 UTF-8。 */
    @Test
    fun asciiPrefersUtf8() {
        val result = Encoding2Probe.probe(byteArrayOf(0x48, 0x69))
        assertEquals("UTF-8", result.encoding)
        assertEquals(Encoding2State.ASSUMED, result.state)
    }

    /** 正常：BOM 证据优先于正文字节形态，头截 BOM 后不再被正文推翻。 */
    @Test
    fun bomWinsOverBody() {
        val result = Encoding2Probe.probe(
            byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte(), 0xC4.toByte(), 0xE3.toByte()),
        )
        assertEquals("UTF-8", result.encoding)
        assertEquals(3, result.bomLength)
    }

    // ── 边界 ───────────────────────────────────────────────────────────────

    /** 边界：单字节 ASCII 合法。 */
    @Test
    fun singleAsciiByte() {
        val result = Encoding2Probe.probe(byteArrayOf(0x41))
        assertEquals("UTF-8", result.encoding)
        assertEquals(Encoding2State.ASSUMED, result.state)
    }

    /** 边界：UTF-8 三字节序列只到第二字节，尾部半截字符标 CLAMPED。 */
    @Test
    fun utf8HalfTrailClamped() {
        val result = Encoding2Probe.probe(byteArrayOf(0xE4.toByte(), 0xBD.toByte()))
        assertEquals("UTF-8", result.encoding)
        assertEquals(Encoding2State.CLAMPED, result.state)
        assertEquals(1, result.halfCharCount)
        assertEquals(0, result.invalidByteCount)
    }

    /** 边界：GBK 引导字节落尾无后续字节，UTF-8 不成立后按 GBK 半截标 CLAMPED。 */
    @Test
    fun gbkHalfLeadClamped() {
        val result = Encoding2Probe.probe(byteArrayOf(0x81.toByte()))
        assertEquals("GBK", result.encoding)
        assertEquals(Encoding2State.CLAMPED, result.state)
        assertEquals(1, result.halfCharCount)
    }

    /** 边界：孤立后续字节 0x80 两头都不落地，判 INVALID + UNKNOWN。 */
    @Test
    fun standaloneTrailIsInvalid() {
        val result = Encoding2Probe.probe(byteArrayOf(0x80.toByte()))
        assertEquals(Encoding2Probe.UNKNOWN, result.encoding)
        assertEquals(Encoding2State.INVALID, result.state)
        assertTrue(result.invalidByteCount > 0)
    }

    /** 边界：二进制垃圾字节两头非法，回执带回非法字节计数。 */
    @Test
    fun binaryGarbageInvalid() {
        val result = Encoding2Probe.probe(byteArrayOf(0xFF.toByte(), 0x80.toByte()))
        assertEquals(Encoding2Probe.UNKNOWN, result.encoding)
        assertEquals(Encoding2State.INVALID, result.state)
        assertEquals(4, result.invalidByteCount)
    }

    // ── 非法 ───────────────────────────────────────────────────────────────

    /** 非法：空样本判 INVALID，noSample 置位，编码 UNKNOWN。 */
    @Test
    fun emptySampleInvalid() {
        val result = Encoding2Probe.probe(ByteArray(0))
        assertEquals(Encoding2Probe.UNKNOWN, result.encoding)
        assertEquals(Encoding2State.INVALID, result.state)
        assertTrue(result.noSample)
        assertEquals(0, result.bomLength)
    }

    /** 统计：UTF-8、GBK、BOM 三份样本分别落账，推定份数对齐。 */
    @Test
    fun statsRecorderAccumulatesByEncoding() {
        val recorder = Encoding2Stats2Recorder()
        recorder.record(Encoding2Probe.probe("你好".toByteArray(UTF_8)))
        recorder.record(
            Encoding2Probe.probe(byteArrayOf(0xC4.toByte(), 0xE3.toByte(), 0xBA.toByte(), 0xC3.toByte())),
        )
        recorder.record(
            Encoding2Probe.probe(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte(), 0x61)),
        )
        val snap = recorder.snapshot()
        assertEquals(3, snap.probeCount)
        assertEquals(2, snap.utf8Count)
        assertEquals(1, snap.gbkCount)
        assertEquals(1, snap.bomCount)
        assertEquals(3, snap.assumedCount)
        assertEquals(0, snap.clampedCount)
        assertEquals(0, snap.invalidCount)
    }

    /** 非法：空记录器快照与 Empty 基线一致，不除零不猜编码。 */
    @Test
    fun emptySnapshotBaseline() {
        val recorder = Encoding2Stats2Recorder()
        assertEquals(Encoding2Stats2.Empty, recorder.snapshot())
    }
}

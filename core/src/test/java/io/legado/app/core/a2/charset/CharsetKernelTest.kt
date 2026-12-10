package io.legado.app.core.a2.charset

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 编码嗅探通用层纯函数单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：BOM 四族识别与字节序、无 BOM none、GBK / BIG5 / UTF-8 规则打分、
 * 空样本 noSample 兜底、低置信标记、BOM 冲突以 BOM 为准、阈值边界、统计计数。每条用例标注
 * 「改坏哪条生产规则会让它红」。
 */
class CharsetKernelTest {

    /** UTF-8 BOM 三字节夹具。 */
    private val utf8Bom = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte())

    /** 快捷取某编码候选置信度；不存在返回 -1（红点：候选表漏编码会直接暴露）。 */
    private fun confidenceOf(candidates: List<Score.Candidate>, encoding: String): Int =
        candidates.firstOrNull { it.encoding == encoding }?.confidence ?: -1

    @Test
    fun `①UTF-8 BOM 命中编码名与长度`() {
        // 红点：BOM 前缀匹配错位、长度算成 0 或 3 之外，断言会红。
        val bytes = utf8Bom + byteArrayOf(0x41)
        val result = Bom.detect(bytes)
        assertTrue(result.present)
        assertEquals("UTF-8", result.encoding)
        assertEquals(3, result.bomLength)
        assertFalse(result.bomsConflict)
    }

    @Test
    fun `②UTF-16 大小端字节序各自识别`() {
        // 红点：LE/BE 前缀接反，或两族都判成同一个端，断言会红。
        val le = Bom.detect(byteArrayOf(0xFF.toByte(), 0xFE.toByte()))
        assertEquals("UTF-16LE", le.encoding)
        assertEquals(2, le.bomLength)
        val be = Bom.detect(byteArrayOf(0xFE.toByte(), 0xFF.toByte(), 0x41))
        assertEquals("UTF-16BE", be.encoding)
        assertEquals(2, be.bomLength)
    }

    @Test
    fun `③无 BOM 返回 none 且长度为零`() {
        // 红点：纯正文被误判出 BOM，或 none 态仍带长度，断言会红。
        val result = Bom.detect(byteArrayOf(0x41, 0x42, 0x43))
        assertFalse(result.present)
        assertEquals(Bom.NONE, result.encoding)
        assertEquals(0, result.bomLength)
    }

    @Test
    fun `④GBK 双字节样本打高分且居首`() {
        // 红点：lead/trail 区间判错，GBK 覆盖率掉档或被其他编码反超，断言会红。
        val bytes = byteArrayOf(0x81.toByte(), 0x40, 0x81.toByte(), 0x40, 0x81.toByte(), 0x40, 0x81.toByte(), 0x40)
        val outcome = Score.score(bytes) as Score.Outcome.Scored
        val top = outcome.candidates.first()
        assertEquals(Score.GBK, top.encoding)
        assertTrue("GBK 置信度应 ≥80，实得 ${top.confidence}", top.confidence >= 80)
    }

    @Test
    fun `⑤BIG5 双字节样本打高分`() {
        // 红点：BIG5 lead 下界 0xA4 或 trail 双段区间判错，覆盖率不达标，断言会红。
        val bytes = byteArrayOf(0xA4.toByte(), 0x40, 0xA4.toByte(), 0x40, 0xA4.toByte(), 0x40, 0xA4.toByte(), 0x40)
        val outcome = Score.score(bytes) as Score.Outcome.Scored
        val big5 = outcome.candidates.first { it.encoding == Score.BIG5 }
        assertTrue("BIG5 置信度应 ≥80，实得 ${big5.confidence}", big5.confidence >= 80)
    }

    @Test
    fun `⑥UTF-8 中文三字节序列打高分`() {
        // 红点：UTF-8 三字节 lead/continuation 构形判错，合法中文序列被吃成非法，断言会红。
        val bytes = byteArrayOf(0xE4.toByte(), 0xB8.toByte(), 0xAD.toByte(), 0xE6.toByte(), 0x96.toByte(), 0x87.toByte())
        val outcome = Score.score(bytes) as Score.Outcome.Scored
        val utf8 = outcome.candidates.first { it.encoding == Score.UTF8 }
        assertTrue("UTF-8 置信度应 ≥80，实得 ${utf8.confidence}", utf8.confidence >= 80)
    }

    @Test
    fun `⑦空样本判 noSample 并兜底 UTF-8`() {
        // 红点：空表走打分分支出零候选，或兜底编码不是 UTF-8，断言会红。
        val scoreOutcome = Score.score(ByteArray(0))
        assertTrue(scoreOutcome is Score.Outcome.NoSample)
        val decision = Decide.decide(ByteArray(0))
        assertTrue(decision.noSample)
        assertEquals(Score.UTF8, decision.encoding)
        assertEquals(0, decision.confidence)
    }

    @Test
    fun `⑧全非法字节低置信仍返回最优候选`() {
        // 红点：低置信直接返回空编码，或低置信标记没置位，断言会红。
        val decision = Decide.decide(byteArrayOf(0xFF.toByte(), 0x80.toByte()))
        assertTrue(decision.lowConfidence)
        assertTrue(decision.candidates.isNotEmpty())
        assertTrue(decision.encoding.isNotEmpty())
    }

    @Test
    fun `⑨BOM 与声明冲突标记冲突且以 BOM 为准`() {
        // 红点：冲突时被声明编码带偏，或冲突标记漏置，断言会红。
        val decision = Decide.decide(utf8Bom + byteArrayOf(0x41), declared = "GBK")
        assertTrue(decision.bomsConflict)
        assertEquals("UTF-8", decision.encoding)
        assertEquals(Decide.Basis.BOM, decision.basis)
    }

    @Test
    fun `⑩置信度阈值边界等于放行低于标记`() {
        // 红点：阈值用 > 而非 ≥ 判边界，或阈值注入越界不回落，等于阈值一侧被误标低置信，断言会红。
        val bytes = byteArrayOf(0x81.toByte(), 0x40, 0xFF.toByte())
        val outcome = Score.score(bytes) as Score.Outcome.Scored
        val top = outcome.candidates.first()
        val atBoundary = Decide.decide(bytes, threshold = top.confidence)
        assertFalse("等于阈值不应低置信", atBoundary.lowConfidence)
        val belowBoundary = Decide.decide(bytes, threshold = top.confidence + 1)
        assertTrue("高于置信度一档应低置信", belowBoundary.lowConfidence)
    }

    @Test
    fun `⑪统计快照计数与平均置信度一致 Empty 归零`() {
        // 红点：计数串桶（低置信/冲突/空样本混计）、平均置信度除零或不归零，断言会红。
        val recorder = CharsetStats.Recorder()
        val conflict = Decide.decide(utf8Bom + byteArrayOf(0x41), declared = "GBK")
        val low = Decide.decide(byteArrayOf(0xFF.toByte(), 0x80.toByte()))
        val empty = Decide.decide(ByteArray(0))
        recorder.record(conflict)
        recorder.record(low)
        recorder.record(empty)

        val snapshot = recorder.snapshot()
        assertEquals(3, snapshot.hitCount)
        assertEquals(2, snapshot.perEncoding[Score.UTF8])
        assertEquals(1, snapshot.lowConfidenceCount)
        assertEquals(1, snapshot.bomsConflictCount)
        assertEquals(1, snapshot.noSampleCount)
        assertEquals((100 + 0 + 0) / 3, snapshot.averageConfidence)

        val blank = CharsetStats.Recorder().snapshot()
        assertEquals(CharsetStats.Empty, blank)
        assertEquals(0, blank.averageConfidence)
    }
}

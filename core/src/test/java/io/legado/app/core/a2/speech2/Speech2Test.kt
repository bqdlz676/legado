package io.legado.app.core.a2.speech2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 朗读分块与标记统计单测：锁定短句归并、超限封口、超长句二次切、非法目标时长、
 * 句读切分、空文本、区间越界收口、负停顿收口、统计对账与空集归零。
 * 纯 JVM，无 android / ui 依赖。
 */
class Speech2Test {

    /** 取有效分块结果；Invalid 直接让断言失败，假绿即被打断。 */
    private fun builtOf(outcome: ChunkOutcome): ChunkOutcome.Built =
        requireNotNull(outcome as? ChunkOutcome.Built)

    @Test
    fun `short sentences merge into one block`() {
        // 断言①：两条短句时长合计不超目标，并入同一块，unitCount 记 2。
        val outcome = SpeechChunker.chunkUnits(
            listOf(SpeechUnit("春眠不觉晓。", 1.0), SpeechUnit("处处闻啼鸟！", 0.8)),
            targetDuration = 2.0,
        )
        val built = builtOf(outcome)
        assertEquals(1, built.chunks.size)
        assertEquals(2, built.chunks.first().unitCount)
        assertFalse(built.chunks.first().resplit)
        assertEquals(1.8, built.chunks.first().duration, 1e-9)
    }

    @Test
    fun `overfull sentence opens a new block`() {
        // 断言②：当前块再加下一句会超目标则封口新开；第三句并入新块。
        val outcome = SpeechChunker.chunkUnits(
            listOf(
                SpeechUnit("甲句。", 1.2),
                SpeechUnit("乙句。", 1.2),
                SpeechUnit("丙句。", 0.5),
            ),
            targetDuration = 2.0,
        )
        val built = builtOf(outcome)
        assertEquals(2, built.chunks.size)
        assertEquals(1, built.chunks[0].unitCount)
        assertEquals(2, built.chunks[1].unitCount)
    }

    @Test
    fun `overlong sentence is resplit and flagged`() {
        // 断言③：单句时长三倍于目标，二次切成三片，原句记 1 条 resplit，片上标记 resplit。
        val outcome = SpeechChunker.chunkUnits(
            listOf(SpeechUnit("超长句子内容一二三四五六七八九十。", 6.0)),
            targetDuration = 2.0,
        )
        val built = builtOf(outcome)
        assertEquals(3, built.chunks.size)
        assertEquals(1, built.resplitCount)
        assertTrue(built.chunks.all { it.resplit })
    }

    @Test
    fun `resplit pieces each stay within target duration`() {
        // 断言④：二次切分后每片时长不超目标；片时长为原句时长均分。
        val outcome = SpeechChunker.chunkUnits(
            listOf(SpeechUnit("一二三四五六七八九十。", 5.0)),
            targetDuration = 2.0,
        )
        val built = builtOf(outcome)
        assertTrue(built.chunks.all { it.duration <= 2.0 + 1e-9 })
        assertEquals(5.0, built.chunks.sumOf { it.duration }, 1e-9)
    }

    @Test
    fun `target duration zero is invalid`() {
        // 断言⑤：目标时长为 0 判 Invalid；无法定块，不出空壳块。
        assertTrue(
            SpeechChunker.chunkUnits(listOf(SpeechUnit("甲句。", 1.0)), targetDuration = 0.0)
                    is ChunkOutcome.Invalid,
        )
    }

    @Test
    fun `negative target duration is invalid`() {
        // 断言⑥：负目标时长同判 Invalid；堵住脏参数把块时长压成负值。
        assertTrue(
            SpeechChunker.splitText("甲句。", targetDuration = -1.0) is ChunkOutcome.Invalid,
        )
    }

    @Test
    fun `bad speech rate factor is invalid`() {
        // 断言⑦：语速系数 <=0 判 Invalid；堵住除零与脏估算系数。
        assertTrue(
            SpeechChunker.splitText("甲句。", targetDuration = 5.0, charsPerSecond = 0.0)
                    is ChunkOutcome.Invalid,
        )
    }

    @Test
    fun `sentences split on end punctuation and keep order`() {
        // 断言⑧：句读标点切句后按原文顺序拼回；三条短句合并成一块，文本与拼接一致。
        val outcome = SpeechChunker.splitText(
            "春眠不觉晓。处处闻啼鸟！夜来风雨声？",
            targetDuration = 10.0,
            charsPerSecond = 4.5,
        )
        val built = builtOf(outcome)
        assertEquals(1, built.chunks.size)
        assertEquals(3, built.chunks.first().unitCount)
        assertEquals("春眠不觉晓。处处闻啼鸟！夜来风雨声？", built.chunks.first().text)
    }

    @Test
    fun `blank text yields empty built chunks`() {
        // 断言⑨：空白文本仍是有效输入，产出空块序列，不算 Invalid。
        val built = builtOf(SpeechChunker.splitText("  　", targetDuration = 5.0))
        assertTrue(built.chunks.isEmpty())
        assertEquals(0, built.resplitCount)
    }

    @Test
    fun `mark keeps in-range interval`() {
        // 断言⑩：区间在长度内原样保留，clamped 为 false。
        val mark = SpeechMarks.make(textLength = 10, start = 2, end = 6, pauseAfter = 0.4)
        assertEquals(2, mark.highlightStart)
        assertEquals(6, mark.highlightEnd)
        assertFalse(mark.clamped)
        assertEquals(0.4, mark.pauseAfter, 1e-9)
    }

    @Test
    fun `negative start clamped to zero`() {
        // 断言⑪：起点为负钳到 0，标 clamped。
        val mark = SpeechMarks.make(textLength = 10, start = -3, end = 6, pauseAfter = 0.2)
        assertEquals(0, mark.highlightStart)
        assertEquals(6, mark.highlightEnd)
        assertTrue(mark.clamped)
    }

    @Test
    fun `end beyond length clamped to length`() {
        // 断言⑫：终点越界钳到文本长度，标 clamped。
        val mark = SpeechMarks.make(textLength = 10, start = 4, end = 99, pauseAfter = 0.2)
        assertEquals(4, mark.highlightStart)
        assertEquals(10, mark.highlightEnd)
        assertTrue(mark.clamped)
    }

    @Test
    fun `reversed interval swapped and clamped`() {
        // 断言⑬：起点终点倒置先交换，再标 clamped；区间语义统一为 [lo, hi)。
        val mark = SpeechMarks.make(textLength = 10, start = 8, end = 3, pauseAfter = 0.2)
        assertEquals(3, mark.highlightStart)
        assertEquals(8, mark.highlightEnd)
        assertTrue(mark.clamped)
    }

    @Test
    fun `negative pause clamped to zero`() {
        // 断言⑭：负停顿收口为 0，并标 clamped；停顿不允许倒流。
        val mark = SpeechMarks.make(textLength = 10, start = 1, end = 4, pauseAfter = -0.5)
        assertEquals(0.0, mark.pauseAfter, 1e-9)
        assertTrue(mark.clamped)
    }

    @Test
    fun `recorder reconciles counts and average`() {
        // 断言⑮：一批正常块、一批二次切块、两条收口标记、一条 invalid，逐项对账均值。
        val recorder = SpeechStatsRecorder()
        recorder.addBuilt(
            builtOf(
                SpeechChunker.chunkUnits(
                    listOf(SpeechUnit("甲句。", 1.0), SpeechUnit("乙句。", 0.8)),
                    targetDuration = 2.0,
                ),
            ),
            clampedMarks = 2,
        )
        recorder.addBuilt(
            builtOf(
                SpeechChunker.chunkUnits(
                    listOf(SpeechUnit("超长句。", 6.0)),
                    targetDuration = 2.0,
                ),
            ),
        )
        recorder.addInvalid()
        val stats = recorder.snapshot()
        assertEquals(4, stats.chunkCount)
        assertEquals(1, stats.resplitCount)
        assertEquals(2, stats.clampedCount)
        assertEquals(1, stats.invalidCount)
        assertEquals(7.8, stats.totalDuration, 1e-9)
        assertEquals(1.95, stats.avgChunkDuration, 1e-9)
    }

    @Test
    fun `empty stats snapshot is zero without division`() {
        // 断言⑯：空累加器快照全归零；块数为零不走除法，均值为 0。
        val stats = SpeechStatsRecorder().snapshot()
        assertEquals(SpeechStats.Empty, stats)
        assertEquals(0, stats.chunkCount)
        assertEquals(0.0, stats.avgChunkDuration, 1e-9)
    }
}

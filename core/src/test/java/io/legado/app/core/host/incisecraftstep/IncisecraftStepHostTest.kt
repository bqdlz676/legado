package io.legado.app.core.host.incisecraftstep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 刻纹分阶 Host 单测。
 * 覆盖：五阶落档、四档边界归属（归低阶）、非法入参、幂等、空态、边界命中标记。
 */
class IncisecraftStepHostTest {

    private val host = IncisecraftStepHost()
    private val stats = IncisecraftStepStats()

    @Test
    fun `浅刻落入开坯阶`() {
        val r = host.classify(0.10)
        assertTrue(r.isValid)
        assertEquals(1, r.stageIndex)
        assertEquals("开坯", r.stageLabel)
    }

    @Test
    fun `中等刻深落入粗刻阶`() {
        val r = host.classify(0.40)
        assertEquals(2, r.stageIndex)
    }

    @Test
    fun `较细刻深落入细刻阶`() {
        val r = host.classify(0.90)
        assertEquals(3, r.stageIndex)
    }

    @Test
    fun `深槽落入阴刻填色阶`() {
        val r = host.classify(1.60)
        assertEquals(4, r.stageIndex)
    }

    @Test
    fun `超深走刀落入打磨阶`() {
        val r = host.classify(3.00)
        assertEquals(5, r.stageIndex)
    }

    @Test
    fun `边界零点二归低阶开坯`() {
        // 口径：左开右闭，边界值归低阶，0.20 仍记开坯
        val r = host.classify(0.20)
        assertEquals(1, r.stageIndex)
        assertTrue(r.hitBoundary)
    }

    @Test
    fun `边界零点六归低阶粗刻`() {
        val r = host.classify(0.60)
        assertEquals(2, r.stageIndex)
        assertTrue(r.hitBoundary)
    }

    @Test
    fun `边界一点二归低阶细刻`() {
        val r = host.classify(1.20)
        assertEquals(3, r.stageIndex)
        assertTrue(r.hitBoundary)
    }

    @Test
    fun `边界二点零归低阶阴刻填色`() {
        val r = host.classify(2.00)
        assertEquals(4, r.stageIndex)
        assertTrue(r.hitBoundary)
    }

    @Test
    fun `零刻深归入开坯`() {
        val r = host.classify(0.0)
        assertEquals(1, r.stageIndex)
    }

    @Test
    fun `负深度判非法不抛异常`() {
        val r = host.classify(-0.5)
        assertFalse(r.isValid)
        assertEquals(IncisecraftStepCode.NEGATIVE_DEPTH, r.status)
    }

    @Test
    fun `NaN 刻深判非有限值`() {
        val r = host.classify(Double.NaN)
        assertEquals(IncisecraftStepCode.NOT_FINITE, r.status)
    }

    @Test
    fun `超上限刻深判越限`() {
        val r = host.classify(80.0)
        assertEquals(IncisecraftStepCode.OVER_LIMIT, r.status)
    }

    @Test
    fun `同刻深两次落阶一致幂等`() {
        val first = host.classify(0.90)
        val second = host.classify(0.90)
        assertEquals(first, second)
    }

    @Test
    fun `空批次汇总不抛异常`() {
        val summary = stats.summarize(emptyList())
        assertEquals(0, summary.total)
        assertEquals(0, summary.validCount)
        assertEquals(0.0, summary.avgDepth, 1e-9)
    }

    @Test
    fun `批量落阶保持输入次序`() {
        val results = host.classifyBatch(listOf(0.10, 1.60, 0.40))
        assertEquals(3, results.size)
        assertEquals(1, results[0].stageIndex)
        assertEquals(4, results[1].stageIndex)
        assertEquals(2, results[2].stageIndex)
    }

    @Test
    fun `非边界刻深不打命中标记`() {
        val r = host.classify(0.40)
        assertFalse(r.hitBoundary)
    }

    @Test
    fun `各阶计数补齐五档零值`() {
        val results = host.classifyBatch(listOf(0.10, 0.10, 3.00))
        val counts = stats.fullStageCounts(results)
        assertEquals(2, counts[1])
        assertEquals(0, counts[2])
        assertEquals(1, counts[5])
    }
}

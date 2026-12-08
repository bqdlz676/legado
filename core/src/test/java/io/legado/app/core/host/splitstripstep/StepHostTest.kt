package io.legado.app.core.host.splitstripstep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 劈篾分阶测试：覆盖五档落阶、四条边界归属、非法入参、幂等与批量统计。
 * 边界口径：8.0 / 4.0 / 2.0 / 0.8 一律归更细一档。
 */
class StepHostTest {

    @Test
    fun `宽于 8 毫米入粗篾`() {
        assertEquals(StepTier.ROUGH, StepHost.classify(StepInput(10.0)).tier)
    }

    @Test
    fun `4 到 8 毫米之间入中篾`() {
        assertEquals(StepTier.MEDIUM, StepHost.classify(StepInput(6.0)).tier)
    }

    @Test
    fun `2 到 4 毫米之间入细篾`() {
        assertEquals(StepTier.FINE, StepHost.classify(StepInput(3.0)).tier)
    }

    @Test
    fun `0_8 到 2 毫米之间入丝篾`() {
        assertEquals(StepTier.SILK, StepHost.classify(StepInput(1.5)).tier)
    }

    @Test
    fun `窄于 0_8 毫米入发丝篾`() {
        assertEquals(StepTier.HAIR, StepHost.classify(StepInput(0.5)).tier)
    }

    @Test
    fun `边界 8 0 归中篾`() {
        assertEquals(StepTier.MEDIUM, StepHost.classify(StepInput(8.0)).tier)
    }

    @Test
    fun `边界 4 0 归细篾`() {
        assertEquals(StepTier.FINE, StepHost.classify(StepInput(4.0)).tier)
    }

    @Test
    fun `边界 2 0 归丝篾`() {
        assertEquals(StepTier.SILK, StepHost.classify(StepInput(2.0)).tier)
    }

    @Test
    fun `边界 0_8 归发丝篾`() {
        assertEquals(StepTier.HAIR, StepHost.classify(StepInput(0.8)).tier)
    }

    @Test
    fun `宽度 NaN 判 INVALID 错误码 S201`() {
        val result = StepHost.classify(StepInput(Double.NaN))
        assertEquals(StepTier.INVALID, result.tier)
        assertEquals("S201", result.errorCode)
    }

    @Test
    fun `非正宽度判 INVALID 错误码 S202`() {
        val result = StepHost.classify(StepInput(-2.0))
        assertEquals("S202", result.errorCode)
        assertEquals(StepTier.INVALID, StepHost.classify(StepInput(0.0)).tier)
    }

    @Test
    fun `极宽数值仍落粗篾档`() {
        assertEquals(StepTier.ROUGH, StepHost.classify(StepInput(100.0)).tier)
    }

    @Test
    fun `极微正值落发丝篾档`() {
        assertEquals(StepTier.HAIR, StepHost.classify(StepInput(1e-9)).tier)
    }

    @Test
    fun `同一宽度两次分阶幂等一致`() {
        val first = StepHost.classify(StepInput(3.5))
        val second = StepHost.classify(StepInput(3.5))
        assertEquals(first.tier, second.tier)
        assertEquals(first.order, second.order)
    }

    @Test
    fun `分阶链路对脏数据不抛异常`() {
        val caught = runCatching {
            StepHost.classifyAll(listOf(StepInput(Double.NaN), StepInput(-1.0), StepInput(3.0)))
        }
        assertTrue(caught.isSuccess)
        assertNotNull(caught.getOrNull())
    }

    @Test
    fun `批量归集统计各档条数`() {
        val results = StepHost.classifyAll(
            listOf(StepInput(10.0), StepInput(6.0), StepInput(3.0), StepInput(1.5), StepInput(0.5))
        )
        val summary = StepStats.summarize(results)
        assertEquals(5, summary.validCount)
        assertEquals(1, summary.buckets.first { it.tier == StepTier.ROUGH }.count)
        assertTrue(summary.fineRatio > 0.0)
    }

    @Test
    fun `空清单汇总返回零值`() {
        val summary = StepStats.summarize(emptyList())
        assertEquals(0, summary.totalCount)
        assertEquals(StepTier.INVALID, summary.coarsestTier)
    }

    @Test
    fun `档位复核方法与直接分阶结果一致`() {
        assertTrue(StepHost.matchesTier(6.0, StepTier.MEDIUM))
        assertTrue(StepHost.matchesTier(0.8, StepTier.HAIR))
    }
}

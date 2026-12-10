package io.legado.app.core.host.mirrorboxstep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * mirrorboxstep 测试：覆盖五阶正常落阶、四条分界的等值归属、边界（0 / 1 / NaN / 无穷）、
 * 非法入参、幂等、空态与统计画像；等值归属按左闭右开写死断言。
 */
class MirrorboxstepHostTest {

    private val host = MirrorboxstepHost()

    @Test
    fun `零值落素阶`() {
        val m = host.classify(0.0)
        assertEquals(MirrorboxStep.Su, m.step)
        assertEquals(0, m.index)
    }

    @Test
    fun `素阶中段仍落素`() {
        val m = host.classify(0.1)
        assertEquals(MirrorboxStep.Su, m.step)
    }

    @Test
    fun `等于分界零点二归入淡阶`() {
        // 左闭右开：0.2 不属于素段，归入上一阶淡
        val m = host.classify(0.2)
        assertEquals(MirrorboxStep.Dan, m.step)
        assertTrue(m.boundaryHit)
    }

    @Test
    fun `淡阶中段落淡`() {
        val m = host.classify(0.3)
        assertEquals(MirrorboxStep.Dan, m.step)
        assertEquals(0.2, m.lower, 1e-9)
        assertEquals(0.4, m.upper, 1e-9)
    }

    @Test
    fun `等于分界零点四归入匀阶`() {
        val m = host.classify(0.4)
        assertEquals(MirrorboxStep.Yun, m.step)
        assertTrue(m.boundaryHit)
    }

    @Test
    fun `匀阶中段落匀`() {
        val m = host.classify(0.5)
        assertEquals(MirrorboxStep.Yun, m.step)
    }

    @Test
    fun `等于分界零点六归入浓阶`() {
        val m = host.classify(0.6)
        assertEquals(MirrorboxStep.Nong, m.step)
        assertTrue(m.boundaryHit)
    }

    @Test
    fun `浓阶中段落浓`() {
        val m = host.classify(0.7)
        assertEquals(MirrorboxStep.Nong, m.step)
    }

    @Test
    fun `等于分界零点八归入酽阶`() {
        val m = host.classify(0.8)
        assertEquals(MirrorboxStep.Yan, m.step)
        assertTrue(m.boundaryHit)
    }

    @Test
    fun `上界一闭归入酽阶`() {
        val m = host.classify(1.0)
        assertEquals(MirrorboxStep.Yan, m.step)
        assertEquals(0.8, m.lower, 1e-9)
        assertEquals(1.0, m.upper, 1e-9)
    }

    @Test
    fun `负值归因越界低`() {
        val m = host.classify(-0.1)
        assertEquals(MirrorboxstepCode.OutOfRangeLow, m.code)
        assertEquals(MirrorboxstepStage.Failed, m.stage)
    }

    @Test
    fun `大于一归因越界高`() {
        val m = host.classify(1.2)
        assertEquals(MirrorboxstepCode.OutOfRangeHigh, m.code)
    }

    @Test
    fun `NaN 归因 NonFinite`() {
        val m = host.classify(Double.NaN)
        assertEquals(MirrorboxstepCode.NonFinite, m.code)
    }

    @Test
    fun `无穷值归因 NonFinite`() {
        val m = host.classify(Double.POSITIVE_INFINITY)
        assertEquals(MirrorboxstepCode.NonFinite, m.code)
    }

    @Test
    fun `非边界值不记临界命中`() {
        val m = host.classify(0.3)
        assertFalse(m.boundaryHit)
    }

    @Test
    fun `同一入参两次落阶幂等相等`() {
        assertEquals(host.classify(0.55), host.classify(0.55))
    }

    @Test
    fun `空态占位可直接持有不崩`() {
        val empty = MirrorboxstepModel.Empty
        assertEquals(MirrorboxstepStage.Empty, empty.stage)
        assertTrue(empty.message.isNotEmpty())
    }

    @Test
    fun `序号反查命中与越界回退`() {
        assertEquals(MirrorboxStep.Nong, MirrorboxStep.byIndex(3))
        assertNull(MirrorboxStep.byIndex(9))
    }

    @Test
    fun `批量落阶逐条透传`() {
        val list = host.classifyAll(listOf(0.1, 0.5, 0.9))
        assertEquals(3, list.size)
        assertEquals(MirrorboxStep.Su, list[0].step)
        assertEquals(MirrorboxStep.Yun, list[1].step)
        assertEquals(MirrorboxStep.Yan, list[2].step)
    }

    @Test
    fun `统计画像汇总阶次分布与临界命中`() {
        val models = host.classifyAll(listOf(0.1, 0.2, 0.5, 0.8))
        val stats = MirrorboxstepStats.snapshot(models)
        assertEquals(4, stats.total)
        assertEquals(1, stats.stepCounts[MirrorboxStep.Su])
        assertEquals(1, stats.stepCounts[MirrorboxStep.Dan])
        assertEquals(2, stats.boundaryHits)
    }

    @Test
    fun `空列表统计回退 Empty 画像`() {
        assertEquals(MirrorboxstepStats.Empty, MirrorboxstepStats.snapshot(emptyList()))
    }
}

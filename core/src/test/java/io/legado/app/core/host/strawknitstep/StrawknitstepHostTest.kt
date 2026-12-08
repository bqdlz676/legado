package io.legado.app.core.host.strawknitstep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 编缀分阶包测试。
 * 覆盖：正常落阶、四道边界值归属（写死归高阶）、边界内侧临近值、量程端点、
 * 非法入参（负/NaN/无穷）、边界标志、差距值、幂等、分布汇总与工序顺序巡检。
 */
class StrawknitstepHostTest {

    private val host = StrawknitstepHost()
    private val stats = StrawknitstepStats()

    // 低密度归理草阶
    @Test
    fun lowDensityOrganize() {
        val m = host.classify(3.0)
        assertEquals(1, m.stageCode)
        assertEquals("理草", m.stageName)
    }

    // 边界 8 束/掌：归高阶打结（下界闭区间），不归理草
    @Test
    fun boundary8GoesKnot() {
        val m = host.classify(8.0)
        assertEquals(2, m.stageCode)
        assertTrue(m.onBoundary)
    }

    // 边界 16：归高阶编片
    @Test
    fun boundary16GoesWeave() {
        val m = host.classify(16.0)
        assertEquals(3, m.stageCode)
        assertTrue(m.onBoundary)
    }

    // 边界 24：归高阶缀合成衣
    @Test
    fun boundary24GoesAssemble() {
        val m = host.classify(24.0)
        assertEquals(4, m.stageCode)
        assertTrue(m.onBoundary)
    }

    // 边界 32：归高阶扎领带
    @Test
    fun boundary32GoesTie() {
        val m = host.classify(32.0)
        assertEquals(5, m.stageCode)
        assertTrue(m.onBoundary)
    }

    // 15.9 仍在打结阶：边界内侧临近值不得越阶
    @Test
    fun justBelow16Knot() {
        val m = host.classify(15.9)
        assertEquals(2, m.stageCode)
        assertFalse(m.onBoundary)
    }

    // 23.9 仍在编片阶
    @Test
    fun justBelow24Weave() {
        val m = host.classify(23.9)
        assertEquals(3, m.stageCode)
    }

    // 31.9 仍在缀合成衣阶
    @Test
    fun justBelow32Assemble() {
        val m = host.classify(31.9)
        assertEquals(4, m.stageCode)
    }

    // 量程端点 0：归理草
    @Test
    fun zeroDensityOrganize() {
        val m = host.classify(0.0)
        assertEquals(1, m.stageCode)
    }

    // 量程端点 64：归扎领带
    @Test
    fun maxDensityTie() {
        val m = host.classify(64.0)
        assertEquals(5, m.stageCode)
    }

    // 负密度：错误码 201，不抛异常
    @Test
    fun negativeDensityError201() {
        val m = host.classify(-2.0)
        assertEquals(201, m.errorCode)
        assertFalse(m.isValid)
    }

    // NaN 密度：错误码 204
    @Test
    fun nanDensityError204() {
        val m = host.classify(Double.NaN)
        assertEquals(204, m.errorCode)
    }

    // 正无穷密度：错误码 204
    @Test
    fun infiniteDensityError204() {
        val m = host.classify(Double.POSITIVE_INFINITY)
        assertEquals(204, m.errorCode)
    }

    // 非边界密度：onBoundary 标志为假
    @Test
    fun boundaryFlagFalseOffBoundary() {
        val m = host.classify(10.0)
        assertFalse(m.onBoundary)
    }

    // 距下一阶差距：打结阶距 16 还差 6 束/掌
    @Test
    fun gapToNextComputed() {
        val m = host.classify(10.0)
        assertEquals(6.0, m.gapToNext, 1e-9)
    }

    // 最高阶差距为 0：无更高阶可升
    @Test
    fun topStageGapZero() {
        val m = host.classify(40.0)
        assertEquals(0.0, m.gapToNext, 1e-9)
    }

    // 幂等：同一密度连判两次结果相等
    @Test
    fun idempotentRepeatedClassifyEqual() {
        val first = host.classify(17.5)
        val second = host.classify(17.5)
        assertEquals(first, second)
    }

    // 分布汇总：各阶件数按档位编号入账
    @Test
    fun statsStageTally() {
        val items = listOf(
            host.classify(3.0),
            host.classify(9.0),
            host.classify(17.0),
            host.classify(25.0),
            host.classify(33.0)
        )
        val s = stats.summarize(items)
        assertEquals(5, s.validCount)
        assertEquals(1, s.stageTally[1])
        assertEquals(1, s.stageTally[3])
        assertEquals(5, s.highestStage)
        assertEquals(1, s.lowestStage)
    }

    // 边界命中占比：两个样本里一个边界点
    @Test
    fun boundaryRatioCounted() {
        val items = listOf(host.classify(8.0), host.classify(9.0))
        assertEquals(1, stats.summarize(items).boundaryHits)
        assertEquals(0.5, stats.boundaryRatio(items), 1e-9)
    }

    // 工序顺序巡检：只升不降判真，出现回退判假
    @Test
    fun nonDecreasingStageCheck() {
        val ordered = listOf(host.classify(3.0), host.classify(10.0), host.classify(20.0))
        assertTrue(stats.isNonDecreasingStages(ordered))
        val rolledBack = listOf(host.classify(20.0), host.classify(10.0))
        assertFalse(stats.isNonDecreasingStages(rolledBack))
    }

    // 主路径：7.99 贴近 8 边界内侧，仍办理草阶，不命中边界标志。
    @Test
    fun justBelow8Organize() {
        val m = host.classify(7.99)
        assertEquals(1, m.stageCode)
        assertFalse(m.onBoundary)
    }

    // 边界：密度 64.1 超量程上限，判量程越界 201，不落工序阶。
    @Test
    fun aboveMaxDensityError201() {
        val m = host.classify(64.1)
        assertEquals(201, m.errorCode)
        assertFalse(m.isValid)
    }
}

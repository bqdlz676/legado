package io.legado.app.core.host.cocoonboilstep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 煮茧分阶测试：覆盖五阶落阶、边界值归高阶、NaN 无效、批次汇总与幂等。
 */
class CocoonBoilHostTest {

    private fun batch(temps: List<Double>) = CocoonBoilModel.fromTemperatures("B-1", temps)

    @Test
    fun `常温二十度落入选茧阶`() {
        assertEquals(0, CocoonBoilHost.classify(20.0))
    }

    @Test
    fun `边界二十五度归高阶煮茧`() {
        // 左闭右开：达到 25.0 即入煮茧，不留在选茧
        assertEquals(1, CocoonBoilHost.classify(25.0))
    }

    @Test
    fun `中段四十度落在煮茧阶`() {
        assertEquals(1, CocoonBoilHost.classify(40.0))
    }

    @Test
    fun `边界七十度归高阶索绪`() {
        assertEquals(2, CocoonBoilHost.classify(70.0))
    }

    @Test
    fun `边界九十度归高阶缫丝`() {
        assertEquals(3, CocoonBoilHost.classify(90.0))
    }

    @Test
    fun `边界一百度归高阶络丝`() {
        assertEquals(4, CocoonBoilHost.classify(100.0))
    }

    @Test
    fun `沸水以上落络丝阶`() {
        assertEquals(4, CocoonBoilHost.classify(105.0))
    }

    @Test
    fun `NaN 样本落为无效下标`() {
        assertEquals(-1, CocoonBoilHost.classify(Double.NaN))
    }

    @Test
    fun `批次五阶各计一次`() {
        val stats = CocoonBoilHost.summarize(
            batch(listOf(20.0, 30.0, 70.0, 95.0, 100.0))
        )
        assertEquals(CocoonBoilStats.OK, stats.errorCode)
        assertEquals(5, stats.total)
        stats.stages.forEach { assertEquals(1, it.count) }
    }

    @Test
    fun `空批次退回空错误码`() {
        val stats = CocoonBoilHost.summarize(batch(emptyList()))
        assertEquals(CocoonBoilStats.ERR_EMPTY, stats.errorCode)
        assertEquals(0, stats.total)
    }

    @Test
    fun `两次汇总结果一致 幂等`() {
        val temps = listOf(30.0, 80.0, 99.0)
        val first = CocoonBoilHost.summarize(batch(temps))
        val second = CocoonBoilHost.summarize(batch(temps))
        assertEquals(first.total, second.total)
        assertEquals(first.invalidCount, second.invalidCount)
        assertEquals(first.stages.map { it.count }, second.stages.map { it.count })
    }

    @Test
    fun `同温样本集中一阶计数`() {
        val stats = CocoonBoilHost.summarize(batch(listOf(50.0, 55.0, 58.0)))
        assertEquals(3, stats.stages[1].count)
    }

    @Test
    fun `极高温九百九十九度落络丝`() {
        assertEquals(4, CocoonBoilHost.classify(999.0))
    }

    @Test
    fun `极低温零下十度落选茧`() {
        assertEquals(0, CocoonBoilHost.classify(-10.0))
    }

    @Test
    fun `单个 NaN 记无效计数 其余照常落阶`() {
        val stats = CocoonBoilHost.summarize(
            batch(listOf(30.0, Double.NaN, 80.0, 95.0))
        )
        assertEquals(1, stats.invalidCount)
        assertEquals(3, stats.total)
    }

    @Test
    fun `阶名反查 越界返回未知阶`() {
        assertEquals("煮茧", CocoonBoilHost.stageName(1))
        assertEquals("未知阶", CocoonBoilHost.stageName(99))
    }

    @Test
    fun `整批均为非数值退回非数值错误码`() {
        val stats = CocoonBoilHost.summarize(
            batch(listOf(Double.NaN, Double.POSITIVE_INFINITY))
        )
        assertEquals(CocoonBoilStats.ERR_NON_FINITE, stats.errorCode)
        assertTrue(stagesAllZero(stats))
    }

    @Test
    fun `混合批次有效样本仍可采用`() {
        val stats = CocoonBoilHost.summarize(
            batch(listOf(20.0, Double.NaN, 100.0))
        )
        assertTrue(stats.hasValidSample)
        assertEquals(2, stats.total)
    }

    @Test
    fun `纯温度列表工厂 主路径保留批次号与温度顺序`() {
        val model = CocoonBoilModel.fromTemperatures("b1", listOf(24.0, 60.0, 85.0, 95.0, 101.0))
        assertEquals("b1", model.batchId)
        assertEquals(5, model.samples.size)
        assertEquals("P1", model.samples[0].timeLabel)
        assertEquals("P5", model.samples[4].timeLabel)
        assertEquals(listOf("P1", "P2", "P3", "P4", "P5"), model.sampleLabels())
        assertEquals(101.0, model.samples[4].temperature, 1e-9)
        assertEquals(listOf(24.0, 60.0, 85.0, 95.0, 101.0), model.temperatures)
    }

    @Test
    fun `纯温度列表工厂 空列表返回空模型不抛异常`() {
        val model = CocoonBoilModel.fromTemperatures("b0", emptyList())
        assertTrue(model.samples.isEmpty())
        assertTrue(model.temperatures.isEmpty())
    }

    @Test
    fun `纯温度列表工厂 单点温度逐字相等`() {
        val model = CocoonBoilModel.fromTemperatures("b2", listOf(85.5))
        assertEquals(1, model.samples.size)
        assertEquals(85.5, model.samples[0].temperature, 1e-9)
        assertEquals("P1", model.samples[0].timeLabel)
    }

    @Test
    fun `阈值二十五与七十度两侧落阶`() {
        assertEquals(0, CocoonBoilHost.classify(24.9))
        assertEquals("选茧", CocoonBoilHost.stageName(CocoonBoilHost.classify(24.9)))
        assertEquals(1, CocoonBoilHost.classify(25.0))
        assertEquals("煮茧", CocoonBoilHost.stageName(CocoonBoilHost.classify(25.0)))
        assertEquals(1, CocoonBoilHost.classify(69.9))
        assertEquals("煮茧", CocoonBoilHost.stageName(CocoonBoilHost.classify(69.9)))
        assertEquals(2, CocoonBoilHost.classify(70.0))
        assertEquals("索绪", CocoonBoilHost.stageName(CocoonBoilHost.classify(70.0)))
    }

    @Test
    fun `阈值九十与一百度两侧落阶`() {
        assertEquals(2, CocoonBoilHost.classify(89.9))
        assertEquals("索绪", CocoonBoilHost.stageName(CocoonBoilHost.classify(89.9)))
        assertEquals(3, CocoonBoilHost.classify(90.0))
        assertEquals("缫丝", CocoonBoilHost.stageName(CocoonBoilHost.classify(90.0)))
        assertEquals(3, CocoonBoilHost.classify(99.9))
        assertEquals("缫丝", CocoonBoilHost.stageName(CocoonBoilHost.classify(99.9)))
        assertEquals(4, CocoonBoilHost.classify(100.0))
        assertEquals("络丝", CocoonBoilHost.stageName(CocoonBoilHost.classify(100.0)))
    }

    @Test
    fun `全量落阶列表 有效无效逐条对齐`() {
        val stages = CocoonBoilHost.classifyAll(listOf(20.0, Double.NaN, 70.0, 100.0))
        assertEquals(listOf(0, -1, 2, 4), stages)
    }

    @Test
    fun `边界温度计数 恰好命中四档边界`() {
        assertEquals(
            3,
            CocoonBoilHost.boundaryCount(listOf(25.0, 40.0, 70.0, 90.0, 95.0))
        )
        assertTrue(CocoonBoilHost.isBoundary(25.0))
        assertFalse(CocoonBoilHost.isBoundary(24.9))
    }

    @Test
    fun `空批次汇总标记无有效样本`() {
        val stats = CocoonBoilHost.summarize(batch(emptyList()))
        assertEquals(CocoonBoilStats.ERR_EMPTY, stats.errorCode)
        assertEquals(0, stats.total)
        assertFalse(stats.hasValidSample)
        assertEquals(0, stats.sampleTotal)
        assertTrue(stagesAllZero(stats))
    }

    private fun stagesAllZero(stats: CocoonBoilStats): Boolean =
        stats.stages.all { it.count == 0 }
}

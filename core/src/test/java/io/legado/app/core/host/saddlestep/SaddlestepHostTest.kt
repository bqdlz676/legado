package io.legado.app.core.host.saddlestep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 脚力分阶宿主测试（JUnit4）。
 * 覆盖：五档正例、四个边界值归属（下界归本档）、上界开区间、非法里程、
 * NaN/无穷/负值、幂等、空态、统计汇总。断言落到具体档位与错误码。
 */
class SaddlestepHostTest {

    private val host = SaddlestepHost()

    @Test
    fun `不足三十公里落缓行`() {
        val state = host.classify(10.0, 0L)
        assertEquals(StepCode.OK, state.code)
        assertEquals(StepBand.HOBBLE, state.band)
    }

    @Test
    fun `三十公里整归常行下界归本档`() {
        val state = host.classify(30.0, 0L)
        assertEquals(StepBand.STEADY, state.band)
        assertEquals(30.0, state.lowerKm, 1e-9)
    }

    @Test
    fun `五十九点九九仍在常行上界开区间`() {
        val state = host.classify(59.99, 0L)
        assertEquals(StepBand.STEADY, state.band)
    }

    @Test
    fun `六十公里整归疾行`() {
        val state = host.classify(60.0, 0L)
        assertEquals(StepBand.TROT, state.band)
    }

    @Test
    fun `九十九点九九仍在疾行`() {
        val state = host.classify(99.99, 0L)
        assertEquals(StepBand.TROT, state.band)
    }

    @Test
    fun `一百公里整归驰驿`() {
        val state = host.classify(100.0, 0L)
        assertEquals(StepBand.EXPRESS, state.band)
    }

    @Test
    fun `一百四十九点九九仍在驰驿`() {
        val state = host.classify(149.99, 0L)
        assertEquals(StepBand.EXPRESS, state.band)
    }

    @Test
    fun `一百五十公里整归飞递`() {
        val state = host.classify(150.0, 0L)
        assertEquals(StepBand.FLY, state.band)
    }

    @Test
    fun `两百二十公里落飞递无上界`() {
        val state = host.classify(220.0, 0L)
        assertEquals(StepBand.FLY, state.band)
    }

    @Test
    fun `零里程合法落缓行`() {
        val state = host.classify(0.0, 0L)
        assertEquals(StepCode.OK, state.code)
        assertEquals(StepBand.HOBBLE, state.band)
    }

    @Test
    fun `负里程判负值非法`() {
        val state = host.classify(-5.0, 0L)
        assertEquals(StepCode.NEGATIVE_MILEAGE, state.code)
        assertNull(state.band)
    }

    @Test
    fun `NaN 里程判非数值非法`() {
        val state = host.classify(Double.NaN, 0L)
        assertEquals(StepCode.NAN_MILEAGE, state.code)
    }

    @Test
    fun `无穷里程判不可度量非法`() {
        val state = host.classify(Double.POSITIVE_INFINITY, 0L)
        assertEquals(StepCode.INFINITE_MILEAGE, state.code)
    }

    @Test
    fun `同一里程两次落阶结果一致幂等`() {
        val first = host.classify(75.0, 3L)
        val second = host.classify(75.0, 8L)
        assertEquals(first.band, second.band)
        assertEquals(first.lowerKm, second.lowerKm, 1e-9)
        assertEquals(first.upperKm, second.upperKm, 1e-9)
    }

    @Test
    fun `档位汉文名非空`() {
        for (band in StepBand.values()) {
            assertTrue(band.label.isNotEmpty())
        }
    }

    @Test
    fun `空状态 band 为空里程归零`() {
        val empty = host.emptyState()
        assertNull(empty.band)
        assertEquals(0.0, empty.mileageKm, 1e-9)
    }

    @Test
    fun `bandOf 对负值返回空`() {
        assertNull(host.bandOf(-1.0))
    }

    @Test
    fun `批量分阶汇总档位计数正确`() {
        val states = host.classifyAll(listOf(10.0, 30.0, 60.0, 100.0, 150.0, -1.0), 0L)
        val stats = StepStats.fromStates(states)
        assertEquals(6, stats.samples)
        assertEquals(5, stats.validSamples)
        assertEquals(1, stats.hobbleCount)
        assertEquals(1, stats.steadyCount)
        assertEquals(1, stats.trotCount)
        assertEquals(1, stats.expressCount)
        assertEquals(1, stats.flyCount)
    }

    @Test
    fun `空统计件计数全零`() {
        assertEquals(0, StepStats.Empty.validSamples)
        assertEquals(0.0, StepStats.Empty.avgMileageKm, 1e-9)
    }

    // 主路径：疾行档落阶后取随行建议，换马间隔 70 公里、步速「小跑」。
    @Test
    fun `trot advice carries relay interval and pace label`() {
        val state = host.classify(75.0, 0L)
        val advice = host.adviceFor(state)
        assertEquals(70.0, advice!!.relayEveryKm, 1e-9)
        assertEquals("小跑", advice.paceLabel)
    }

    // 边界：有限档取上下界中点；飞递无上界按下界加三十公里作参照。
    @Test
    fun `median mileage is midpoint or fly lower plus thirty`() {
        assertEquals(45.0, host.medianMileage(StepBand.STEADY), 1e-9)
        assertEquals(180.0, host.medianMileage(StepBand.FLY), 1e-9)
    }
}

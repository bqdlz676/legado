package io.legado.app.core.host.potterybowlform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * potterybowlform 宿主测试：覆盖正常换算、边界（零/负/NaN/极大/极微）、非法入参、幂等与空态。
 * 数值断言带容差：浮点公式经 π 与除法放大，不宜按逐位相等比较。
 */
class PotterybowlformHostTest {

    private val validSpec = PotterybowlformSpec(rimDiameterMm = 120.0, footDiameterMm = 60.0, heightMm = 70.0)

    @Test
    fun `正常规格返回 Ready 状态`() {
        val host = PotterybowlformHost()
        val state = host.measure(validSpec)
        assertTrue(state is PotterybowlformState.Ready)
    }

    @Test
    fun `母口周长等于圆周率乘口径`() {
        val host = PotterybowlformHost()
        val ready = host.measure(validSpec) as PotterybowlformState.Ready
        val expected = Math.PI * 120.0
        assertEquals(expected, ready.metrics.rimCircumferenceMm, 1e-6)
    }

    @Test
    fun `碗腔容积按圆台公式计算`() {
        val host = PotterybowlformHost()
        val ready = host.measure(validSpec) as PotterybowlformState.Ready
        val r = 60.0
        val f = 30.0
        val volumeMm3 = Math.PI * 70.0 / 3.0 * (r * r + r * f + f * f)
        assertEquals(volumeMm3 / 1000.0, ready.metrics.cavityVolumeMl, 1e-6)
    }

    @Test
    fun `需泥量随容积密度与冗余系数放大`() {
        val host = PotterybowlformHost()
        val ready = host.measure(validSpec) as PotterybowlformState.Ready
        val expected = ready.metrics.cavityVolumeMl * 1.8 * 1.18
        assertEquals(expected, ready.metrics.clayNeededGram, 1e-6)
        assertTrue(ready.metrics.clayNeededGram > ready.metrics.cavityVolumeMl)
    }

    @Test
    fun `三尺寸全零判为空规格`() {
        val host = PotterybowlformHost()
        val state = host.measure(PotterybowlformSpec(0.0, 0.0, 0.0))
        val invalid = state as PotterybowlformState.Invalid
        assertEquals(PotterybowlformErrorCode.EMPTY_INPUT, invalid.code)
    }

    @Test
    fun `零口径判口径非正`() {
        val host = PotterybowlformHost()
        val state = host.measure(PotterybowlformSpec(0.0, 60.0, 70.0))
        assertEquals(PotterybowlformErrorCode.RIM_NON_POSITIVE, (state as PotterybowlformState.Invalid).code)
    }

    @Test
    fun `负底径判底径非正`() {
        val host = PotterybowlformHost()
        val state = host.measure(PotterybowlformSpec(120.0, -6.0, 70.0))
        assertEquals(PotterybowlformErrorCode.FOOT_NON_POSITIVE, (state as PotterybowlformState.Invalid).code)
    }

    @Test
    fun `负高度判高度非正`() {
        val host = PotterybowlformHost()
        val state = host.measure(PotterybowlformSpec(120.0, 60.0, -7.0))
        assertEquals(PotterybowlformErrorCode.HEIGHT_NON_POSITIVE, (state as PotterybowlformState.Invalid).code)
    }

    @Test
    fun `口径等于底径判收分不成立`() {
        val host = PotterybowlformHost()
        val state = host.measure(PotterybowlformSpec(60.0, 60.0, 70.0))
        assertEquals(
            PotterybowlformErrorCode.RIM_NOT_LARGER_THAN_FOOT,
            (state as PotterybowlformState.Invalid).code
        )
    }

    @Test
    fun `口径小于底径判收分不成立`() {
        val host = PotterybowlformHost()
        val state = host.measure(PotterybowlformSpec(50.0, 60.0, 70.0))
        assertEquals(
            PotterybowlformErrorCode.RIM_NOT_LARGER_THAN_FOOT,
            (state as PotterybowlformState.Invalid).code
        )
    }

    @Test
    fun `NaN 口径判 NaN 输入`() {
        val host = PotterybowlformHost()
        val state = host.measure(PotterybowlformSpec(Double.NaN, 60.0, 70.0))
        assertEquals(PotterybowlformErrorCode.NAN_INPUT, (state as PotterybowlformState.Invalid).code)
    }

    @Test
    fun `口径超上限判区间越界`() {
        val host = PotterybowlformHost()
        val state = host.measure(PotterybowlformSpec(500.0, 60.0, 70.0))
        assertEquals(PotterybowlformErrorCode.RIM_OUT_OF_RANGE, (state as PotterybowlformState.Invalid).code)
    }

    @Test
    fun `口径极微低于下限判区间越界`() {
        val host = PotterybowlformHost()
        val state = host.measure(PotterybowlformSpec(5.0, 4.0, 20.0))
        assertEquals(PotterybowlformErrorCode.RIM_OUT_OF_RANGE, (state as PotterybowlformState.Invalid).code)
    }

    @Test
    fun `底径超上限判区间越界`() {
        val host = PotterybowlformHost()
        val state = host.measure(PotterybowlformSpec(350.0, 320.0, 70.0))
        assertEquals(PotterybowlformErrorCode.FOOT_OUT_OF_RANGE, (state as PotterybowlformState.Invalid).code)
    }

    @Test
    fun `高度超上限判区间越界`() {
        val host = PotterybowlformHost()
        val state = host.measure(PotterybowlformSpec(120.0, 60.0, 300.0))
        assertEquals(PotterybowlformErrorCode.HEIGHT_OUT_OF_RANGE, (state as PotterybowlformState.Invalid).code)
    }

    @Test
    fun `下限边界尺寸可通过校验`() {
        val host = PotterybowlformHost()
        val state = host.measure(PotterybowlformSpec(30.0, 10.0, 10.0))
        assertTrue(state is PotterybowlformState.Ready)
    }

    @Test
    fun `同一规格连续换算结果幂等一致`() {
        val host = PotterybowlformHost()
        val first = host.measure(validSpec) as PotterybowlformState.Ready
        val second = host.measure(validSpec) as PotterybowlformState.Ready
        assertEquals(first.metrics.cavityVolumeMl, second.metrics.cavityVolumeMl, 1e-12)
        assertEquals(first.metrics.clayNeededGram, second.metrics.clayNeededGram, 1e-12)
    }

    @Test
    fun `Reset 后回到空态`() {
        val host = PotterybowlformHost()
        host.measure(validSpec)
        val state = host.reset()
        assertTrue(state is PotterybowlformState.Empty)
    }

    @Test
    fun `统计件累计成功与失败计数`() {
        val host = PotterybowlformHost()
        host.measure(validSpec)
        host.measure(PotterybowlformSpec(0.0, 0.0, 0.0))
        val stats = host.stats()
        assertEquals(1, stats.readyCount)
        assertEquals(1, stats.invalidCount)
    }

    @Test
    fun `spec predicates ratios label`() {
        val s = validSpec
        assertTrue(s.allPositive())
        assertTrue(s.rimInRange())
        assertTrue(s.footInRange())
        assertTrue(s.heightInRange())
        assertEquals(60.0, s.diameterSpreadMm(), 1e-9)
        assertEquals(70.0 / 120.0, s.heightToRimRatio(), 1e-9)
        assertEquals("盆", s.sizeLabel())
        assertEquals("碗", PotterybowlformSpec(90.0, 50.0, 60.0).sizeLabel())
        assertEquals("盏", PotterybowlformSpec(50.0, 30.0, 40.0).sizeLabel())
        assertFalse(PotterybowlformSpec(0.0, 0.0, 0.0).allPositive())
    }

    @Test
    fun `metrics ratios summary batch`() {
        val host = PotterybowlformHost()
        val ready = host.measure(validSpec) as PotterybowlformState.Ready
        val m = ready.metrics
        assertEquals(1.8 * 1.18, m.clayPerMl, 1e-9)
        assertEquals(2.0, m.flareRatio, 1e-9)
        assertEquals(m.cavityVolumeMl / 70.0, m.volumePerHeightMm, 1e-9)
        assertTrue(host.summarize(ready).contains("毫升"))

        val batch = host.measureAll(listOf(validSpec, PotterybowlformSpec(0.0, 0.0, 0.0)))
        assertEquals(2, batch.size)
        assertEquals(2, host.summarizeAll(batch).size)
        // why：measureAll 逐条经 measure 刷新 currentState（PotterybowlformHost.kt L29-33、L54-55），第二条零规格落 Invalid，末态随最后一条为 Invalid；旧值为旧主件行为。
        assertTrue(host.state() is PotterybowlformState.Invalid)
    }
}

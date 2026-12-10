package io.legado.app.core.host.klindomeform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

// 测试层：JUnit4，只断言具体数值或布尔；覆盖正常、边界、非法入参、幂等、空态六类。
// 为什么不用占位断言：每条用例都落到可核对的派生量，失败时能直接定位是哪条公式跑偏。

class KlindomeFormHostTest {

    private val host = KlindomeFormHost()

    @Test
    fun `合法入参返回 Ready 且码为 READY`() {
        val state = host.evaluate(10.0, 6.0, 3.0)
        assertTrue(state is KlindomeFormState.Ready)
        val stats = (state as KlindomeFormState.Ready).stats
        assertEquals(KlindomeFormCode.READY, stats.code)
    }

    @Test
    fun `容坯量与基准数均为正`() {
        val state = host.evaluate(10.0, 6.0, 3.0)
        val stats = (state as KlindomeFormState.Ready).stats
        assertTrue(stats.chamberVolume > 0.0)
        assertTrue(stats.capacityUnits > 0.0)
    }

    @Test
    fun `升温均匀度落在 0 到 100 之间`() {
        val state = host.evaluate(10.0, 6.0, 3.0)
        val stats = (state as KlindomeFormState.Ready).stats
        assertTrue(stats.uniformity >= 0.0)
        assertTrue(stats.uniformity <= 100.0)
    }

    @Test
    fun `直墙高度取半宽`() {
        val state = host.evaluate(10.0, 6.0, 3.0)
        val stats = (state as KlindomeFormState.Ready).stats
        assertEquals(3.0, stats.wallHeight, 1e-9)
    }

    @Test
    fun `长宽比等于长除以宽`() {
        val state = host.evaluate(10.0, 6.0, 3.0)
        val stats = (state as KlindomeFormState.Ready).stats
        assertEquals(10.0 / 6.0, stats.aspectRatio, 1e-9)
    }

    @Test
    fun `拱顶应力指数为正`() {
        val state = host.evaluate(10.0, 6.0, 3.0)
        val stats = (state as KlindomeFormState.Ready).stats
        assertTrue(stats.stressIndex > 0.0)
    }

    @Test
    fun `三尺寸全零归入 Empty 空态`() {
        val state = host.evaluate(0.0, 0.0, 0.0)
        assertTrue(state is KlindomeFormState.Empty)
    }

    @Test
    fun `长为负回传 BAD_LENGTH`() {
        val state = host.evaluate(-4.0, 6.0, 3.0)
        assertTrue(state is KlindomeFormState.Failed)
        assertEquals(KlindomeFormCode.BAD_LENGTH, (state as KlindomeFormState.Failed).code)
    }

    @Test
    fun `宽为负回传 BAD_WIDTH`() {
        val state = host.evaluate(10.0, -6.0, 3.0)
        assertTrue(state is KlindomeFormState.Failed)
        assertEquals(KlindomeFormCode.BAD_WIDTH, (state as KlindomeFormState.Failed).code)
    }

    @Test
    fun `拱高为负回传 BAD_ARCH`() {
        val state = host.evaluate(10.0, 6.0, -3.0)
        assertTrue(state is KlindomeFormState.Failed)
        assertEquals(KlindomeFormCode.BAD_ARCH, (state as KlindomeFormState.Failed).code)
    }

    @Test
    fun `长为 NaN 回传 BAD_LENGTH`() {
        val state = host.evaluate(Double.NaN, 6.0, 3.0)
        assertTrue(state is KlindomeFormState.Failed)
        assertEquals(KlindomeFormCode.BAD_LENGTH, (state as KlindomeFormState.Failed).code)
    }

    @Test
    fun `宽为 NaN 回传 BAD_WIDTH`() {
        val state = host.evaluate(10.0, Double.NaN, 3.0)
        assertTrue(state is KlindomeFormState.Failed)
        assertEquals(KlindomeFormCode.BAD_WIDTH, (state as KlindomeFormState.Failed).code)
    }

    @Test
    fun `拱高为无穷回传 BAD_ARCH`() {
        val state = host.evaluate(10.0, 6.0, Double.POSITIVE_INFINITY)
        assertTrue(state is KlindomeFormState.Failed)
        assertEquals(KlindomeFormCode.BAD_ARCH, (state as KlindomeFormState.Failed).code)
    }

    @Test
    fun `长越过工程上限回传 OVERSIZE`() {
        val state = host.evaluate(200000.0, 6.0, 3.0)
        assertTrue(state is KlindomeFormState.Failed)
        assertEquals(KlindomeFormCode.OVERSIZE, (state as KlindomeFormState.Failed).code)
    }

    @Test
    fun `尺寸低于砌筑下限回传 TINY`() {
        val state = host.evaluate(0.5, 6.0, 3.0)
        assertTrue(state is KlindomeFormState.Failed)
        assertEquals(KlindomeFormCode.TINY, (state as KlindomeFormState.Failed).code)
    }

    @Test
    fun `浅拱参数可算但降级提示`() {
        val state = host.evaluate(10.0, 60.0, 1.0)
        assertTrue(state is KlindomeFormState.Degraded)
        assertTrue((state as KlindomeFormState.Degraded).note.isNotEmpty())
    }

    @Test
    fun `同一入参两次求值快照同值幂等`() {
        val first = host.evaluate(10.0, 6.0, 3.0)
        val second = host.evaluate(10.0, 6.0, 3.0)
        val a = (first as KlindomeFormState.Ready).stats
        val b = (second as KlindomeFormState.Ready).stats
        assertEquals(a, b)
    }

    @Test
    fun `失败路径原因串非空且默认件可取`() {
        val state = host.evaluate(-4.0, 6.0, 3.0)
        val failed = state as KlindomeFormState.Failed
        assertTrue(failed.reason.isNotEmpty())
        assertTrue(KlindomeFormStats.Empty.chamberVolume == 0.0)
    }

    @Test
    fun `arch fit and shape tier for square chamber`() {
        val stats = (host.evaluate(10.0, 6.0, 3.0) as KlindomeFormState.Ready).stats
        assertEquals("陡拱", stats.archFit)
        assertEquals(KlindomeShapeTier.SQUARE, stats.shapeTier)
        assertEquals(0.5, stats.wallSpanRatio, 1e-9)
    }

    @Test
    fun `footprint perimeter and arch area read back`() {
        val stats = (host.evaluate(10.0, 6.0, 3.0) as KlindomeFormState.Ready).stats
        assertEquals(60.0, stats.footprint, 1e-9)
        assertEquals(32.0, stats.perimeter, 1e-9)
        assertEquals(Math.PI * 6.0 * 3.0 / 4.0, stats.archArea, 1e-9)
    }

    @Test
    fun `overlength ratio degrades with note`() {
        val state = host.evaluate(30.0, 6.0, 3.0)
        assertTrue(state is KlindomeFormState.Degraded)
        assertTrue((state as KlindomeFormState.Degraded).note.isNotEmpty())
    }
}

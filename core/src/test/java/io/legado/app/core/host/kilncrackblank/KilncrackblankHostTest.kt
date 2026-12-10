package io.legado.app.core.host.kilncrackblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * kilncrackblank 宿主测试：六种兜底输入各成一条，另覆盖正常入参、边界、幂等与空态。
 */
class KilncrackblankHostTest {

    private fun guard(spec: KilncrackblankSpec) =
        (KilncrackblankHost().guard(spec) as KilncrackblankState.Recovered).outcome

    @Test
    fun `空碗身全零按默认碗型补全`() {
        val outcome = guard(KilncrackblankSpec(0.0, 0.0, 0.0))
        assertEquals(FallbackKind.EMPTY_BODY, outcome.kind)
        assertTrue(outcome.recovered)
        assertEquals(120.0, outcome.recoveredRimMm, 1e-9)
        assertEquals(60.0, outcome.recoveredFootMm, 1e-9)
        assertEquals(70.0, outcome.recoveredHeightMm, 1e-9)
    }

    @Test
    fun `零口径钳到尺寸下限`() {
        val outcome = guard(KilncrackblankSpec(0.0, 60.0, 70.0))
        assertEquals(FallbackKind.ZERO_RIM, outcome.kind)
        assertEquals(20.0, outcome.recoveredRimMm, 1e-9)
    }

    @Test
    fun `负底径取绝对值后钳制`() {
        val outcome = guard(KilncrackblankSpec(120.0, -30.0, 70.0))
        assertEquals(FallbackKind.NEGATIVE_FOOT, outcome.kind)
        assertEquals(30.0, outcome.recoveredFootMm, 1e-9)
    }

    @Test
    fun `全 NaN 按默认碗型补全`() {
        val outcome = guard(KilncrackblankSpec(Double.NaN, Double.NaN, Double.NaN))
        assertEquals(FallbackKind.ALL_NAN, outcome.kind)
        assertEquals(120.0, outcome.recoveredRimMm, 1e-9)
        assertEquals(60.0, outcome.recoveredFootMm, 1e-9)
        assertEquals(70.0, outcome.recoveredHeightMm, 1e-9)
    }

    @Test
    fun `极巨尺寸钳到上限`() {
        val outcome = guard(KilncrackblankSpec(9999.0, 60.0, 70.0))
        assertEquals(FallbackKind.OVERSIZE, outcome.kind)
        assertEquals(400.0, outcome.recoveredRimMm, 1e-9)
    }

    @Test
    fun `极微尺寸钳到下限`() {
        val outcome = guard(KilncrackblankSpec(5.0, 30.0, 25.0))
        assertEquals(FallbackKind.UNDERSIZE, outcome.kind)
        assertEquals(20.0, outcome.recoveredRimMm, 1e-9)
    }

    @Test
    fun `兜底结果对象字段完整不为空`() {
        val outcome = guard(KilncrackblankSpec(0.0, 0.0, 0.0))
        assertNotNull(outcome.original)
        assertNotNull(outcome.note)
        assertTrue(outcome.note.isNotEmpty())
    }

    @Test
    fun `六类异常输入均不抛异常`() {
        val host = KilncrackblankHost()
        val cases = listOf(
            KilncrackblankSpec(0.0, 0.0, 0.0),
            KilncrackblankSpec(0.0, 60.0, 70.0),
            KilncrackblankSpec(120.0, -30.0, 70.0),
            KilncrackblankSpec(Double.NaN, Double.NaN, Double.NaN),
            KilncrackblankSpec(9999.0, 60.0, 70.0),
            KilncrackblankSpec(5.0, 30.0, 25.0)
        )
        cases.forEach {
            assertTrue(host.guard(it) is KilncrackblankState.Recovered)
        }
    }

    @Test
    fun `正常入参原样保留标记为正常`() {
        val outcome = guard(KilncrackblankSpec(120.0, 60.0, 70.0))
        assertEquals(FallbackKind.VALID, outcome.kind)
        assertFalse(outcome.recovered)
        assertEquals(120.0, outcome.recoveredRimMm, 1e-9)
    }

    @Test
    fun `同一输入连续兜底结果幂等一致`() {
        val host = KilncrackblankHost()
        val spec = KilncrackblankSpec(5.0, -30.0, 9999.0)
        val first = (host.guard(spec) as KilncrackblankState.Recovered).outcome
        val second = (host.guard(spec) as KilncrackblankState.Recovered).outcome
        assertEquals(first.kind, second.kind)
        assertEquals(first.recoveredRimMm, second.recoveredRimMm, 1e-9)
        assertEquals(first.recoveredFootMm, second.recoveredFootMm, 1e-9)
        assertEquals(first.recoveredHeightMm, second.recoveredHeightMm, 1e-9)
    }

    @Test
    fun `负口径不崩溃并落入合法区间`() {
        val outcome = guard(KilncrackblankSpec(-5.0, 60.0, 70.0))
        assertTrue(outcome.recovered)
        assertTrue(outcome.recoveredRimMm >= 20.0)
        assertTrue(outcome.recoveredRimMm <= 400.0)
    }

    @Test
    fun `上限边界值原样保留`() {
        val outcome = guard(KilncrackblankSpec(400.0, 200.0, 250.0))
        assertEquals(FallbackKind.VALID, outcome.kind)
        assertEquals(400.0, outcome.recoveredRimMm, 1e-9)
    }

    @Test
    fun `下限边界值原样保留`() {
        val outcome = guard(KilncrackblankSpec(20.0, 20.0, 20.0))
        assertEquals(FallbackKind.VALID, outcome.kind)
        assertEquals(20.0, outcome.recoveredFootMm, 1e-9)
    }

    @Test
    fun `混合 NaN 钳到下限`() {
        val outcome = guard(KilncrackblankSpec(Double.NaN, 60.0, 70.0))
        assertEquals(FallbackKind.UNDERSIZE, outcome.kind)
        assertEquals(20.0, outcome.recoveredRimMm, 1e-9)
    }

    @Test
    fun `Reset 后回到空态`() {
        val host = KilncrackblankHost()
        host.guard(KilncrackblankSpec(0.0, 0.0, 0.0))
        assertTrue(host.reset() is KilncrackblankState.Empty)
    }

    @Test
    fun `统计件按类别累加计数`() {
        val host = KilncrackblankHost()
        host.guard(KilncrackblankSpec(120.0, 60.0, 70.0))
        host.guard(KilncrackblankSpec(0.0, 0.0, 0.0))
        host.guard(KilncrackblankSpec(5.0, 30.0, 25.0))
        val stats = host.stats()
        assertEquals(1, stats.validCount)
        assertEquals(1, stats.emptyBodyCount)
        assertEquals(1, stats.undersizeCount)
    }
}

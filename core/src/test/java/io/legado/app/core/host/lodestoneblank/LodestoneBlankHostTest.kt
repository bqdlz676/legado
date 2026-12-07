package io.legado.app.core.host.lodestoneblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * LodestoneBlankHost 单元测试：六种兜底情形识别、安全值折算、非空约束、
 * 目录覆盖、幂等、统计分布与空态快照。JUnit4。
 */
class LodestoneBlankHostTest {

    private val host = LodestoneBlankHost()

    /** 空盘面：三项同为零占位，归空盘面兜底。 */
    @Test
    fun emptyDialRecognized() {
        val result = host.resolve(LodestoneBlankInput(0.0, 0.0, 0.0))
        assertEquals(LodestoneBlankCase.EMPTY_DIAL, result.case)
        assertTrue(result.handled)
    }

    /** 零盘径：直径为零、计数为正，归零盘径兜底。 */
    @Test
    fun zeroDiameterRecognized() {
        val result = host.resolve(LodestoneBlankInput(0.0, 4.0, 72.0))
        assertEquals(LodestoneBlankCase.ZERO_DIAMETER, result.case)
        assertTrue(result.handled)
    }

    /** 负圈数：圈数为负，归负计数兜底。 */
    @Test
    fun negativeRingsRecognized() {
        val result = host.resolve(LodestoneBlankInput(30.0, -2.0, 72.0))
        assertEquals(LodestoneBlankCase.NEGATIVE_RINGS, result.case)
        assertTrue(result.handled)
    }

    /** 参数全 NaN：三项均为 NaN，归全 NaN 兜底。 */
    @Test
    fun allNanRecognized() {
        val result = host.resolve(
            LodestoneBlankInput(Double.NaN, Double.NaN, Double.NaN)
        )
        assertEquals(LodestoneBlankCase.ALL_NAN, result.case)
        assertTrue(result.handled)
    }

    /** 极巨：盘径超上限，归极巨兜底。 */
    @Test
    fun oversizeRecognized() {
        val result = host.resolve(LodestoneBlankInput(20000.0, 4.0, 72.0))
        assertEquals(LodestoneBlankCase.OVERSIZE, result.case)
        assertTrue(result.handled)
    }

    /** 极微：盘径低于下限，归极微兜底。 */
    @Test
    fun undersizeRecognized() {
        val result = host.resolve(LodestoneBlankInput(1.0e-9, 4.0, 72.0))
        assertEquals(LodestoneBlankCase.UNDERSIZE, result.case)
        assertTrue(result.handled)
    }

    /** 非空约束：六类兜底对象的安全值均为正，不出现 null 与零值。 */
    @Test
    fun fallbackSafeValuesValid() {
        val inputs = listOf(
            LodestoneBlankInput(0.0, 0.0, 0.0),
            LodestoneBlankInput(0.0, 4.0, 72.0),
            LodestoneBlankInput(30.0, -2.0, 72.0),
            LodestoneBlankInput(Double.NaN, Double.NaN, Double.NaN),
            LodestoneBlankInput(20000.0, 4.0, 72.0),
            LodestoneBlankInput(1.0e-9, 4.0, 72.0)
        )
        inputs.forEach { input ->
            val result = host.resolve(input)
            assertTrue(result.safeValuesValid())
            assertFalse(result.safeDiameterMm.isNaN())
        }
    }

    /** 安全盘径为正：兜底对象的直径不可能为零或负。 */
    @Test
    fun safeDiameterPositive() {
        val result = host.resolve(LodestoneBlankInput(Double.NaN, Double.NaN, Double.NaN))
        assertTrue(result.safeDiameterMm > 0.0)
    }

    /** 目录覆盖：六类兜底情形标识互不相同。 */
    @Test
    fun catalogSixDistinct() {
        val catalog = host.fallbackCatalog()
        assertEquals(6, catalog.size)
        val keys = catalog.map { it.key }.toSet()
        assertEquals(6, keys.size)
    }

    /** 幂等：同一入参识别两次，情形与安全值一致。 */
    @Test
    fun resolveTwiceIdempotent() {
        assertTrue(host.sameInputTwice(LodestoneBlankInput(20000.0, -1.0, 72.0)))
    }

    /** 负刻度数：与负圈数同归负计数兜底，不另开情形。 */
    @Test
    fun negativeTicksFoldToNegativeRings() {
        val result = host.resolve(LodestoneBlankInput(30.0, 4.0, -10.0))
        assertEquals(LodestoneBlankCase.NEGATIVE_RINGS, result.case)
    }

    /** 极巨折算：安全盘径压到加工上限。 */
    @Test
    fun oversizeClampedToMax() {
        val result = host.resolve(LodestoneBlankInput(20000.0, 4.0, 72.0))
        assertEquals(
            LodestoneBlankConstants.MAX_DIAMETER_MM, result.safeDiameterMm, 1e-9
        )
    }

    /** 极微折算：安全盘径抬到加工下限。 */
    @Test
    fun undersizeClampedToMin() {
        val result = host.resolve(LodestoneBlankInput(1.0e-9, 4.0, 72.0))
        assertEquals(
            LodestoneBlankConstants.MIN_DIAMETER_MM, result.safeDiameterMm, 1e-9
        )
    }

    /** 正常件：有限正值入参不归兜底，handled 为 false。 */
    @Test
    fun normalInputNotHandled() {
        val result = host.resolve(LodestoneBlankInput(30.0, 4.0, 72.0))
        assertEquals(LodestoneBlankCase.NORMAL, result.case)
        assertFalse(result.handled)
        assertEquals(30.0, result.safeDiameterMm, 1e-9)
    }

    /** 统计：兜底件与正常件分别计数，情形按标识累计。 */
    @Test
    fun statsRecordsByCase() {
        val stats = LodestoneBlankStats()
        stats.record(host.resolve(LodestoneBlankInput(30.0, 4.0, 72.0)))
        stats.record(host.resolve(LodestoneBlankInput(0.0, 0.0, 0.0)))
        stats.record(host.resolve(LodestoneBlankInput(20000.0, 4.0, 72.0)))
        val snap = stats.snapshot()
        assertEquals(3, snap.submissions)
        assertEquals(2, snap.fallbackCount)
        assertEquals(1, snap.normalCount)
        assertEquals(2.0 / 3.0, snap.fallbackRate, 1e-9)
        assertEquals(1, stats.countOfCase(LodestoneBlankCase.OVERSIZE))
    }

    /** 空态统计：无提交时兜底率回落 0.0，快照为空账。 */
    @Test
    fun statsEmptyDefaults() {
        val stats = LodestoneBlankStats()
        val snap = stats.snapshot()
        assertTrue(snap.isEmpty())
        assertEquals(0.0, stats.fallbackRate(), 1e-9)
        assertEquals(LodestoneBlankStatsSnapshot.Empty, snap)
    }
}

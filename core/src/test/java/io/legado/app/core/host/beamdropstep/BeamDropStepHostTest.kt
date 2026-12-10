// W1071 校星分阶包 · JUnit4 验收
// 覆盖：五工序落名、四档分档、边界归属、非法入参、幂等、统计分布。
package io.legado.app.core.host.beamdropstep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BeamDropStepHostTest {

    private val host = BeamDropStepHost()

    // 1. 工序 1 落校零。
    @Test
    fun stageZero() {
        val m = host.resolve(BeamDropStage.ZERO, 0.02)
        assertEquals("校零", m.stageName)
    }

    // 2. 工序 2 落定支点。
    @Test
    fun stagePivot() {
        val m = host.resolve(BeamDropStage.PIVOT, 0.02)
        assertEquals("定支点", m.stageName)
    }

    // 3. 工序 3 落分度刻星。
    @Test
    fun stageDivide() {
        val m = host.resolve(BeamDropStage.DIVIDE, 0.02)
        assertEquals("分度刻星", m.stageName)
    }

    // 4. 工序 4 落挂盘。
    @Test
    fun stagePan() {
        val m = host.resolve(BeamDropStage.PAN, 0.02)
        assertEquals("挂盘", m.stageName)
    }

    // 5. 工序 5 落复校。
    @Test
    fun stageRecal() {
        val m = host.resolve(BeamDropStage.RECAL, 0.02)
        assertEquals("复校", m.stageName)
    }

    // 6. 分度值 0.005 落毫档。
    @Test
    fun tinyTier() {
        val t = host.tierOf(0.005)
        assertEquals(BeamDropTier.TINY, t.code)
    }

    // 7. 分度值 0.02 落小档。
    @Test
    fun smallTier() {
        val t = host.tierOf(0.02)
        assertEquals(BeamDropTier.SMALL, t.code)
    }

    // 8. 分度值 0.1 落中档。
    @Test
    fun midTier() {
        val t = host.tierOf(0.1)
        assertEquals(BeamDropTier.MID, t.code)
    }

    // 9. 分度值 0.5 落大档。
    @Test
    fun largeTier() {
        val t = host.tierOf(0.5)
        assertEquals(BeamDropTier.LARGE, t.code)
    }

    // 10. 边界 0.01 归毫档（低一档/更细档）。
    @Test
    fun boundaryLowBelongsToTiny() {
        val t = host.tierOf(BeamDropTier.BOUND_LOW)
        assertEquals(BeamDropTier.TINY, t.code)
        assertTrue(t.boundaryHit)
    }

    // 11. 边界 0.05 归小档。
    @Test
    fun boundaryMidBelongsToSmall() {
        val t = host.tierOf(BeamDropTier.BOUND_MID)
        assertEquals(BeamDropTier.SMALL, t.code)
        assertTrue(t.boundaryHit)
    }

    // 12. 边界 0.2 归中档。
    @Test
    fun boundaryHighBelongsToMid() {
        val t = host.tierOf(BeamDropTier.BOUND_HIGH)
        assertEquals(BeamDropTier.MID, t.code)
        assertTrue(t.boundaryHit)
    }

    // 13. 非边界值不命中边界标记。
    @Test
    fun interiorValueNotBoundaryHit() {
        val t = host.tierOf(0.03)
        assertFalse(t.boundaryHit)
    }

    // 14. 工序序号 0 越界，判工序非法。
    @Test
    fun stepZeroInvalid() {
        val m = host.resolve(0, 0.02)
        assertEquals(BeamDropCode.STEP_INVALID, m.errorCode)
    }

    // 15. 工序序号 6 越界，判工序非法。
    @Test
    fun stepSixInvalid() {
        val m = host.resolve(6, 0.02)
        assertEquals(BeamDropCode.STEP_INVALID, m.errorCode)
    }

    // 16. 分度值 NaN 判非法。
    @Test
    fun nanDivisionInvalid() {
        val m = host.resolve(3, Double.NaN)
        assertEquals(BeamDropCode.DIV_INVALID, m.errorCode)
    }

    // 17. 分度值为负判非法。
    @Test
    fun negativeDivisionInvalid() {
        val m = host.resolve(3, -0.01)
        assertEquals(BeamDropCode.DIV_INVALID, m.errorCode)
    }

    // 18. 幂等：同一条目两次落阶一致。
    @Test
    fun resolveIsIdempotent() {
        val a = host.resolve(3, 0.05)
        val b = host.resolve(3, 0.05)
        assertEquals(a.tierCode, b.tierCode)
        assertEquals(a.boundaryHit, b.boundaryHit)
    }

    // 19. 统计：工序与档级分布、边界命中数逐条归集。
    @Test
    fun statsTallyDistribution() {
        val models = host.resolveAll(
            listOf(
                BeamDropStage.ZERO to 0.01,
                BeamDropStage.DIVIDE to 0.2,
                BeamDropStage.PAN to 0.5
            )
        )
        val stats = BeamDropStepStats().summarize(models)
        assertEquals(3, stats.total)
        assertEquals(3, stats.valid)
        assertEquals(2, stats.boundaryHits)
        assertEquals(1, stats.stageTally[BeamDropStage.DIVIDE])
    }

    // 工序清单：每工序三条、两条必做；越界工序空清单。
    @Test
    fun checklistItemsPerStage() {
        val zero = host.checklist(BeamDropStage.ZERO)
        assertEquals(3, zero.size)
        assertEquals(2, zero.count { it.required })
        assertTrue(host.checklist(9).isEmpty())
    }

    // 工序推进：下一序号顺次落位，复校收束归 0，越界归 -1。
    @Test
    fun nextOfStageSequence() {
        assertEquals(BeamDropStage.PIVOT, host.nextOf(BeamDropStage.ZERO))
        assertEquals(0, host.nextOf(BeamDropStage.RECAL))
        assertEquals(-1, host.nextOf(9))
    }

    // 边界表四档导出，区间归属与 tierOf 一致。
    @Test
    fun boundaryTableFourTiers() {
        val table = host.boundaryTable()
        assertEquals(4, table.size)
        assertEquals(BeamDropTier.TINY, table[0].tierCode)
        assertEquals(BeamDropTier.LARGE, table[3].tierCode)
    }

    // 复校偏差：双项在内通过；NaN 与超半星判不通过。
    @Test
    fun deviationCheckPassAndFail() {
        assertTrue(host.deviationCheck(0.3, 0.8).passed)
        assertFalse(host.deviationCheck(Double.NaN, 0.8).passed)
        assertFalse(host.deviationCheck(0.6, 0.8).passed)
    }

    // 统计：必做项展开、临界占比、通过数、工序名与完成度折算。
    @Test
    fun statsRequiredItemsRateAndCompletion() {
        val models = host.resolveAll(
            listOf(
                BeamDropStage.ZERO to 0.01,
                BeamDropStage.DIVIDE to 0.2,
                BeamDropStage.PAN to 0.5
            )
        )
        val stats = BeamDropStepStats().summarize(models)
        assertEquals(6, stats.requiredItems)
        assertEquals(2.0 / 3.0, BeamDropStepStats().boundaryHitRate(stats), 1e-9)
        val devs = listOf(
            host.deviationCheck(0.3, 0.8),
            host.deviationCheck(0.2, 0.6),
            host.deviationCheck(0.6, 0.8)
        )
        assertEquals(2, BeamDropStepStats().tallyDeviations(devs))
        assertEquals("校零", BeamDropStepStats().stageNameOf(BeamDropStage.ZERO))
        assertEquals("未知工序", BeamDropStepStats().stageNameOf(9))
        assertEquals(2.0 / 3.0, BeamDropStepStats().completion(6, 4), 1e-9)
        assertEquals(0.0, BeamDropStepStats().completion(0, 0), 1e-9)
    }
}

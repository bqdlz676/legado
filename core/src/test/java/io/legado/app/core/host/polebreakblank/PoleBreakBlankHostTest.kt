package io.legado.app.core.host.polebreakblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * polebreakblank 单测（JUnit4）。
 * 覆盖：六种兜底情形判型、数值回收夹取、确定对象无 null 无 NaN、正常输入放行、
 * 幂等、空态汇总、情形计数。
 */
class PoleBreakBlankHostTest {

    @Test
    fun `空筏身归入空筏身情形并回收到默认料形`() {
        val r = PoleBreakBlankHost.emptyHull()
        assertEquals(BlankKind.EMPTY_HULL, r.kind)
        assertTrue(r.recovered)
        assertEquals(PoleBreakBlankResult.DEFAULT_LENGTH, r.fallbackLengthM, 1e-9)
        assertEquals(PoleBreakBlankResult.DEFAULT_WIDTH, r.fallbackWidthM, 1e-9)
    }

    @Test
    fun `零竹径归入零竹径情形竹径回收到默认值`() {
        val r = PoleBreakBlankHost.zeroDiameter()
        assertEquals(BlankKind.ZERO_DIAMETER, r.kind)
        assertEquals(PoleBreakBlankResult.DEFAULT_DIAMETER, r.fallbackDiameterCm, 1e-9)
    }

    @Test
    fun `负排长归入负排长情形料长回收到默认值`() {
        val r = PoleBreakBlankHost.negativeLength()
        assertEquals(BlankKind.NEGATIVE_LENGTH, r.kind)
        assertEquals(PoleBreakBlankResult.DEFAULT_LENGTH, r.fallbackLengthM, 1e-9)
    }

    @Test
    fun `全 NaN 归入全 NaN 情形兜底值全部有限`() {
        val r = PoleBreakBlankHost.allNaN()
        assertEquals(BlankKind.ALL_NAN, r.kind)
        assertTrue(r.fallbackLengthM.isFinite())
        assertTrue(r.fallbackWidthM.isFinite())
        assertTrue(r.fallbackDiameterCm.isFinite())
    }

    @Test
    fun `极巨输入夹回到上限`() {
        val r = PoleBreakBlankHost.oversized()
        assertEquals(BlankKind.OVERSIZED, r.kind)
        assertEquals(PoleBreakBlankResult.LENGTH_MAX, r.fallbackLengthM, 1e-9)
        assertEquals(PoleBreakBlankResult.WIDTH_MAX, r.fallbackWidthM, 1e-9)
        assertEquals(PoleBreakBlankResult.DIAMETER_MAX, r.fallbackDiameterCm, 1e-9)
    }

    @Test
    fun `极微输入抬到下限`() {
        val r = PoleBreakBlankHost.undersized()
        assertEquals(BlankKind.UNDERSIZED, r.kind)
        assertEquals(PoleBreakBlankResult.LENGTH_MIN, r.fallbackLengthM, 1e-9)
        assertEquals(PoleBreakBlankResult.WIDTH_MIN, r.fallbackWidthM, 1e-9)
        assertEquals(PoleBreakBlankResult.DIAMETER_MIN, r.fallbackDiameterCm, 1e-9)
    }

    @Test
    fun `边界内正常输入放行不标记回收`() {
        val r = PoleBreakBlankHost.resolve(
            PoleBreakBlankInput(6.0, 1.5, 6.0),
        )
        assertEquals(BlankKind.NORMAL, r.kind)
        assertFalse(r.recovered)
    }

    @Test
    fun `六种兜底出口均为确定对象且无 NaN`() {
        val results = listOf(
            PoleBreakBlankHost.emptyHull(),
            PoleBreakBlankHost.zeroDiameter(),
            PoleBreakBlankHost.negativeLength(),
            PoleBreakBlankHost.allNaN(),
            PoleBreakBlankHost.oversized(),
            PoleBreakBlankHost.undersized(),
        )
        for (r in results) {
            assertTrue(r.fallbackLengthM.isFinite())
            assertTrue(r.fallbackWidthM.isFinite())
            assertTrue(r.fallbackDiameterCm.isFinite())
            assertTrue(r.message.isNotBlank())
        }
    }

    @Test
    fun `判型识别空筏身`() {
        val kind = PoleBreakBlankHost.classify(PoleBreakBlankInput(0.0, 1.0, 6.0))
        assertEquals(BlankKind.EMPTY_HULL, kind)
    }

    @Test
    fun `判型识别零竹径`() {
        val kind = PoleBreakBlankHost.classify(PoleBreakBlankInput(6.0, 1.5, 0.0))
        assertEquals(BlankKind.ZERO_DIAMETER, kind)
    }

    @Test
    fun `判型识别负排长`() {
        val kind = PoleBreakBlankHost.classify(PoleBreakBlankInput(-2.0, 1.5, 6.0))
        assertEquals(BlankKind.NEGATIVE_LENGTH, kind)
    }

    @Test
    fun `判型识别全 NaN`() {
        val kind = PoleBreakBlankHost.classify(PoleBreakBlankInput(Double.NaN, 1.5, 6.0))
        assertEquals(BlankKind.ALL_NAN, kind)
    }

    @Test
    fun `判型识别极巨`() {
        val kind = PoleBreakBlankHost.classify(PoleBreakBlankInput(120.0, 1.5, 6.0))
        assertEquals(BlankKind.OVERSIZED, kind)
    }

    @Test
    fun `判型识别极微`() {
        val kind = PoleBreakBlankHost.classify(PoleBreakBlankInput(0.05, 1.5, 6.0))
        assertEquals(BlankKind.UNDERSIZED, kind)
    }

    @Test
    fun `空批汇总返回归零兜底`() {
        val stats = PoleBreakBlankStatsHost.summarize(emptyList())
        assertEquals(0, stats.total)
        assertEquals(0.0, stats.recoveryRatio, 1e-9)
    }

    @Test
    fun `汇总按情形计数并算回收率`() {
        val results = listOf(
            PoleBreakBlankHost.emptyHull(),
            PoleBreakBlankHost.zeroDiameter(),
            PoleBreakBlankHost.resolve(PoleBreakBlankInput(6.0, 1.5, 6.0)),
        )
        val stats = PoleBreakBlankStatsHost.summarize(results)
        assertEquals(3, stats.total)
        assertEquals(2, stats.recovered)
        assertEquals(1, stats.normal)
        // why：三条结果里仅 emptyHull 归 EMPTY_HULL，zeroDiameter 归 ZERO_DIAMETER、第三条 NORMAL，按情形计数为 1。
        assertEquals(1, PoleBreakBlankStatsHost.countOfKind(results, BlankKind.EMPTY_HULL))
        assertEquals(2.0 / 3.0, stats.recoveryRatio, 1e-9)
    }

    @Test
    fun `同一兜底两次结果一致满足幂等`() {
        assertEquals(PoleBreakBlankHost.oversized(), PoleBreakBlankHost.oversized())
    }

    @Test
    fun `错误码与情形可双向对照`() {
        assertEquals(BlankKind.ALL_NAN, BlankKind.byCode(BlankKind.ALL_NAN.errorCode))
        assertEquals(BlankKind.NORMAL, BlankKind.byCode(999))
    }

    @Test
    fun `repair plan and single field`() {
        val plan = PoleBreakBlankHost.repairPlan(PoleBreakBlankInput(6.0, 1.5, 6.0))
        assertEquals(3, plan.size)
        assertTrue(plan.all { it.action == RepairAction.KEEP })
        assertEquals(6.0, plan[0].repaired, 1e-9)

        assertEquals(PoleBreakBlankResult.LENGTH_MAX, PoleBreakBlankHost.repairLength(120.0), 1e-9)
        assertEquals(PoleBreakBlankResult.WIDTH_MIN, PoleBreakBlankHost.repairWidth(0.01), 1e-9)
        assertEquals(PoleBreakBlankResult.DEFAULT_DIAMETER, PoleBreakBlankHost.repairDiameter(Double.NaN), 1e-9)
    }

    @Test
    fun `predicates defaults and batch`() {
        assertTrue(PoleBreakBlankHost.isEmptyHull(PoleBreakBlankInput(0.0, 1.0, 6.0)))
        assertTrue(PoleBreakBlankHost.isZeroDiameter(PoleBreakBlankInput(6.0, 1.5, 0.0)))
        assertTrue(PoleBreakBlankHost.isNegativeLength(PoleBreakBlankInput(-2.0, 1.5, 6.0)))
        assertTrue(PoleBreakBlankHost.hasNaN(PoleBreakBlankInput(Double.NaN, 1.5, 6.0)))
        assertTrue(PoleBreakBlankHost.isOversized(PoleBreakBlankInput(120.0, 1.5, 6.0)))
        assertTrue(PoleBreakBlankHost.isUndersized(PoleBreakBlankInput(0.05, 1.5, 6.0)))

        assertFalse(PoleBreakBlankHost.isRecoverable(BlankKind.NORMAL))
        assertTrue(PoleBreakBlankHost.isRecoverable(BlankKind.OVERSIZED))
        assertEquals(BlankKind.OVERSIZED, PoleBreakBlankHost.kindByCode(5))

        val def = PoleBreakBlankHost.defaultInput()
        assertEquals(PoleBreakBlankResult.DEFAULT_LENGTH, def.lengthM, 1e-9)
        assertEquals(PoleBreakBlankResult.DEFAULT_WIDTH, def.widthM, 1e-9)
        assertEquals(PoleBreakBlankResult.DEFAULT_DIAMETER, def.diameterCm, 1e-9)

        val batch = PoleBreakBlankHost.repairAll(
            listOf(PoleBreakBlankInput(6.0, 1.5, 6.0), PoleBreakBlankInput(-2.0, 1.5, 6.0))
        )
        assertEquals(2, batch.size)
        assertEquals(BlankKind.NORMAL, PoleBreakBlankHost.resolveDoubles(6.0, 1.5, 6.0).kind)
    }
}

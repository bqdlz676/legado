package io.legado.app.core.a2.component2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * component2 三包件（SpecDeriver / LadderAligner / ComponentStats）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：角色推导尺寸/间距/圆角；尺寸对齐阶梯；越界夹回；
 * 角色不明落 Assumed；非法覆盖值落 Invalid；两路计数互不串账。
 */
class Component2Test {

    private fun deriver(minDp: Int = 4, maxDp: Int = 64) = SpecDeriver(minDp, maxDp)

    /** 正常：HERO 角色落主行动位档位，尺寸/间距/圆角与角色表一致。 */
    @Test
    fun deriveHeroSpec() {
        val outcome = deriver().derive(RoleKind.HERO)
        assertTrue(outcome is SpecOutcome.Derived)
        val spec = outcome.spec
        assertEquals(48, spec.sizeDp)
        assertEquals(16, spec.spacingDp)
        assertEquals(16, spec.radiusDp)
    }

    /** 正常：COMPACT 角色落紧凑档，间距与圆角随尺寸收敛。 */
    @Test
    fun deriveCompactSpec() {
        val outcome = deriver().derive(RoleKind.COMPACT)
        assertEquals(24, outcome.spec.sizeDp)
        assertEquals(8, outcome.spec.spacingDp)
        assertEquals(8, outcome.spec.radiusDp)
    }

    /** 兜底：角色为空落 Assumed，回落紧凑档规格，不抛异常。 */
    @Test
    fun missingRoleAssumed() {
        val outcome = deriver().derive(null)
        assertTrue(outcome is SpecOutcome.Assumed)
        assertFalse((outcome as SpecOutcome.Assumed).reason.isEmpty())
        assertEquals(24, outcome.spec.sizeDp)
    }

    /** 正常：覆盖尺寸先对齐阶梯，30 吸附到最近档 32。 */
    @Test
    fun overrideSizeAlignedToLadder() {
        val outcome = deriver().derive(RoleKind.HERO, overrideSize = 30)
        assertTrue(outcome is SpecOutcome.Derived)
        assertEquals(32, outcome.spec.sizeDp)
    }

    /** 夹回：字段越过全局上界被夹回，回执 Clamped 带夹回字段数。 */
    @Test
    fun fieldsClampedToBounds() {
        val outcome = deriver(minDp = 20, maxDp = 30).derive(RoleKind.HERO)
        assertTrue(outcome is SpecOutcome.Clamped)
        assertEquals(30, outcome.spec.sizeDp)
        assertTrue((outcome as SpecOutcome.Clamped).clampedFields > 0)
    }

    /** 非法：负覆盖尺寸落 Invalid，断言不抛异常并带兜底规格。 */
    @Test
    fun negativeOverrideInvalid() {
        val outcome = deriver().derive(RoleKind.STANDARD, overrideSize = -4)
        assertTrue(outcome is SpecOutcome.Invalid)
        assertFalse((outcome as SpecOutcome.Invalid).reason.isEmpty())
        assertEquals(24, outcome.spec.sizeDp)
    }

    /** 统计：推导与兜底分别入账，快照可回算总次数。 */
    @Test
    fun deriverStatsCountOutcomes() {
        val d = deriver()
        d.derive(RoleKind.HERO)
        d.derive(RoleKind.STANDARD)
        d.derive(null)
        val stats = d.snapshot()
        assertEquals(2L, stats.derived)
        assertEquals(1L, stats.assumed)
        assertTrue(stats.totalRuns == 3L)
    }

    /** 正常：对齐器把 27 吸附到最近档 24（距 3 比 32 的 5 近）。 */
    @Test
    fun alignerSnapsNearestStep() {
        val aligner = LadderAligner(listOf(16, 24, 32, 40, 48))
        val result = aligner.align(27)
        assertEquals(24, result.snapped)
        assertTrue(result.aligned)
        assertFalse(result.clamped)
    }

    /** 正常：45 距 48 为 3、距 40 为 5，吸附到 48。 */
    @Test
    fun alignerSnapsUpperNearest() {
        val aligner = LadderAligner(listOf(16, 24, 32, 40, 48))
        val result = aligner.align(45)
        assertEquals(48, result.snapped)
    }

    /** 夹回：低于首档夹回首档，标记 clamped。 */
    @Test
    fun alignerClampsLowEnd() {
        val aligner = LadderAligner(listOf(16, 24, 32, 40, 48))
        val result = aligner.align(5)
        assertEquals(16, result.snapped)
        assertTrue(result.clamped)
    }

    /** 夹回：高于末档夹回末档，标记 clamped。 */
    @Test
    fun alignerClampsHighEnd() {
        val aligner = LadderAligner(listOf(16, 24, 32, 40, 48))
        val result = aligner.align(99)
        assertEquals(48, result.snapped)
        assertTrue(result.clamped)
    }

    /** 非法：空阶梯配置失效，回落默认阶梯且不计正常对齐。 */
    @Test
    fun alignerInvalidStepsFallback() {
        val aligner = LadderAligner(emptyList())
        assertTrue(aligner.invalid)
        val result = aligner.align(30)
        assertFalse(result.aligned)
        assertEquals(16, result.snapped)
    }

    /** 统计：空基线占比与均值归零且不除零。 */
    @Test
    fun statsEmptyBaselineRatiosZero() {
        assertEquals(0.0, ComponentStats.Empty.invalidRatio, 1e-9)
        assertEquals(0.0, ComponentStats.Empty.assumedRatio, 1e-9)
        assertEquals(0.0, ComponentStats.Empty.avgRadius, 1e-9)
    }

    /** 边界：窄下界把间距与圆角一并夹回，夹回字段数随实际改动计数。 */
    @Test
    fun clampedFieldCountMatchesChanges() {
        val outcome = deriver(minDp = 10, maxDp = 15).derive(RoleKind.HERO)
        assertTrue(outcome is SpecOutcome.Clamped)
        assertEquals(3, (outcome as SpecOutcome.Clamped).clampedFields)
    }

    /** 对账：推导快照不含对齐支路痕迹，对齐快照不含角色推导计数，两路不串账。 */
    @Test
    fun twoSidesKeepSeparateAccounts() {
        val d = deriver()
        val aligner = LadderAligner(listOf(16, 24, 32, 40, 48))
        d.derive(RoleKind.HERO)
        aligner.align(27)
        val deriverStats = d.snapshot()
        val alignerStats = aligner.snapshot()
        assertEquals(0L, deriverStats.assumed)
        assertEquals(0L, deriverStats.invalid)
        assertEquals(0L, alignerStats.derived)
        assertEquals(0L, alignerStats.assumed)
    }
}

package io.legado.app.core.host.arrowfletchblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * blank 包测试：六种脏输入各出确定对象、非 null、不崩；空态、幂等、统计口径。
 */
class BlankHostTest {

    private val host = BlankHost()
    private val stats = BlankStats()

    /** 空弓臂：要件缺失，拒绝估算，数值回零 */
    @Test
    fun emptyLimb_rejectedWithZeroEstimate() {
        val outcome = host.rescue(BlankRaw(0.0, 5.0, 65.0))
        assertEquals(BlankKind.EMPTY_LIMB, outcome.kind)
        assertEquals(BlankStatus.REJECTED, outcome.status)
        assertEquals(0.0, outcome.tensionKgf, 1e-9)
    }

    /** 零弦长：未上弦，拒绝估算 */
    @Test
    fun zeroString_rejectedWithZeroEstimate() {
        val outcome = host.rescue(BlankRaw(70.0, 5.0, 0.0))
        assertEquals(BlankKind.ZERO_STRING, outcome.kind)
        assertEquals(BlankStatus.REJECTED, outcome.status)
        assertEquals(0.0, outcome.effectiveRangeM, 1e-9)
    }

    /** 负反曲：夹回 0 后按顺直弓估算，状态为夹回 */
    @Test
    fun negativeReflex_clampedAndEstimated() {
        val outcome = host.rescue(BlankRaw(70.0, -3.0, 65.0))
        assertEquals(BlankKind.NEGATIVE_REFLEX, outcome.kind)
        assertEquals(BlankStatus.CLAMPED, outcome.status)
        assertTrue(outcome.tensionKgf >= 0.0)
    }

    /** 全 NaN：回安全默认器物，不出 NaN 数值 */
    @Test
    fun allNan_safeDefaultFinite() {
        val outcome = host.rescue(BlankRaw(Double.NaN, 5.0, 65.0))
        assertEquals(BlankKind.ALL_NAN, outcome.kind)
        assertEquals(BlankStatus.SAFE_DEFAULT, outcome.status)
        assertTrue(outcome.tensionKgf.isFinite())
        assertTrue(outcome.storedEnergyJ.isFinite())
    }

    /** 极巨有限值：超阈值夹回默认量级 */
    @Test
    fun hugeValue_clampedToDefault() {
        val outcome = host.rescue(BlankRaw(1e13, 5.0, 65.0))
        assertEquals(BlankKind.HUGE_VALUE, outcome.kind)
        assertEquals(BlankStatus.CLAMPED, outcome.status)
        assertTrue(outcome.effectiveRangeM <= BlankSpec.RANGE_MAX_M)
    }

    /** 极微正值：低于测量下限，回退默认值 */
    @Test
    fun tinyValue_clampedToDefault() {
        val outcome = host.rescue(BlankRaw(1e-12, 5.0, 65.0))
        assertEquals(BlankKind.TINY_VALUE, outcome.kind)
        assertEquals(BlankStatus.CLAMPED, outcome.status)
        assertNotNull(outcome.note)
    }

    /** 无穷量纲：按极巨失真兜底，不崩 */
    @Test
    fun infinite_treatedAsHugeDefault() {
        val outcome = host.rescue(BlankRaw(70.0, Double.POSITIVE_INFINITY, 65.0))
        assertEquals(BlankKind.HUGE_VALUE, outcome.kind)
        assertTrue(outcome.tensionKgf.isFinite())
    }

    /** 六种输入输出对象均非 null，字段齐备 */
    @Test
    fun everyBranch_returnsNonNullOutcome() {
        val raws = listOf(
            BlankRaw(0.0, 5.0, 65.0),
            BlankRaw(70.0, 5.0, 0.0),
            BlankRaw(70.0, -3.0, 65.0),
            BlankRaw(Double.NaN, Double.NaN, Double.NaN),
            BlankRaw(1e13, 5.0, 65.0),
            BlankRaw(1e-12, 5.0, 65.0)
        )
        raws.forEach { assertNotNull(host.rescue(it)) }
    }

    /** 批量脏输入：顺序兜底，不抛异常 */
    @Test
    fun batch_dirtyInputs_rescuedInOrder() {
        val raws = listOf(
            BlankRaw(0.0, 0.0, 0.0),
            BlankRaw(Double.NaN, 5.0, 65.0),
            BlankRaw(1e13, -3.0, 0.0)
        )
        val outcomes = host.rescueBatch(raws)
        assertEquals(3, outcomes.size)
    }

    /** 幂等：同一脏输入连兜两次，结果相等 */
    @Test
    fun rescue_isIdempotent() {
        val raw = BlankRaw(70.0, -3.0, 65.0)
        assertEquals(host.rescue(raw), host.rescue(raw))
    }

    /** 空台账：批量为空，汇总全零 */
    @Test
    fun batch_empty_summarizesZero() {
        val outcomes = host.rescueBatch(emptyList())
        assertTrue(outcomes.isEmpty())
        val summary = stats.summarize(outcomes)
        assertEquals(0, summary.rejectedCount)
        assertEquals(0.0, summary.rescueRate, 1e-9)
    }

    /** 零估算计数：仅拒绝条目三项全零 */
    @Test
    fun zeroEstimateCount_matchesRejected() {
        val outcomes = host.rescueBatch(
            listOf(
                BlankRaw(0.0, 5.0, 65.0),
                BlankRaw(70.0, -3.0, 65.0)
            )
        )
        assertEquals(1, stats.zeroEstimateCount(outcomes))
    }

    /** 按类抽档：只返回命中类别的条目 */
    @Test
    fun byKind_filtersTargetCategory() {
        val outcomes = host.rescueBatch(
            listOf(
                BlankRaw(0.0, 5.0, 65.0),
                BlankRaw(70.0, 5.0, 0.0),
                BlankRaw(70.0, -3.0, 65.0)
            )
        )
        assertEquals(1, stats.byKind(outcomes, BlankKind.EMPTY_LIMB).size)
        assertEquals(2, outcomes.count { it.status == BlankStatus.REJECTED })
    }

    /** 类别占比：分母为全部条目，占比之和为 1.0 */
    @Test
    fun kindShare_sumsToOne() {
        val outcomes = host.rescueBatch(
            listOf(
                BlankRaw(0.0, 5.0, 65.0),
                BlankRaw(70.0, -3.0, 65.0)
            )
        )
        val share = stats.kindShare(outcomes)
        assertEquals(1.0, share.values.sum(), 1e-9)
    }

    /** 汇总状态计数：拒绝、夹回、默认三态分别落档 */
    @Test
    fun summarize_countsThreeStatuses() {
        val outcomes = host.rescueBatch(
            listOf(
                BlankRaw(0.0, 5.0, 65.0),
                BlankRaw(70.0, -3.0, 65.0),
                BlankRaw(Double.NaN, 5.0, 65.0)
            )
        )
        val summary = stats.summarize(outcomes)
        assertEquals(1, summary.rejectedCount)
        assertEquals(1, summary.clampedCount)
        assertEquals(1, summary.defaultCount)
    }

    /** 安全默认器物：常量与规格表一致，兜底估算有限 */
    @Test
    fun defaultRaw_matchesSpecAndFinite() {
        val raw = host.defaultRaw()
        assertEquals(70.0, raw.limbLengthCm, 1e-9)
        assertEquals(5.0, raw.reflexCm, 1e-9)
        assertEquals(65.0, raw.stringLengthCm, 1e-9)
        assertTrue(stats.finiteEstimateCount(listOf(host.rescue(raw))) == 1)
    }

    /** 弓臂或弦长为零才命中；反曲为零属合法顺直 */
    @Test
    fun zeroLimbOrString_detectsOnlyMissingComponents() {
        assertTrue(host.hasZeroLimbOrString(BlankRaw(0.0, 5.0, 65.0)))
        assertTrue(host.hasZeroLimbOrString(BlankRaw(70.0, 5.0, 0.0)))
        assertFalse(host.hasZeroLimbOrString(BlankRaw(70.0, 5.0, 65.0)))
        assertFalse(host.hasZeroLimbOrString(BlankRaw(70.0, 0.0, 65.0)))
    }

    /** 估算有限判定：NaN 张力不通过，零值仍属有限 */
    @Test
    fun estimateIsFinite_rejectsNaNButKeepsZero() {
        val rejected = host.rescue(BlankRaw(0.0, 5.0, 65.0))
        assertTrue(host.estimateIsFinite(rejected))
        val broken = BlankOutcome(
            BlankKind.ALL_NAN, BlankStatus.SAFE_DEFAULT,
            Double.NaN, 0.0, 0.0, "断线样例"
        )
        assertFalse(host.estimateIsFinite(broken))
    }

    /** 可估算条目数：拒绝条目不计入 */
    @Test
    fun rescuableCount_excludesRejected() {
        val outcomes = host.rescueBatch(
            listOf(BlankRaw(0.0, 5.0, 65.0), BlankRaw(70.0, -3.0, 65.0))
        )
        assertEquals(1, stats.rescuableCount(outcomes))
    }

    /** 可估算条目平均张力：拒绝条目零张力不纳入均值 */
    @Test
    fun averageRescuedTension_skipsRejected() {
        val outcomes = host.rescueBatch(
            listOf(BlankRaw(0.0, 5.0, 65.0), BlankRaw(70.0, -3.0, 65.0))
        )
        assertEquals(5.2, stats.averageRescuedTension(outcomes), 1e-9)
        assertEquals(0.0, stats.averageRescuedTension(emptyList()), 1e-9)
    }

    /** 有限估算计数：注入 NaN 后只算有限条目 */
    @Test
    fun finiteEstimateCount_countsOnlyFinite() {
        val outcomes = host.rescueBatch(listOf(BlankRaw(70.0, -3.0, 65.0)))
        assertEquals(1, stats.finiteEstimateCount(outcomes))
        val mixed = outcomes + BlankOutcome(
            BlankKind.ALL_NAN, BlankStatus.SAFE_DEFAULT, Double.NaN, 0.0, 0.0, "断线"
        )
        assertEquals(1, stats.finiteEstimateCount(mixed))
    }

    /** 拒绝注记分布：空弓臂与零弦长各归一档 */
    @Test
    fun rejectedReasons_groupsByNote() {
        val outcomes = host.rescueBatch(
            listOf(BlankRaw(0.0, 5.0, 65.0), BlankRaw(70.0, 5.0, 0.0))
        )
        val reasons = stats.rejectedReasons(outcomes)
        assertEquals(2, reasons.size)
        assertTrue(reasons.values.all { it == 1 })
    }

    /** 按状态直取计数 */
    @Test
    fun countByStatus_countsTargetStatus() {
        val outcomes = host.rescueBatch(
            listOf(BlankRaw(0.0, 5.0, 65.0), BlankRaw(70.0, 5.0, 0.0))
        )
        assertEquals(2, stats.countByStatus(outcomes, BlankStatus.REJECTED))
        assertEquals(0, stats.countByStatus(outcomes, BlankStatus.CLAMPED))
    }

    /** 未命中六类脏输入：走兜底完整性分支，估算仍有限 */
    @Test
    fun cleanRaw_fallsThroughWithFiniteEstimate() {
        val outcome = host.rescue(BlankRaw(70.0, 5.0, 65.0))
        assertEquals(BlankStatus.SAFE_DEFAULT, outcome.status)
        assertTrue(host.estimateIsFinite(outcome))
    }

    /** 空台账占比：六类全部记 0.0 */
    @Test
    fun kindShare_emptyAllZero() {
        val share = stats.kindShare(emptyList())
        assertEquals(BlankKind.values().size, share.size)
        assertTrue(share.values.all { it == 0.0 })
    }

    /** 可估算率：拒绝不计入分母，夹回与默认两条占 2/3 */
    @Test
    fun summarize_rescueRateExcludesRejected() {
        val outcomes = host.rescueBatch(
            listOf(
                BlankRaw(0.0, 5.0, 65.0),
                BlankRaw(70.0, -3.0, 65.0),
                BlankRaw(Double.NaN, 5.0, 65.0)
            )
        )
        assertEquals(0.67, stats.summarize(outcomes).rescueRate, 1e-9)
    }
}

package io.legado.app.core.host.arrowfletchblank

import org.junit.Assert.assertEquals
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
        requireNotNull(outcome.note) { "极微正值兜底应带回备注" }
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
        raws.forEach { requireNotNull(host.rescue(it)) { "各脏输入应返回确定结果" } }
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
}

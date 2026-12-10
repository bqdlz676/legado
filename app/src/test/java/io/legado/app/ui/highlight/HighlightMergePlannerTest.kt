package io.legado.app.ui.highlight

import io.legado.app.ui.highlight.HighlightMergePlan.Merged
import io.legado.app.ui.highlight.HighlightMergePlan.Separate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [HighlightMergePlanner] 同章同色划线区间归并单测（纯 JVM，零平台依赖，只用 org.junit）。
 *
 * 覆盖：相邻并入 / 重叠并入 / 三链成段 / 间隙等于容差并入 / 超出容差另起 / 跨章不并 /
 * 异色重叠不并 / 空集拒绝 / 负起点拒绝 / 负终点拒绝 / 起止倒序拒绝 / 超上限拒绝 /
 * 乱序输入归一 / 重复调用幂等 / 排列无关确定性 / 入参列表不被原地改动 / 单条自成段 /
 * 混合批次按章与色拆分 / 相邻异色仍另起 / 上限以传入值为准。断言落到具体段边界、成员标识、
 * 章节与色档；每条用例标注「改坏哪条生产规则会让它红」。
 */
class HighlightMergePlannerTest {

    /** 夹具快捷构造划线区间；默认第 0 章、色档 text-accent。 */
    private fun interval(
        id: String,
        chapter: Int = 0,
        start: Int,
        end: Int,
        color: String = "text-accent",
    ): HighlightSpanInterval = HighlightSpanInterval(
        id = id,
        chapterIndex = chapter,
        start = start,
        end = end,
        colorToken = color,
    )

    /** 取结果段清单；拒绝态直接判红并带出原因。 */
    private fun segmentsOf(plan: HighlightMergePlan): List<HighlightMergedSegment> = when (plan) {
        is Merged -> plan.segments
        is Separate -> plan.segments
        is HighlightMergeRejected -> error("应非拒绝态：${plan.reason}")
    }

    /** 取已成段结果；非 Merged 态判红。 */
    private fun mergedOf(plan: HighlightMergePlan): Merged = when (plan) {
        is Merged -> plan
        else -> error("应为 Merged 态：$plan")
    }

    // ---------- 主路径：相邻 / 重叠并入 ----------

    /** 同章同色首尾相接的两条并入同一段；改坏相邻并入规则本测红。 */
    @Test
    fun adjacentSameChapterSameColorMerge() {
        val plan = HighlightMergePlanner.plan(
            listOf(
                interval("a", start = 0, end = 3),
                interval("b", start = 3, end = 6),
            ),
        )

        val merged = mergedOf(plan)
        assertEquals(1, merged.segments.size)
        assertEquals(1, merged.mergedCount)
        val segment = merged.segments.first()
        assertEquals(0, segment.start)
        assertEquals(6, segment.end)
        assertEquals(listOf("a", "b"), segment.sourceIds)
    }

    /** 同章同色重叠区间并入，段终点随重叠后延；改坏重叠并入规则本测红。 */
    @Test
    fun overlappingIntervalsMerge() {
        val plan = HighlightMergePlanner.plan(
            listOf(
                interval("a", start = 0, end = 6),
                interval("b", start = 4, end = 10),
            ),
        )

        val segment = mergedOf(plan).segments.first()
        assertEquals(0, segment.start)
        assertEquals(10, segment.end)
        assertEquals(listOf("a", "b"), segment.sourceIds)
    }

    /** 三条首尾相接链式并入一段；改坏链式成段本测红。 */
    @Test
    fun threeChainMergesIntoOneSegment() {
        val plan = HighlightMergePlanner.plan(
            listOf(
                interval("a", start = 0, end = 3),
                interval("b", start = 3, end = 6),
                interval("c", start = 6, end = 9),
            ),
        )

        val merged = mergedOf(plan)
        assertEquals(1, merged.segments.size)
        assertEquals(2, merged.mergedCount)
        assertEquals(9, merged.segments.first().end)
    }

    /** 间隙恰等于容差（1 字符）并入；改坏容差边界口径本测红。 */
    @Test
    fun gapEqualToToleranceMerges() {
        val plan = HighlightMergePlanner.plan(
            listOf(
                interval("a", start = 0, end = 2),
                interval("b", start = 3, end = 5),
            ),
            gapTolerance = 1,
        )

        assertEquals(1, segmentsOf(plan).size)
    }

    /** 间隙超出容差即另起一段；改坏超容差另起规则本测红。 */
    @Test
    fun gapBeyondToleranceSeparates() {
        val plan = HighlightMergePlanner.plan(
            listOf(
                interval("a", start = 0, end = 2),
                interval("b", start = 4, end = 6),
            ),
            gapTolerance = 1,
        )

        val segments = segmentsOf(plan)
        assertEquals(2, segments.size)
        assertEquals("a", segments.first().sourceIds.first())
        assertEquals("b", segments.last().sourceIds.first())
    }

    // ---------- 跨章 / 异色确定序 ----------

    /** 章节不同即使首尾相接也不合并；改坏跨章不并规则本测红。 */
    @Test
    fun differentChapterDoesNotMerge() {
        val plan = HighlightMergePlanner.plan(
            listOf(
                interval("a", chapter = 0, start = 0, end = 4),
                interval("b", chapter = 1, start = 4, end = 8),
            ),
        )

        val segments = segmentsOf(plan)
        assertEquals(2, segments.size)
        assertEquals(0, segments[0].chapterIndex)
        assertEquals(1, segments[1].chapterIndex)
    }

    /** 同章重叠但色档不同不合并；改坏异色不并规则本测红。 */
    @Test
    fun overlappingDifferentColorDoesNotMerge() {
        val plan = HighlightMergePlanner.plan(
            listOf(
                interval("a", start = 0, end = 6, color = "text-accent"),
                interval("b", start = 4, end = 10, color = "brand-gold"),
            ),
        )

        val segments = segmentsOf(plan)
        assertEquals(2, segments.size)
        assertEquals("text-accent", segments[0].colorToken)
        assertEquals("brand-gold", segments[1].colorToken)
    }

    /** 相邻但色档不同仍另起一段；改坏相邻异色判定本测红。 */
    @Test
    fun adjacentDifferentColorStillSeparate() {
        val plan = HighlightMergePlanner.plan(
            listOf(
                interval("a", start = 0, end = 4, color = "text-accent"),
                interval("b", start = 4, end = 8, color = "brand-gold"),
            ),
        )

        assertEquals(2, segmentsOf(plan).size)
    }

    // ---------- 拒绝分支 ----------

    /** 空区间列表落 EmptyIntervals 拒绝；改坏空集闸本测红。 */
    @Test
    fun emptyListRejectedAsEmptyIntervals() {
        val plan = HighlightMergePlanner.plan(emptyList())

        val rejected = plan as EmptyIntervals
        assertEquals(HighlightMergeRejectReason.EMPTY_INTERVALS, rejected.code)
        assertTrue(rejected.reason.isNotBlank())
        assertTrue(rejected.offendingIds.isEmpty())
    }

    /** 起点为负落 IntervalNegative 拒绝；改坏负偏移闸本测红。 */
    @Test
    fun negativeStartRejected() {
        val plan = HighlightMergePlanner.plan(
            listOf(interval("a", start = -1, end = 4)),
        )

        val rejected = plan as IntervalNegative
        assertEquals(HighlightMergeRejectReason.INTERVAL_NEGATIVE, rejected.code)
        assertEquals(-1, rejected.start)
        assertEquals(4, rejected.end)
        assertEquals(listOf("a"), rejected.offendingIds)
    }

    /** 终点为负落 IntervalNegative 拒绝；改坏负终点闸本测红。 */
    @Test
    fun negativeEndRejected() {
        val plan = HighlightMergePlanner.plan(
            listOf(interval("a", start = 0, end = -2)),
        )

        val rejected = plan as IntervalNegative
        assertEquals(0, rejected.start)
        assertEquals(-2, rejected.end)
    }

    /** 起点大于终点落 IntervalReversed 拒绝；改坏倒序闸本测红。 */
    @Test
    fun reversedIntervalRejected() {
        val plan = HighlightMergePlanner.plan(
            listOf(interval("a", start = 8, end = 3)),
        )

        val rejected = plan as IntervalReversed
        assertEquals(HighlightMergeRejectReason.INTERVAL_REVERSED, rejected.code)
        assertEquals(8, rejected.start)
        assertEquals(3, rejected.end)
        assertEquals(listOf("a"), rejected.offendingIds)
    }

    /** 条数超上限落 OverLimit 拒绝，不截断后段；改坏条数闸本测红。 */
    @Test
    fun overLimitRejected() {
        val intervals = (1..3).map { interval("n$it", start = 0, end = 2) }

        val plan = HighlightMergePlanner.plan(intervals, intervalLimit = 2)

        val rejected = plan as OverLimit
        assertEquals(HighlightMergeRejectReason.OVER_LIMIT, rejected.code)
        assertEquals(3, rejected.received)
        assertEquals(2, rejected.limit)
        assertTrue(rejected.reason.isNotBlank())
    }

    /** 超上限判定以传入上限为准；改坏上限入参接线本测红。 */
    @Test
    fun overLimitUsesPassedLimit() {
        val intervals = (1..HighlightMergeLimits.MAX_INTERVAL_COUNT + 1)
            .map { interval("n$it", start = 0, end = 2) }

        val plan = HighlightMergePlanner.plan(intervals)

        val rejected = plan as OverLimit
        assertEquals(HighlightMergeLimits.MAX_INTERVAL_COUNT + 1, rejected.received)
        assertEquals(HighlightMergeLimits.MAX_INTERVAL_COUNT, rejected.limit)
    }

    // ---------- 确定性 / 纯度 ----------

    /** 乱序输入按章节、起点、终点、标识归一升序；改坏确定性定序本测红。 */
    @Test
    fun unsortedInputNormalizedToAscendingOrder() {
        val shuffled = listOf(
            interval("b", chapter = 0, start = 3, end = 6),
            interval("c", chapter = 1, start = 0, end = 4),
            interval("a", chapter = 0, start = 0, end = 3),
        )

        val plan = HighlightMergePlanner.plan(shuffled)

        val ordered = mergedOf(plan).orderedIntervals
        assertEquals(listOf("a", "b", "c"), ordered.map { it.id })
    }

    /** 同一输入重复调用结果逐字段一致；改坏幂等性本测红。 */
    @Test
    fun repeatedCallsAreIdempotent() {
        val intervals = listOf(
            interval("a", start = 0, end = 3),
            interval("b", start = 3, end = 6),
        )

        val first = HighlightMergePlanner.plan(intervals)
        val second = HighlightMergePlanner.plan(intervals)

        assertEquals(first, second)
    }

    /** 不同排列产出相同裁决；改坏排列无关确定性本测红。 */
    @Test
    fun differentPermutationsYieldIdenticalResult() {
        val permutationA = listOf(
            interval("a", chapter = 0, start = 0, end = 3),
            interval("b", chapter = 0, start = 3, end = 6),
            interval("c", chapter = 1, start = 0, end = 4),
        )
        val permutationB = listOf(
            interval("c", chapter = 1, start = 0, end = 4),
            interval("a", chapter = 0, start = 0, end = 3),
            interval("b", chapter = 0, start = 3, end = 6),
        )

        val resultA = HighlightMergePlanner.plan(permutationA)
        val resultB = HighlightMergePlanner.plan(permutationB)

        assertEquals(resultA, resultB)
    }

    /** 归并不原地改动入参列表；改坏纯度约定本测红。 */
    @Test
    fun inputListIsNotMutated() {
        val original = listOf(
            interval("b", chapter = 0, start = 3, end = 6),
            interval("a", chapter = 0, start = 0, end = 3),
        )
        val snapshot = original.map { it.id }

        HighlightMergePlanner.plan(original)

        assertEquals(snapshot, original.map { it.id })
    }

    /** 单条合法区间自成一段，落 Separate；改坏单条口径本测红。 */
    @Test
    fun singleIntervalStaysSeparate() {
        val plan = HighlightMergePlanner.plan(
            listOf(interval("only", start = 2, end = 5)),
        )

        val segments = segmentsOf(plan)
        assertEquals(1, segments.size)
        assertEquals(1, segments.first().memberCount)
    }

    /** 混合批次：同章同色成对并入，跨章与异色各自成段；改坏分组组合口径本测红。 */
    @Test
    fun mixedBatchSplitsByChapterAndColor() {
        val plan = HighlightMergePlanner.plan(
            listOf(
                interval("a", chapter = 0, start = 0, end = 3),
                interval("b", chapter = 0, start = 3, end = 6),
                interval("c", chapter = 1, start = 0, end = 3),
                interval("d", chapter = 0, start = 0, end = 3, color = "brand-gold"),
            ),
        )

        val merged = mergedOf(plan)
        assertEquals(3, merged.segments.size)
        assertEquals(1, merged.mergedCount)
        assertEquals(listOf("a", "b"), merged.segments[0].sourceIds)
        assertEquals(1, merged.segments[1].chapterIndex)
        assertEquals("brand-gold", merged.segments[2].colorToken)
    }
}

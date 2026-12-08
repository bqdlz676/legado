package io.legado.app.core.host.orecartweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 双权重排序宿主测试：覆盖两套方案、TopK 截断、空态、非法入参、幂等与贡献分解。
 */
class OrecartweightHostTest {

    private val host = OrecartweightHost()
    private val stats = OrecartweightStats()

    @Test
    fun balanced_ranksByWeightedScore() {
        // 均衡方案：大体量低品位段压过小体量高品位段，A 居首
        val segments = listOf(
            SegmentInput("A", 10.0, 0.2),
            SegmentInput("B", 2.0, 0.9)
        )
        val rank = host.rank(segments, WeightScheme.BALANCED)
        assertTrue(rank.isOk)
        assertEquals("A", rank.items.first().segmentId)
    }

    @Test
    fun gradeFirst_boostsHighGrade() {
        // 品位优先方案：高品位段反超大体量段，B 居首
        val segments = listOf(
            SegmentInput("A", 10.0, 0.2),
            SegmentInput("B", 2.0, 0.9)
        )
        val rank = host.rank(segments, WeightScheme.GRADE_FIRST)
        assertEquals("B", rank.items.first().segmentId)
    }

    @Test
    fun topK_truncatesResult() {
        // TopK=1：全量两条，榜首只取一条
        val segments = listOf(
            SegmentInput("A", 10.0, 0.2),
            SegmentInput("B", 2.0, 0.9)
        )
        val rank = host.rank(segments, WeightScheme.BALANCED, 1)
        assertEquals(2, rank.items.size)
        assertEquals(1, rank.topK.size)
        assertEquals(rank.items.first().segmentId, rank.topK.first().segmentId)
    }

    @Test
    fun emptyList_error3001() {
        // 空清单：错误码 3001，两个清单均为空，不抛异常
        val rank = host.rank(emptyList(), WeightScheme.BALANCED)
        assertTrue(rank.errorCode == 3001)
        assertTrue(rank.items.isEmpty())
        assertTrue(rank.topK.isEmpty())
    }

    @Test
    fun negativeTopK_error3002() {
        // TopK 为负：错误码 3002，不回传排序条目
        val segments = listOf(SegmentInput("A", 10.0, 0.2))
        val rank = host.rank(segments, WeightScheme.BALANCED, -1)
        assertEquals(3002, rank.errorCode)
        assertTrue(rank.items.isEmpty())
    }

    @Test
    fun allZeroVolumes_noDivideByZero() {
        // 体积全为零：归一分母为零，体积段归 0，品位段仍可排序，不抛异常
        val segments = listOf(
            SegmentInput("A", 0.0, 0.3),
            SegmentInput("B", 0.0, 0.8)
        )
        val rank = host.rank(segments, WeightScheme.BALANCED)
        assertTrue(rank.isOk)
        assertEquals("B", rank.items.first().segmentId)
    }

    @Test
    fun negativeVolume_treatedZero() {
        // 负体积按零处理，不参与体量归一
        val segments = listOf(SegmentInput("A", -5.0, 0.5))
        val rank = host.rank(segments, WeightScheme.BALANCED)
        assertEquals(0.0, rank.items.first().rawVolume, 1e-9)
    }

    @Test
    fun nanGrade_treatedZero() {
        // 品位为 NaN 按零处理，不出 NaN 分
        val segments = listOf(SegmentInput("A", 5.0, Double.NaN))
        val rank = host.rank(segments, WeightScheme.BALANCED)
        assertEquals(0.0, rank.items.first().rawGrade, 1e-9)
        assertFalseNaN(rank.items.first().score)
    }

    @Test
    fun gradeAboveOne_clamped() {
        // 品位越界截断到 1，不保留大于 1 的值
        val segments = listOf(SegmentInput("A", 5.0, 1.8))
        val rank = host.rank(segments, WeightScheme.BALANCED)
        assertEquals(1.0, rank.items.first().rawGrade, 1e-9)
    }

    @Test
    fun sharesSumToOne() {
        // 贡献分解：两条占比相加为一，误差在浮点容差内
        val segments = listOf(
            SegmentInput("A", 10.0, 0.2),
            SegmentInput("B", 2.0, 0.9)
        )
        val rank = host.rank(segments, WeightScheme.BALANCED)
        for (item in rank.items) {
            assertEquals(1.0, item.volumeShare + item.gradeShare, 1e-9)
        }
    }

    @Test
    fun rankTwice_isIdempotent() {
        // 幂等：同一清单两次排序，榜首次序与总分一致
        val segments = listOf(
            SegmentInput("A", 10.0, 0.2),
            SegmentInput("B", 2.0, 0.9)
        )
        val first = host.rank(segments, WeightScheme.GRADE_FIRST)
        val second = host.rank(segments, WeightScheme.GRADE_FIRST)
        assertEquals(first.items.map { it.segmentId }, second.items.map { it.segmentId })
        assertEquals(first.items.first().score, second.items.first().score, 1e-9)
    }

    @Test
    fun singleSegment_rankFirst() {
        // 单条条目：自身即榜首，归一体积为 1
        val rank = host.rank(listOf(SegmentInput("S", 4.0, 0.6)), WeightScheme.BALANCED)
        assertEquals(1, rank.items.size)
        assertEquals("S", rank.topK.first().segmentId)
        assertEquals(1.0, rank.items.first().normalizedVolume, 1e-9)
    }

    @Test
    fun topZeroK_topKEmptyButItemsPresent() {
        // TopK=0：全量仍在，截取清单为空，不算错误
        val segments = listOf(SegmentInput("A", 10.0, 0.2))
        val rank = host.rank(segments, WeightScheme.BALANCED, 0)
        assertTrue(rank.isOk)
        assertEquals(1, rank.items.size)
        assertTrue(rank.topK.isEmpty())
    }

    @Test
    fun stats_topSegmentAndAverages() {
        // 聚合：榜首、条目数、条均品位与体积与手算一致
        val segments = listOf(
            SegmentInput("A", 10.0, 0.2),
            SegmentInput("B", 2.0, 0.8)
        )
        val rank = host.rank(segments, WeightScheme.BALANCED)
        val summary = stats.summarize(rank)
        assertEquals(2, summary.total)
        assertEquals("A", summary.topSegmentId)
        assertEquals(0.5, summary.averageGrade, 1e-9)
        assertEquals(6.0, summary.averageVolume, 1e-9)
    }

    @Test
    fun tieBreak_stableById() {
        // 同分按段号升序：a 先于 b，重复调用次序稳定
        val segments = listOf(
            SegmentInput("b", 5.0, 0.5),
            SegmentInput("a", 5.0, 0.5)
        )
        val rank = host.rank(segments, WeightScheme.BALANCED)
        assertEquals("a", rank.items.first().segmentId)
    }

    @Test
    fun schemeWeightsRecorded() {
        // 条目上回写所用权重：品位优先条目的品位权重为 0.7
        val segments = listOf(SegmentInput("A", 5.0, 0.5))
        val rank = host.rank(segments, WeightScheme.GRADE_FIRST)
        assertEquals(0.7, rank.items.first().gradeWeight, 1e-9)
        assertEquals(0.3, rank.items.first().volumeWeight, 1e-9)
    }

    @Test
    fun compareSchemes_topChangesBetweenBalancedAndGradeFirst() {
        val segments = listOf(
            SegmentInput("A", 10.0, 0.2),
            SegmentInput("B", 2.0, 0.9)
        )
        val both = host.rankBoth(segments)
        assertTrue(both.containsKey(WeightScheme.BALANCED))
        assertTrue(both.containsKey(WeightScheme.GRADE_FIRST))

        val cmp = host.compareSchemes(segments)
        assertEquals("A", cmp.balancedTopId)
        assertEquals("B", cmp.gradeFirstTopId)
        assertTrue(cmp.topChanged)
        assertEquals("切换到品位优先方案后榜首换位", cmp.note)

        assertEquals("均衡", host.schemeLabel(WeightScheme.BALANCED))
        assertEquals(0.6, host.scoreOf(1.0, 0.2, WeightScheme.BALANCED), 1e-9)
    }

    @Test
    fun breakdownAndTopIdQueriesUseCleanedSegments() {
        val segments = listOf(
            SegmentInput("A", 10.0, 0.2),
            SegmentInput("B", 2.0, 0.9)
        )
        val rank = host.rank(segments, WeightScheme.BALANCED)
        val top = rank.items.first()
        val bd = host.breakdown(top)
        assertEquals("A", bd.segmentId)
        assertEquals(0.5, bd.volumeContribution, 1e-9)
        assertEquals(0.1, bd.gradeContribution, 1e-9)

        assertEquals(listOf("A"), host.topIds(rank, 1))
        assertTrue(host.topIds(rank, 0).isEmpty())
        // 第 3 轮 was=A 为旧主件残留；当前实现 highestGradeId 按 rawGrade 降序破并列（OrecartweightHost.kt L120-126），B 等级 0.9 最高，保留原期望 B。
        assertEquals("B", host.highestGradeId(rank.items))
        assertEquals("A", host.largestVolumeId(rank.items))
    }

    @Test
    fun evidenceRanksBandsAndThresholdBoundary() {
        val segments = listOf(
            SegmentInput("A", 10.0, 0.2),
            SegmentInput("B", 2.0, 0.9)
        )
        val rank = host.rank(segments, WeightScheme.BALANCED)
        assertEquals(listOf("A", "B"), host.volumeRankedIds(rank.items))
        assertEquals(listOf("B", "A"), host.gradeRankedIds(rank.items))

        assertEquals(listOf("B"), host.segmentsAboveGrade(rank.items, 0.5))
        assertTrue(host.segmentsAboveGrade(rank.items, 1.5).isEmpty())
        val bands = host.gradeBands(rank.items)
        assertEquals(listOf("A"), bands["low"])
        assertEquals(emptyList<String>(), bands["mid"])
        assertEquals(listOf("B"), bands["high"])

        val solo = host.rank(listOf(SegmentInput("S", 4.0, 0.6)), WeightScheme.BALANCED)
        assertEquals(0.375, host.averageGradeShare(solo.items), 1e-9)
        assertTrue(host.averageGradeShare(emptyList()).equals(0.0))
    }

    @Test
    fun textsFallbackAndSchemeOpposite() {
        val segments = listOf(
            SegmentInput("A", 10.0, 0.2),
            SegmentInput("B", 2.0, 0.9)
        )
        val rank = host.rank(segments, WeightScheme.BALANCED)
        assertEquals("体积占比 83%，品位占比 16%", host.contributionText(rank.items.first()))

        val emptyRank = host.emptyRank(WeightScheme.BALANCED)
        assertTrue(!emptyRank.isOk)
        assertEquals(3001, emptyRank.errorCode)
        assertEquals("排序无效：矿段清单为空", host.rankDescription(emptyRank))
        assertEquals("均衡方案，共 2 段，榜首 A", host.rankDescription(rank))

        assertEquals(WeightScheme.GRADE_FIRST, WeightScheme.BALANCED.opposite())
        assertEquals(WeightScheme.BALANCED, WeightScheme.GRADE_FIRST.opposite())
        assertEquals(1.0, WeightScheme.BALANCED.weightSum(), 1e-9)
    }

    @Test
    fun statsRemainingSummariesAndEmptyBaseline() {
        val segments = listOf(
            SegmentInput("A", 10.0, 0.2),
            SegmentInput("B", 2.0, 0.9)
        )
        val rank = host.rank(segments, WeightScheme.BALANCED)
        val summary = stats.summarize(rank)
        assertEquals(listOf("A", "B"), summary.topThreeIds)
        assertTrue(!summary.gradeDominated)
        assertEquals(1.15, summary.totalScore, 1e-9)
        assertEquals(0.575, summary.averageScore, 1e-9)

        assertEquals("A、B", stats.topThreeText(summary))
        assertTrue(!stats.hasMoreThanThree(summary))
        assertEquals("条均品位 0.55", stats.gradeAverageText(summary))
        assertEquals("榜首 A（均衡，体积主导）", stats.summaryLine(rank, summary))
        assertEquals(0.6, stats.volumeConcentration(rank), 1e-9)

        val empty = stats.empty()
        assertEquals(0, empty.total)
        assertEquals("", empty.topSegmentId)
        assertTrue(empty.topThreeIds.isEmpty())
        assertEquals("无品位数据", stats.gradeAverageText(empty))
        assertEquals("无可排序矿段", stats.summaryLine(host.emptyRank(WeightScheme.BALANCED), empty))
        assertTrue(stats.volumeConcentration(host.emptyRank(WeightScheme.BALANCED)).equals(0.0))
    }

    private fun assertFalseNaN(value: Double) {
        // 辅助断言：分数不得为 NaN，避免逐处写重复判断
        assertTrue(!value.isNaN())
    }
}

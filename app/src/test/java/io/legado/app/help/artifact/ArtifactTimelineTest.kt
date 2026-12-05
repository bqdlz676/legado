package io.legado.app.help.artifact

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 名物时序分布纯 JVM 验收（只用 org.junit + java.*，不依赖 Android / Compose / 资源）。
 *
 * 覆盖：等宽桶密度聚合、首见末见章、超均值活跃区间、首末之间断裂段、消失后回归点、共现峰排序与截断、
 * 桶数粒度影响、单次出现稀疏、全书未出现；边界：名物空、出现清单空、桶数 0 / 越界、共现上限越界、
 * 章序越界、命中数为负、两次调用确定性。既有 W139 引用索引与 W123 曲线件只读参考，本测试不改既有文件。
 */
class ArtifactTimelineTest {

    /**
     * JUnit 4.13.2 的 [org.junit.Assert] 未提供 assertInstanceOf；本私有封装保持「类型断言 + 回传实例」
     * 语义，等价 JUnit5 `Assertions.assertInstanceOf`；调用点签名与原写法一致。
     */
    private fun <T> assertInstanceOf(expected: Class<T>, actual: Any?): T {
        org.junit.Assert.assertTrue(expected.isInstance(actual))
        @Suppress("UNCHECKED_CAST")
        return actual as T
    }

    /** 章级命中夹具：省去展开 data class。 */
    private fun occ(seq: Int, count: Int) = ArtifactTimeline.Occurrence(seq, count)

    /** 时序入口夹具：默认 10 章 / 10 桶，省去逐个传默认参。 */
    private fun analyze(
        name: String = "名物",
        chapterCount: Int = 10,
        occurrences: List<ArtifactTimeline.Occurrence>,
        peers: Map<String, List<ArtifactTimeline.Occurrence>> = emptyMap(),
        bucketCount: Int = ArtifactTimeline.DEFAULT_BUCKET_COUNT,
        topPeers: Int = ArtifactTimeline.DEFAULT_TOP_PEERS,
    ) = ArtifactTimeline.analyze(name, chapterCount, occurrences, peers, bucketCount, topPeers)

    /** 从 Traced 态取时序快照；非 Traced 态直接失败并给出态名，不留裸 null。 */
    private fun tracedOf(result: ArtifactTimeline.TimelineResult): ArtifactTimeline.Timeline {
        assertInstanceOf(ArtifactTimeline.TimelineResult.Traced::class.java, result)
        return (result as ArtifactTimeline.TimelineResult.Traced).timeline
    }

    /** 取时序快照：Traced / Sparse 均带桶分布，粒度类用例不裁状态；其余态失败。 */
    private fun timelineOf(result: ArtifactTimeline.TimelineResult): ArtifactTimeline.Timeline = when (result) {
        is ArtifactTimeline.TimelineResult.Traced -> result.timeline
        is ArtifactTimeline.TimelineResult.Sparse -> result.timeline
        else -> {
            assertInstanceOf(ArtifactTimeline.TimelineResult.Traced::class.java, result)
            error("不可达")
        }
    }

    @Test
    fun `密度曲线按等宽桶聚合并给出进度边界`() {
        val timeline = tracedOf(
            analyze(
                occurrences = listOf(occ(0, 2), occ(9, 1)),
            ),
        )

        assertEquals(10, timeline.buckets.size)
        assertEquals(2, timeline.buckets.first().hits)
        assertEquals(1, timeline.buckets.last().hits)
        assertEquals(0.0, timeline.buckets.first().startProgress, 1e-9)
        assertEquals(1.0, timeline.buckets.last().endProgress, 1e-9)
        // 首桶含第 0 章，末桶含第 9 章；中间空桶保留以画沉寂带。
        assertEquals(listOf(0), timeline.buckets.first().chapters)
        assertEquals(listOf(9), timeline.buckets.last().chapters)
        assertEquals(3, timeline.totalHits)
    }

    @Test
    fun `首见末见章与总命中按章序归并`() {
        val timeline = tracedOf(
            analyze(
                occurrences = listOf(occ(8, 2), occ(2, 1), occ(5, 3), occ(2, 1)),
            ),
        )

        assertEquals(2, timeline.firstSeenChapter)
        assertEquals(8, timeline.lastSeenChapter)
        // 同章重复登记合并：第 2 章 1+1=2，合计 2+2+3=7。
        assertEquals(7, timeline.totalHits)
    }

    @Test
    fun `活跃区间聚合超均值的连续桶段`() {
        val timeline = tracedOf(
            analyze(
                occurrences = listOf(occ(2, 5), occ(3, 5), occ(7, 1)),
            ),
        )

        // 总命中 11，桶均 1.1；第 2、3 桶 5>1.1 成段，第 7 桶 1 未超均值不记段。
        assertEquals(1.1, timeline.meanDensity, 1e-9)
        assertEquals(1, timeline.activeSpans.size)
        val span = timeline.activeSpans.single()
        assertEquals(2..3, span.bucketRange)
        assertEquals(10, span.totalHits)
    }

    @Test
    fun `断裂段记录首末之间的连续空桶`() {
        val timeline = tracedOf(
            analyze(
                occurrences = listOf(occ(1, 1), occ(5, 1), occ(8, 1)),
            ),
        )

        // 首桶 1、末桶 8；中间空桶 2,3,4 成一段，6,7 成一段；轴首第 0 桶与轴尾不记沉寂。
        assertEquals(2, timeline.gaps.size)
        val firstGap = timeline.gaps.first()
        assertEquals(2..4, firstGap.bucketRange)
        assertEquals(3, firstGap.emptyBuckets)
        val lastGap = timeline.gaps.last()
        assertEquals(6..7, lastGap.bucketRange)
        assertEquals(2, lastGap.emptyBuckets)
    }

    @Test
    fun `消失后回归单独标记回归点与沉寂桶数`() {
        val timeline = tracedOf(
            analyze(
                occurrences = listOf(occ(1, 1), occ(5, 1), occ(8, 1)),
            ),
        )

        assertEquals(2, timeline.regressions.size)
        val first = timeline.regressions.first()
        assertEquals(5, first.chapterSeq)
        assertEquals(3, first.afterGapBuckets)
        val second = timeline.regressions.last()
        assertEquals(8, second.chapterSeq)
        assertEquals(2, second.afterGapBuckets)
    }

    @Test
    fun `共现峰按共享桶数与共现命中排序并截断上限`() {
        val target = listOf(occ(2, 3), occ(5, 2), occ(8, 1))
        val peers = mapOf(
            "甲" to listOf(occ(2, 2), occ(5, 1)),
            "乙" to listOf(occ(2, 1), occ(5, 1), occ(8, 1)),
            "丙" to listOf(occ(2, 1)),
        )
        val timeline = tracedOf(analyze(occurrences = target, peers = peers, topPeers = 2))

        // 乙共享 3 桶居首；甲共享 2 桶次之；丙共享 1 桶被上限截断。
        assertEquals(2, timeline.coPeaks.size)
        assertEquals("乙", timeline.coPeaks.first().peer)
        assertEquals(3, timeline.coPeaks.first().sharedBuckets)
        assertEquals("甲", timeline.coPeaks.last().peer)
        assertEquals(2, timeline.coPeaks.last().sharedBuckets)
        // 乙峰值桶为共现 min 最高的第 2 桶（min(3,1)=1 与第 5、8 桶并列，取序号靠前者）。
        assertEquals(2, timeline.coPeaks.first().peakBucket)
    }

    @Test
    fun `桶数影响粒度桶序列长度与进度边界随参数变化`() {
        val coarse = timelineOf(analyze(occurrences = listOf(occ(1, 1)), bucketCount = 5))
        val fine = timelineOf(analyze(occurrences = listOf(occ(1, 1)), bucketCount = 20))

        assertEquals(5, coarse.buckets.size)
        assertEquals(20, fine.buckets.size)
        assertEquals(1.0, coarse.buckets.last().endProgress, 1e-9)
        assertEquals(1.0, fine.buckets.last().endProgress, 1e-9)
        // 桶越细，第 1 章（进度 0.1）落点桶序号随粒度变化：5 桶落第 0 桶，20 桶落第 2 桶。
        assertEquals(0, coarse.buckets.indexOfFirst { it.hits > 0 })
        assertEquals(2, fine.buckets.indexOfFirst { it.hits > 0 })
    }

    @Test
    fun `单次出现落稀疏态仍给桶分布与首末见章`() {
        val result = analyze(occurrences = listOf(occ(3, 1)))

        assertInstanceOf(ArtifactTimeline.TimelineResult.Sparse::class.java, result)
        val sparse = result as ArtifactTimeline.TimelineResult.Sparse
        assertEquals(3, sparse.timeline.firstSeenChapter)
        assertEquals(3, sparse.timeline.lastSeenChapter)
        assertEquals(1, sparse.timeline.totalHits)
        assertTrue(sparse.reason.contains("单次出现"))
    }

    @Test
    fun `全书未出现落 Absent 带回名物与理由`() {
        val result = analyze(occurrences = listOf(occ(0, 0)))

        assertInstanceOf(ArtifactTimeline.TimelineResult.Absent::class.java, result)
        val absent = result as ArtifactTimeline.TimelineResult.Absent
        assertEquals("名物", absent.name)
        assertTrue(absent.reason.contains("未出现"))
    }

    @Test
    fun `名物为空拒绝落 InsufficientData`() {
        val result = analyze(name = "   ", occurrences = listOf(occ(0, 1)))

        assertInstanceOf(ArtifactTimeline.TimelineResult.InsufficientData::class.java, result)
        assertTrue((result as ArtifactTimeline.TimelineResult.InsufficientData).reason.contains("名物为空"))
    }

    @Test
    fun `桶数为 0 与超上限拒绝落 InsufficientData`() {
        val zero = analyze(occurrences = listOf(occ(0, 1)), bucketCount = 0)
        assertInstanceOf(ArtifactTimeline.TimelineResult.InsufficientData::class.java, zero)
        assertTrue((zero as ArtifactTimeline.TimelineResult.InsufficientData).reason.contains("桶数越界"))

        val over = analyze(occurrences = listOf(occ(0, 1)), bucketCount = 999)
        assertInstanceOf(ArtifactTimeline.TimelineResult.InsufficientData::class.java, over)
        assertTrue((over as ArtifactTimeline.TimelineResult.InsufficientData).reason.contains("桶数越界"))
    }

    @Test
    fun `共现上限越界拒绝落 InsufficientData`() {
        val low = analyze(occurrences = listOf(occ(0, 1)), topPeers = 0)
        assertInstanceOf(ArtifactTimeline.TimelineResult.InsufficientData::class.java, low)
        assertTrue((low as ArtifactTimeline.TimelineResult.InsufficientData).reason.contains("共现上限越界"))

        val high = analyze(occurrences = listOf(occ(0, 1)), topPeers = 99)
        assertInstanceOf(ArtifactTimeline.TimelineResult.InsufficientData::class.java, high)
        assertTrue((high as ArtifactTimeline.TimelineResult.InsufficientData).reason.contains("共现上限越界"))
    }

    @Test
    fun `章序越界拒绝落 InsufficientData`() {
        val result = analyze(occurrences = listOf(occ(10, 1)))

        assertInstanceOf(ArtifactTimeline.TimelineResult.InsufficientData::class.java, result)
        assertTrue((result as ArtifactTimeline.TimelineResult.InsufficientData).reason.contains("章序越界"))
    }

    @Test
    fun `出现清单为空拒绝落 InsufficientData`() {
        val result = analyze(occurrences = emptyList())

        assertInstanceOf(ArtifactTimeline.TimelineResult.InsufficientData::class.java, result)
        assertTrue((result as ArtifactTimeline.TimelineResult.InsufficientData).reason.contains("出现为空"))
    }

    @Test
    fun `命中数为负拒绝落 InsufficientData`() {
        val result = analyze(occurrences = listOf(occ(2, -1)))

        assertInstanceOf(ArtifactTimeline.TimelineResult.InsufficientData::class.java, result)
        assertTrue((result as ArtifactTimeline.TimelineResult.InsufficientData).reason.contains("命中数为负"))
    }

    @Test
    fun `两次同输入调用结果一致确定性`() {
        val peers = mapOf("甲" to listOf(occ(2, 2), occ(5, 1)), "乙" to listOf(occ(8, 1)))
        val first = tracedOf(analyze(occurrences = listOf(occ(2, 3), occ(5, 2), occ(8, 1)), peers = peers))
        val second = tracedOf(analyze(occurrences = listOf(occ(2, 3), occ(5, 2), occ(8, 1)), peers = peers))

        assertEquals(first.buckets, second.buckets)
        assertEquals(first.activeSpans, second.activeSpans)
        assertEquals(first.gaps, second.gaps)
        assertEquals(first.regressions, second.regressions)
        assertEquals(first.coPeaks, second.coPeaks)
    }
}

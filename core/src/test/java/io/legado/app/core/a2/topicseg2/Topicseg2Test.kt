package io.legado.app.core.a2.topicseg2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * topicseg2 三件（TopicSegmentKernel2 / Model / TopicStats2）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：滑窗 Jaccard 相似度、段界显著度打分、最短段长约束、
 * 无显著段界整段返回；空表 INVALID；超限 CLAMPED。段下标给具体值，打分落具体区间。
 */
class Topicseg2Test {

    /** 正例：两个无重合主题，段界显著度 1.0 被接受，切两段。 */
    @Test
    fun twoDisjointTopicsOneBound() {
        val report = TopicSegmentKernel2.segment(
            listOf("春夏秋冬风光秀丽山水", "股票债券基金利率汇率"),
        )
        assertEquals(2, report.segments.size)
        assertEquals(1, report.bounds.size)
        assertEquals(0, report.bounds[0].afterPara)
        assertTrue(report.bounds[0].accepted)
        assertEquals(1.0, report.bounds[0].score, 1e-9)
        assertEquals(0, report.segments[0].startPara)
        assertEquals(0, report.segments[0].endPara)
        assertEquals(1, report.segments[1].startPara)
        assertEquals(1, report.segments[1].endPara)
        assertFalse(report.wholeReturned)
        assertEquals(TopicMark2.PLAIN, report.mark)
    }

    /** 同质：两段完全相同，显著度 0.0 无段界，整段返回单段，ASSUMED。 */
    @Test
    fun identicalParagraphsWholeReturned() {
        val report = TopicSegmentKernel2.segment(
            listOf("春夏秋冬风光", "春夏秋冬风光"),
        )
        assertEquals(1, report.segments.size)
        assertEquals(0.0, report.bounds[0].score, 1e-9)
        assertFalse(report.bounds[0].accepted)
        assertTrue(report.wholeReturned)
        assertEquals(TopicMark2.ASSUMED, report.mark)
    }

    /** 非法：空段落表返回空分段 INVALID。 */
    @Test
    fun emptyInputInvalid() {
        val report = TopicSegmentKernel2.segment(emptyList())
        assertTrue(report.segments.isEmpty())
        assertTrue(report.bounds.isEmpty())
        assertFalse(report.wholeReturned)
        assertEquals(TopicMark2.INVALID, report.mark)
    }

    /** 平凡单段：仅一段，整段返回但属平凡情形，PLAIN。 */
    @Test
    fun singleParagraphTrivialPlain() {
        val report = TopicSegmentKernel2.segment(listOf("独一段落自成主题"))
        assertEquals(1, report.segments.size)
        assertTrue(report.wholeReturned)
        assertEquals(TopicMark2.PLAIN, report.mark)
        assertEquals(0, report.segments[0].startPara)
        assertEquals(0, report.segments[0].endPara)
    }

    /** 阈值：部分重合使显著度低于阈值，不接受段界，整段返回。 */
    @Test
    fun belowThresholdWholeReturned() {
        val report = TopicSegmentKernel2.segment(
            listOf("山水风光秀美", "山水风光宜人"),
            threshold = 0.6,
        )
        assertEquals(1, report.segments.size)
        assertFalse(report.bounds[0].accepted)
        assertTrue(report.bounds[0].score < 0.6)
        assertTrue(report.wholeReturned)
    }

    /** 最短段长：首段仅 1 段不达 minLen=2，首界被拒；末段短于 minLen 并入前段。 */
    @Test
    fun minLenRejectsShortBoundary() {
        val report = TopicSegmentKernel2.segment(
            listOf("甲", "乙", "丙丙", "丁丁"),
            minLen = 2,
        )
        assertEquals(3, report.bounds.size)
        assertFalse(report.bounds[0].accepted)
        assertTrue(report.bounds[1].accepted)
        assertFalse(report.bounds[2].accepted)
        assertEquals(2, report.segments.size)
        assertEquals(2, report.segments[1].startPara)
        assertEquals(3, report.segments[1].endPara)
    }

    /** 边界：4 段产出 3 条候选界，打分全部落在 [0,1]。 */
    @Test
    fun boundsCountAndScoreRange() {
        val report = TopicSegmentKernel2.segment(
            listOf("山水", "山水", "风马", "风牛"),
        )
        assertEquals(3, report.bounds.size)
        assertTrue(report.bounds.all { it.score in 0.0..1.0 })
        assertEquals(listOf(0, 1, 2), report.bounds.map { it.afterPara })
    }

    /** 正例：前三段同主题、末段异主题，仅末界被接受，切两段。 */
    @Test
    fun threeParagraphsTwoTopics() {
        val report = TopicSegmentKernel2.segment(
            listOf("春夏秋冬风光", "春夏秋冬山色", "股票债券基金"),
        )
        assertEquals(2, report.segments.size)
        assertFalse(report.bounds[0].accepted)
        assertTrue(report.bounds[1].accepted)
        assertEquals(0, report.segments[0].startPara)
        assertEquals(1, report.segments[0].endPara)
        assertEquals(2, report.segments[1].startPara)
        assertEquals(2, report.segments[1].endPara)
    }

    /** 打分具体值：完全相同两段，段界显著度 0.0。 */
    @Test
    fun identicalScoreZero() {
        val report = TopicSegmentKernel2.segment(listOf("甲乙丙丁", "甲乙丙丁"))
        assertEquals(0.0, report.bounds[0].score, 1e-9)
    }

    /** 打分具体值：无字符重合两段，段界显著度 1.0。 */
    @Test
    fun disjointScoreOne() {
        val report = TopicSegmentKernel2.segment(listOf("甲乙丙丁", "戊己庚辛"))
        assertEquals(1.0, report.bounds[0].score, 1e-9)
    }

    /** 钳制：五段切五段超 maxSegments=2，只保留前两段，CLAMPED。 */
    @Test
    fun clampedMaxSegments() {
        val report = TopicSegmentKernel2.segment(
            listOf("甲", "乙", "丙", "丁", "戊"),
            maxSegments = 2,
        )
        assertEquals(2, report.segments.size)
        assertEquals(TopicMark2.CLAMPED, report.mark)
    }

    /** 末段归并：末段短于 minLen 时并入前段，不留下孤立短段。 */
    @Test
    fun trailingShortSegmentMerged() {
        val report = TopicSegmentKernel2.segment(
            listOf("甲", "乙乙", "丙丙", "丁"),
            minLen = 2,
        )
        assertEquals(2, report.segments.size)
        assertEquals(0, report.segments[0].startPara)
        assertEquals(1, report.segments[0].endPara)
        assertEquals(2, report.segments[1].startPara)
        assertEquals(3, report.segments[1].endPara)
    }

    /** 段界接受标志具体值：无重合界 accepted=true，同质界 accepted=false。 */
    @Test
    fun boundAcceptedFlagsConcrete() {
        val report = TopicSegmentKernel2.segment(
            listOf("甲乙", "甲乙", "戊己"),
        )
        assertFalse(report.bounds[0].accepted)
        assertTrue(report.bounds[1].accepted)
    }

    /** 整段返回文本：单段文本等于原段落以 \n 连接。 */
    @Test
    fun wholeReturnedTextEqualsJoin() {
        val report = TopicSegmentKernel2.segment(
            listOf("春夏秋冬风光", "春夏秋冬风光"),
        )
        assertEquals("春夏秋冬风光\n春夏秋冬风光", report.segments[0].text)
    }

    /** 统计快照三态分桶对账：PLAIN 1、ASSUMED 1、INVALID 1、CLAMPED 1。 */
    @Test
    fun snapshotBuckets() {
        val recorder = TopicStats2Recorder()
        recorder.recordSegment(
            TopicSegmentKernel2.segment(listOf("春夏秋冬风光秀丽山水", "股票债券基金利率汇率")),
        )
        recorder.recordSegment(
            TopicSegmentKernel2.segment(listOf("春夏秋冬风光", "春夏秋冬风光")),
        )
        recorder.recordSegment(TopicSegmentKernel2.segment(emptyList()))
        recorder.recordSegment(
            TopicSegmentKernel2.segment(listOf("甲", "乙", "丙", "丁", "戊"), maxSegments = 2),
        )
        val snap = recorder.snapshot()
        assertEquals(4, snap.rounds)
        assertEquals(5, snap.segmentCount)
        assertEquals(6, snap.boundCount)
        assertEquals(5, snap.acceptedBoundCount)
        assertEquals(1, snap.wholeReturnedCount)
        assertEquals(1, snap.assumedCount)
        assertEquals(1, snap.clampedCount)
        assertEquals(1, snap.invalidCount)
        assertEquals(0, TopicStats2.Empty.invalidCount)
    }
}

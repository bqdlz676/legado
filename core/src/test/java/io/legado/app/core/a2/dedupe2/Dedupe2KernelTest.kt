package io.legado.app.core.a2.dedupe2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * dedupe2 新增三件（Dedupe2Detector / Dedupe2Ngram / Dedupe2Stats2）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：n-gram Jaccard ≥ 阈值入簇；簇内保长、并列保首；
 * 归一后空段判 INVALID 不入簇；阈值 / 阶数越界钳制并标 CLAMPED；统计快照
 * 保留 / 淘汰 / 非法 / 成簇逐项对账。本件与同包既有 Group / Pick 互不引用。
 */
class Dedupe2KernelTest {

    // ── 正例 ──────────────────────────────────────────────────────────────

    /** 正常：整串相同的两段，首段保留，次段淘汰。 */
    @Test
    fun exactDuplicateSecondDropped() {
        val outcome = Dedupe2Detector.detect(listOf("红楼梦 正文", "红楼梦 正文"))
        assertEquals(1, outcome.kept.size)
        assertEquals(0, outcome.kept[0].index)
        assertEquals(1, outcome.dropped.size)
        assertEquals(1, outcome.dropped[0].index)
        assertEquals(1, outcome.clusters.size)
    }

    /** 正常：二元组重叠超过阈值的近重复段，次段判重复淘汰。 */
    @Test
    fun nearDuplicateAboveThresholdMarkedDuplicate() {
        val outcome = Dedupe2Detector.detect(listOf("他走进了院子", "他走进了院子里"))
        assertEquals(1, outcome.kept.size)
        assertEquals(1, outcome.dropped.size)
        assertEquals(1, outcome.clusters.size)
    }

    /** 正常：题材无关、二元组不相交，两段各自保留且不成簇。 */
    @Test
    fun distinctTextsBothKept() {
        val outcome = Dedupe2Detector.detect(listOf("春天花开满山", "夜晚饮酒赋诗"))
        assertEquals(2, outcome.kept.size)
        assertTrue(outcome.dropped.isEmpty())
        assertEquals(2, outcome.clusters.size)
    }

    /** 正常：三入一簇，最长段保留，两段淘汰；并列长度取最早下标。 */
    @Test
    fun clusterOfThreeKeepsLongest() {
        val outcome = Dedupe2Detector.detect(
            listOf("他走进了院子", "他走进了院子里", "他走进了院子"),
        )
        assertEquals(1, outcome.clusters.size)
        assertEquals(1, outcome.kept[0].index)
        assertEquals(listOf(0, 2), outcome.dropped.map { it.index })
    }

    /** 正常：空格与标点噪声归一后同键，仍判重复。 */
    @Test
    fun normalizationNoiseMergesSameKey() {
        val outcome = Dedupe2Detector.detect(listOf("红楼梦 曹雪芹", "红楼梦,曹雪芹"))
        assertEquals(1, outcome.kept.size)
        assertEquals(1, outcome.dropped.size)
        assertTrue(outcome.kept[0].text.startsWith("红楼梦"))
    }

    /** 正常：保留表与淘汰表均按原始下标升序，保序不乱。 */
    @Test
    fun keptListPreservesOriginalOrder() {
        val outcome = Dedupe2Detector.detect(
            listOf("他走进了院子", "他走进了院子里", "他走进了院子"),
        )
        assertEquals(listOf(1), outcome.kept.map { it.index })
        assertEquals(listOf(0, 2), outcome.dropped.map { it.index })
    }

    /** 统计：一对重复加一段空白，保留 1、淘汰 2、非法 1、成簇 1。 */
    @Test
    fun statsRecorderCountsKeptDroppedInvalid() {
        val outcome = Dedupe2Detector.detect(listOf("红楼梦 正文", "红楼梦 正文", ""))
        val recorder = Dedupe2Stats2Recorder()
        recorder.record(outcome)
        val snap = recorder.snapshot()
        assertEquals(3, snap.paragraphCount)
        assertEquals(1, snap.clusterCount)
        assertEquals(1, snap.keptCount)
        assertEquals(2, snap.droppedCount)
        assertEquals(1, snap.invalidCount)
    }

    // ── 边界 ───────────────────────────────────────────────────────────────

    /** 边界：相似度恰等于阈值（1.0）按 ≥ 口径判重复。 */
    @Test
    fun similarityExactlyThresholdBoundaryDuplicate() {
        val outcome = Dedupe2Detector.detect(
            listOf("相同一段文字", "相同一段文字"),
            threshold = 1.0,
        )
        assertEquals(1.0, outcome.threshold, 0.0)
        assertEquals(1, outcome.dropped.size)
    }

    /** 边界：单段不成簇，直接保留。 */
    @Test
    fun singleParagraphKeptNoCluster() {
        val outcome = Dedupe2Detector.detect(listOf("独段"))
        assertEquals(1, outcome.kept.size)
        assertTrue(outcome.clusters.isEmpty())
    }

    /** 边界：一元组模式下两字差一字，重叠过半仍判重复。 */
    @Test
    fun unigramModeSplitsOverlap() {
        val outcome = Dedupe2Detector.detect(listOf("abc", "abd"), threshold = 0.5, n = 1)
        assertEquals(1, outcome.kept.size)
        assertEquals(1, outcome.dropped.size)
    }

    /** 边界：归一后为空的段落判 INVALID，不进簇也不算保留。 */
    @Test
    fun blankParagraphIsInvalidExcluded() {
        val outcome = Dedupe2Detector.detect(listOf("", "   "))
        assertTrue(outcome.kept.isEmpty())
        assertEquals(2, outcome.dropped.size)
        assertTrue(outcome.dropped.all { it.verdict == Dedupe2Verdict.INVALID })
        assertTrue(outcome.clusters.isEmpty())
    }

    /** 边界：簇内成员下标升序，回执可直接回源定位原文。 */
    @Test
    fun clusterMembersSortedInOutcome() {
        val outcome = Dedupe2Detector.detect(
            listOf("他走进了院子", "他走进了院子里", "他走进了院子"),
        )
        assertEquals(listOf(0, 1, 2), outcome.clusters[0].members)
    }

    // ── 非法 ───────────────────────────────────────────────────────────────

    /** 非法：阈值 >1 钳到 1.0，整趟标 CLAMPED，回执带回钳后阈值。 */
    @Test
    fun thresholdAboveOneClamped() {
        val outcome = Dedupe2Detector.detect(listOf("相同一段文字", "相同一段文字"), threshold = 1.5)
        assertEquals(Dedupe2Verdict.CLAMPED, outcome.verdict)
        assertEquals(1.0, outcome.threshold, 0.0)
        assertEquals(1, outcome.dropped.size)
    }

    /** 非法：阈值 <0 钳到 0.0，整趟标 CLAMPED。 */
    @Test
    fun thresholdBelowZeroClamped() {
        val outcome = Dedupe2Detector.detect(listOf("甲段", "乙段"), threshold = -0.2)
        assertEquals(Dedupe2Verdict.CLAMPED, outcome.verdict)
        assertEquals(0.0, outcome.threshold, 0.0)
    }

    /** 非法：空输入判 INVALID；空记录器快照与 Empty 基线一致。 */
    @Test
    fun emptyInputInvalidAndEmptyBaseline() {
        val outcome = Dedupe2Detector.detect(emptyList())
        assertEquals(Dedupe2Verdict.INVALID, outcome.verdict)
        assertTrue(outcome.kept.isEmpty())
        assertTrue(outcome.dropped.isEmpty())
        val recorder = Dedupe2Stats2Recorder()
        assertEquals(Dedupe2Stats2.Empty, recorder.snapshot())
    }
}

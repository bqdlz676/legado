package io.legado.app.core.a2.split2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * split2 三件（Split2Kernel / Cut2 / Split2Stats2）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：标题正则推定开卷；长度阈值超限回退段落边界，首段
 * 超长整段保留标 CLAMPED；相邻卷叠词保首消解；空白段剔进 rejected；空输入 /
 * 空正则 / 非正阈值判 INVALID；统计快照各项逐项对账。
 */
class Split2Test {

    private val titleRegex = Regex("第[一二三四五六七八九十百零0-9]+章.*")

    // ── 正例 ──────────────────────────────────────────────────────────────

    /** 正常：两个标题段把正文切成三卷，卷标题与段序对齐。 */
    @Test
    fun splitByTitlesProducesThreeVolumes() {
        val outcome = Split2Kernel.split(
            listOf(
                "第一章 开端", "正文甲", "正文乙",
                "第二章 发展", "正文丙",
                "第三章 结局", "正文丁",
            ),
            titleRegex,
            4000,
        )
        assertEquals(3, outcome.volumes.size)
        assertEquals("第一章 开端", outcome.volumes[0].title)
        assertEquals("第二章 发展", outcome.volumes[1].title)
        assertEquals("第三章 结局", outcome.volumes[2].title)
        assertEquals(CutBasis2.ASSUMED, outcome.basis)
    }

    /** 正常：跨卷拼接后段落先后顺序与原文一致，不重排不丢段。 */
    @Test
    fun orderPreservedAcrossVolumes() {
        val input = listOf("第一章 开端", "正文甲", "正文乙", "第二章 发展", "正文丙")
        val outcome = Split2Kernel.split(input, titleRegex, 4000)
        val flattened = outcome.volumes.flatMap { it.paragraphs }
        assertEquals(input.map { it.trim() }, flattened)
    }

    /** 正常：单卷超限，回退到标题后的段落边界另起一卷，新卷标 CLAMPED。 */
    @Test
    fun longBodyClampedByLengthThreshold() {
        val body1 = "甲".repeat(4000)
        val body2 = "乙".repeat(4000)
        val outcome = Split2Kernel.split(
            listOf("第一章 开端", body1, body2),
            titleRegex,
            5000,
        )
        assertEquals(2, outcome.volumes.size)
        assertEquals(4006, outcome.volumes[0].charCount)
        assertEquals(4000, outcome.volumes[1].charCount)
        assertEquals(CutBasis2.CLAMPED, outcome.volumes[1].basis)
        assertEquals(CutBasis2.CLAMPED, outcome.basis)
    }

    /** 辅助件：前卷尾与后卷头重复的段，后卷裁掉，保首留在前卷。 */
    @Test
    fun resolveOverlapDropsRepeatedHead() {
        val (prev, next, trimmed) = Cut2.resolveOverlap(
            listOf("第一章", "正文"),
            listOf("正文", "续篇"),
        )
        assertEquals(2, prev.size)
        assertEquals(listOf("续篇"), next)
        assertEquals(1, trimmed)
    }

    /** 正常：归一后空白段剔进 rejected，不进任何卷。 */
    @Test
    fun blankParagraphsGoToRejected() {
        val outcome = Split2Kernel.split(listOf("第一章 开端", "   ", "正文甲"), titleRegex, 4000)
        assertEquals(1, outcome.rejected.size)
        assertEquals("   ", outcome.rejected[0])
        assertEquals(2, outcome.volumes.flatMap { it.paragraphs }.size)
    }

    /** 统计：一趟标题推定三卷，快照卷数 / 推定卷数 / 字数逐项对账。 */
    @Test
    fun statsRecorderCountsAssumedVolumes() {
        val outcome = Split2Kernel.split(
            listOf("第一章 开端", "正文甲", "第二章 发展", "正文乙"),
            titleRegex,
            4000,
        )
        val recorder = Split2Stats2Recorder()
        recorder.record(outcome)
        val snap = recorder.snapshot()
        assertEquals(2, snap.volumeCount)
        assertEquals(2, snap.assumedCuts)
        assertEquals(0, snap.clampedCuts)
        assertEquals(0, snap.overlapTrimmed)
        assertEquals(18, snap.totalChars)
    }

    /** 正常：单段未触阈值，独立成一卷，ASSUMED。 */
    @Test
    fun singleParagraphUnderThresholdOneVolume() {
        val outcome = Split2Kernel.split(listOf("独段"), titleRegex, 4000)
        assertEquals(1, outcome.volumes.size)
        assertEquals(2, outcome.volumes[0].charCount)
        assertEquals(CutBasis2.ASSUMED, outcome.basis)
    }

    /** 边界：累计字数恰好等于阈值，不触发钳制。 */
    @Test
    fun maxCharsEqualToLengthNoClamp() {
        val body = "甲".repeat(7)
        val outcome = Split2Kernel.split(listOf("第一章", body), titleRegex, 10)
        assertEquals(1, outcome.volumes.size)
        assertEquals(CutBasis2.ASSUMED, outcome.basis)
        assertEquals(10, outcome.volumes[0].charCount)
    }

    /** 边界：首段即超长，整段保留不腰斩，整卷标 CLAMPED。 */
    @Test
    fun oversizedSingleParagraphKeptWholeClamped() {
        val body = "甲".repeat(10000)
        val outcome = Split2Kernel.split(listOf("第一章", body), titleRegex, 1000)
        assertEquals(1, outcome.volumes.size)
        assertEquals(10003, outcome.volumes[0].charCount)
        assertEquals(CutBasis2.CLAMPED, outcome.volumes[0].basis)
        assertFalse(outcome.volumes[0].paragraphs.isEmpty())
    }

    /** 边界：连续两个标题段，各自成卷，不产生空卷。 */
    @Test
    fun consecutiveTitlesDoNotCreateEmptyVolume() {
        val outcome = Split2Kernel.split(listOf("第一章", "第二章", "正文"), titleRegex, 4000)
        assertEquals(2, outcome.volumes.size)
        assertEquals(listOf("第一章"), outcome.volumes[0].paragraphs)
        assertEquals(listOf("第二章", "正文"), outcome.volumes[1].paragraphs)
    }

    /** 边界：卷首未命中标题时标题留空，首个标题段开启后续卷。 */
    @Test
    fun leadingNonTitleKeepsEmptyTitle() {
        val outcome = Split2Kernel.split(listOf("正文甲", "第一章 开端", "正文乙"), titleRegex, 4000)
        assertEquals(2, outcome.volumes.size)
        assertEquals("", outcome.volumes[0].title)
        assertEquals("第一章 开端", outcome.volumes[1].title)
    }

    // ── 非法 ───────────────────────────────────────────────────────────────

    /** 非法：正则为 null，整趟判 INVALID，原段落进 rejected。 */
    @Test
    fun nullRegexIsInvalid() {
        val outcome = Split2Kernel.split(listOf("正文"), null, 100)
        assertTrue(outcome.volumes.isEmpty())
        assertEquals(CutBasis2.INVALID, outcome.basis)
        assertEquals(1, outcome.rejected.size)
    }

    /** 非法：空模式正则判 INVALID，不做标题匹配。 */
    @Test
    fun emptyPatternRegexIsInvalid() {
        val outcome = Split2Kernel.split(listOf("正文"), Regex(""), 100)
        assertTrue(outcome.volumes.isEmpty())
        assertEquals(CutBasis2.INVALID, outcome.basis)
    }

    /** 非法：阈值 <=0 判 INVALID；空记录器快照与 Empty 基线一致。 */
    @Test
    fun nonPositiveThresholdInvalidAndEmptySnapshot() {
        val outcome = Split2Kernel.split(listOf("正文"), titleRegex, 0)
        assertTrue(outcome.volumes.isEmpty())
        assertEquals(CutBasis2.INVALID, outcome.basis)
        val recorder = Split2Stats2Recorder()
        assertEquals(Split2Stats2.Empty, recorder.snapshot())
    }

    /** 非法：空输入判 INVALID，回执各表为空，不抛除零越界。 */
    @Test
    fun emptyInputIsInvalid() {
        val outcome = Split2Kernel.split(emptyList(), titleRegex, 4000)
        assertTrue(outcome.volumes.isEmpty())
        assertTrue(outcome.rejected.isEmpty())
        assertEquals(0, outcome.overlapTrimmed)
        assertEquals(CutBasis2.INVALID, outcome.basis)
    }
}

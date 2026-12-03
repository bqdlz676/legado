package io.legado.app.ui.ocr

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * WB324 · OCR 清洗归约器单测：混合清洗、阈值为零、阅读序拼接、留痕对账、幂等、
 * 等值边界、置信度边界值、空列表拒绝、置信度负 / 超一拒绝、阈值负 / 超一拒绝、
 * 序号重复拒绝、全空白空页、全低置信空页、空页计数对账、单块保留 / 丢弃、
 * 拒绝明细定位、空白不计低置信、文本规整。
 *
 * 纯 JVM，不引平台 / 视图类型；断言既断状态类型，也断保留块清单、拼接文本、两类
 * 丢弃计数、留痕原因与拒绝原因码。
 */
class OcrCleanPlannerTest {

    private fun block(order: Int, text: String, confidence: Float): OcrBlock =
        OcrBlock(order = order, text = text, confidence = confidence)

    private fun cleaned(state: OcrCleanState): OcrCleanState.Cleaned =
        state as OcrCleanState.Cleaned

    private fun emptyPage(state: OcrCleanState): OcrCleanState.EmptyPage =
        state as OcrCleanState.EmptyPage

    private fun rejected(state: OcrCleanState): OcrCleanState.Rejected =
        state as OcrCleanState.Rejected

    // ── 主路径 ──

    @Test
    fun `混合块按阈值与空白规则清洗`() {
        val blocks = listOf<OcrBlock>(
            block(1, "山河", 0.9f),
            block(2, "   ", 0.8f),
            block(3, "远阔", 0.4f),
            block(4, "天地", 0.8f),
        )

        val result = cleaned(OcrCleanPlanner.clean(blocks, 0.6f))

        assertEquals(listOf(1, 4), result.blocks.map { it.order })
        assertEquals("山河\n天地", result.joinedText)
        assertEquals(1, result.droppedLowConfidence)
        assertEquals(1, result.droppedBlank)
        assertEquals(4, result.totalCount)
        assertEquals(0.6f, result.threshold)
    }

    @Test
    fun `阈值为零保留全部在范围块`() {
        val blocks = listOf<OcrBlock>(
            block(1, "甲", 0.1f),
            block(2, "乙", 0.5f),
            block(3, "丙", 0.9f),
        )

        val result = cleaned(OcrCleanPlanner.clean(blocks, 0f))

        assertEquals(3, result.blocks.size)
        assertEquals(0, result.droppedLowConfidence)
        assertEquals(0, result.droppedBlank)
        assertTrue(result.traces.isEmpty())
    }

    @Test
    fun `保留块按阅读序号排序拼接不依赖输入序`() {
        val blocks = listOf<OcrBlock>(
            block(3, "丁", 0.9f),
            block(1, "甲", 0.9f),
            block(2, "丙", 0.9f),
        )

        val result = cleaned(OcrCleanPlanner.clean(blocks, 0.5f))

        assertEquals(listOf(1, 2, 3), result.blocks.map { it.order })
        assertEquals("甲\n丙\n丁", result.joinedText)
    }

    @Test
    fun `留痕逐条登记丢弃原因与序号`() {
        val blocks = listOf<OcrBlock>(
            block(1, "有效", 0.9f),
            block(2, "  ", 0.9f),
            block(3, "低置信", 0.3f),
        )

        val result = cleaned(OcrCleanPlanner.clean(blocks, 0.6f))

        assertEquals(2, result.traces.size)
        val blankTrace = result.traces.first { it.reason == OcrDropReason.BLANK_TEXT }
        val lowTrace = result.traces.first { it.reason == OcrDropReason.LOW_CONFIDENCE }
        assertEquals(2, blankTrace.order)
        assertEquals(3, lowTrace.order)
        assertEquals(listOf(2, 3), result.traces.map { it.order })
    }

    @Test
    fun `同输入两次计算幂等逐字段一致`() {
        val blocks = listOf<OcrBlock>(
            block(1, "山", 0.8f),
            block(2, " ", 0.8f),
            block(3, "河", 0.4f),
        )
        val first = cleaned(OcrCleanPlanner.clean(blocks, 0.6f))
        val second = cleaned(OcrCleanPlanner.clean(blocks, 0.6f))

        assertEquals(first.blocks, second.blocks)
        assertEquals(first.joinedText, second.joinedText)
        assertEquals(first.droppedLowConfidence, second.droppedLowConfidence)
        assertEquals(first.droppedBlank, second.droppedBlank)
        assertEquals(first.traces, second.traces)
    }

    @Test
    fun `置信度恰等于阈值按不低于口径保留`() {
        val blocks = listOf<OcrBlock>(
            block(1, "压线", 0.6f),
            block(2, "压线之上", 0.61f),
        )

        val result = cleaned(OcrCleanPlanner.clean(blocks, 0.6f))

        assertEquals(listOf(1, 2), result.blocks.map { it.order })
        assertEquals(0, result.droppedLowConfidence)
    }

    @Test
    fun `置信度边界零与一通过范围校验`() {
        val blocks = listOf<OcrBlock>(
            block(1, "零置信", 0f),
            block(2, "满置信", 1f),
        )

        val result = cleaned(OcrCleanPlanner.clean(blocks, 0f))

        assertEquals(2, result.blocks.size)
        assertEquals(0, result.droppedBlank)
    }

    // ── 拒绝分支 ──

    @Test
    fun `空块列表拒绝带原因码`() {
        val result = rejected(OcrCleanPlanner.clean(emptyList(), 0.6f))

        assertEquals(OcrCleanRejectReason.EMPTY_BLOCK_LIST, result.reason)
        assertTrue(result.detail.isNotEmpty())
    }

    @Test
    fun `置信度为负拒绝`() {
        val blocks = listOf<OcrBlock>(block(1, "负置信", -0.2f))

        val result = rejected(OcrCleanPlanner.clean(blocks, 0.6f))

        assertEquals(OcrCleanRejectReason.CONFIDENCE_OUT_OF_RANGE, result.reason)
        assertTrue(result.detail.contains("1"))
    }

    @Test
    fun `置信度超一拒绝`() {
        val blocks = listOf<OcrBlock>(block(2, "超界", 1.2f))

        val result = rejected(OcrCleanPlanner.clean(blocks, 0.6f))

        assertEquals(OcrCleanRejectReason.CONFIDENCE_OUT_OF_RANGE, result.reason)
        assertTrue(result.detail.contains("2"))
    }

    @Test
    fun `阈值为负拒绝`() {
        val blocks = listOf<OcrBlock>(block(1, "文本", 0.8f))

        val result = rejected(OcrCleanPlanner.clean(blocks, -0.1f))

        assertEquals(OcrCleanRejectReason.THRESHOLD_NEGATIVE, result.reason)
        assertTrue(result.detail.isNotEmpty())
    }

    @Test
    fun `阈值超一拒绝`() {
        val blocks = listOf<OcrBlock>(block(1, "文本", 0.8f))

        val result = rejected(OcrCleanPlanner.clean(blocks, 1.1f))

        assertEquals(OcrCleanRejectReason.THRESHOLD_ABOVE_MAX, result.reason)
        assertTrue(result.detail.contains("1.1"))
    }

    @Test
    fun `块序号重复拒绝`() {
        val blocks = listOf<OcrBlock>(
            block(5, "甲", 0.9f),
            block(5, "乙", 0.9f),
        )

        val result = rejected(OcrCleanPlanner.clean(blocks, 0.6f))

        assertEquals(OcrCleanRejectReason.DUPLICATE_ORDER_INDEX, result.reason)
        assertTrue(result.detail.contains("5"))
    }

    // ── 空页态 ──

    @Test
    fun `全部空白块落入空页态`() {
        val blocks = listOf<OcrBlock>(
            block(1, "  ", 0.9f),
            block(2, "\t", 0.9f),
            block(3, "", 0.9f),
        )

        val result = emptyPage(OcrCleanPlanner.clean(blocks, 0.6f))

        assertEquals(3, result.totalCount)
        assertEquals(0, result.droppedLowConfidence)
        assertEquals(3, result.droppedBlank)
        assertEquals(3, result.traces.size)
    }

    @Test
    fun `全部低置信块落入空页态`() {
        val blocks = listOf<OcrBlock>(
            block(1, "甲", 0.2f),
            block(2, "乙", 0.3f),
        )

        val result = emptyPage(OcrCleanPlanner.clean(blocks, 0.6f))

        assertEquals(2, result.totalCount)
        assertEquals(2, result.droppedLowConfidence)
        assertEquals(0, result.droppedBlank)
    }

    @Test
    fun `空页计数对账等于低置信加空白`() {
        val blocks = listOf<OcrBlock>(
            block(1, "甲", 0.2f),
            block(2, "  ", 0.9f),
            block(3, "乙", 0.3f),
            block(4, " ", 0.9f),
        )

        val result = emptyPage(OcrCleanPlanner.clean(blocks, 0.6f))

        assertEquals(4, result.totalCount)
        assertEquals(2, result.droppedLowConfidence)
        assertEquals(2, result.droppedBlank)
        assertEquals(result.droppedLowConfidence + result.droppedBlank, result.totalCount)
    }

    // ── 边界与杂项 ──

    @Test
    fun `单块保留`() {
        val result = cleaned(OcrCleanPlanner.clean(listOf<OcrBlock>(block(1, "独块", 0.8f)), 0.5f))

        assertEquals(1, result.blocks.size)
        assertEquals("独块", result.joinedText)
        assertEquals(0, result.droppedBlank)
    }

    @Test
    fun `单块空白丢弃后为空页态`() {
        val result = emptyPage(OcrCleanPlanner.clean(listOf<OcrBlock>(block(1, "  ", 0.8f)), 0.5f))

        assertEquals(1, result.totalCount)
        assertEquals(1, result.droppedBlank)
        assertEquals(OcrDropReason.BLANK_TEXT, result.traces.first().reason)
    }

    @Test
    fun `拒绝明细带实际非法值定位`() {
        val blocks = listOf<OcrBlock>(block(7, "定位", 1.5f))

        val result = rejected(OcrCleanPlanner.clean(blocks, 0.6f))

        assertTrue(result.detail.contains("7"))
        assertTrue(result.detail.contains("1.5"))
    }

    @Test
    fun `空白块不计入低置信丢弃`() {
        val blocks = listOf<OcrBlock>(
            block(1, " ", 0.1f),
            block(2, "有效", 0.9f),
        )

        val result = cleaned(OcrCleanPlanner.clean(blocks, 0.6f))

        assertEquals(1, result.droppedBlank)
        assertEquals(0, result.droppedLowConfidence)
        assertEquals(1, result.blocks.size)
    }

    @Test
    fun `保留块文本做规整拼接`() {
        val blocks = listOf<OcrBlock>(
            block(1, "  前导后随 ", 0.9f),
            block(2, "换行行", 0.9f),
        )

        val result = cleaned(OcrCleanPlanner.clean(blocks, 0.5f))

        assertEquals("前导后随\n换行行", result.joinedText)
        assertEquals("前导后随", result.blocks.first().text)
    }

    @Test
    fun `不同插入序确定序一致`() {
        val orderA = listOf<OcrBlock>(block(2, "乙", 0.9f), block(1, "甲", 0.9f))
        val orderB = listOf<OcrBlock>(block(1, "甲", 0.9f), block(2, "乙", 0.9f))

        val a = cleaned(OcrCleanPlanner.clean(orderA, 0.5f))
        val b = cleaned(OcrCleanPlanner.clean(orderB, 0.5f))

        assertEquals(a.blocks, b.blocks)
        assertEquals(a.joinedText, b.joinedText)
        assertFalse(a.blocks.isEmpty())
    }
}

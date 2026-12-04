package io.legado.app.core.compute

import io.legado.app.core.compute.PlateBlockMeter.BlockHint
import io.legado.app.core.compute.PlateBlockMeter.BlockKind
import io.legado.app.core.compute.PlateBlockMeter.EstimateReason
import io.legado.app.core.compute.PlateBlockMeter.MeterFrame
import io.legado.app.core.compute.PlateBlockMeter.MeterStrategy
import io.legado.app.core.compute.PlateBlockMeter.PlateBlockReading
import io.legado.app.core.compute.PlateBlockMeter.PlateResourceEntry
import io.legado.app.core.compute.PlateBlockMeter.TextLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [PlateBlockMeter] 图版块识别与块高量算单测（纯 JVM）。
 *
 * 基线口径：一格 = 一字身；版心 40×40 格、字身 18px 为默认，边界用例逐项覆盖。每条用例
 * 注释标注改坏哪条生产规则会让它红。本件只出识别与格高：摆放档位 / 跨页接缝归
 * [PlateTextFlowArbiter]，图注归属归 `core/caption/FigureCaptionResolver`，测试不触碰其口径。
 */
class PlateBlockMeterTest {

    // ─────────────────────────── 便捷构造 ───────────────────────────

    private fun frame(
        availW: Float = 40f,
        availH: Float = 40f,
        bodyPx: Float = 18f,
        direction: FlowDirection = FlowDirection.HORIZONTAL,
    ) = MeterFrame(
        direction = direction,
        availableWidthCells = availW,
        availableStackCells = availH,
        bodySizePx = bodyPx,
    )

    private fun strategy(allowSep: Boolean = true) = MeterStrategy(
        allowCaptionSeparation = allowSep,
    )

    private fun resource(
        id: String = "p1",
        w: Int? = 800,
        h: Int? = 600,
        dpi: Int? = 96,
        crop: Boolean = true,
        caption: String? = null,
        hint: BlockHint = BlockHint.UNKNOWN,
        marker: String? = null,
    ) = PlateResourceEntry(
        plateId = id,
        pixelWidth = w,
        pixelHeight = h,
        dpi = dpi,
        canCrop = crop,
        captionText = caption,
        hint = hint,
        marker = marker,
    )

    private fun segment(
        offset: Int = 0,
        text: String = "【图版一】",
        kind: ParagraphSegmenter.SegmentKind = ParagraphSegmenter.SegmentKind.PLATE_PLACEHOLDER,
        marker: String? = text,
    ) = ParagraphSegmenter.ParagraphSegment(
        offset = offset,
        endOffset = offset + text.length,
        kind = kind,
        indentLevel = 0,
        breakableAcrossPages = false,
        preserveLeadingWhitespace = false,
        leadingWhitespace = "",
        text = text,
        hardWrapped = false,
        marker = marker,
    )

    private fun measureOne(
        seg: ParagraphSegmenter.ParagraphSegment,
        res: PlateResourceEntry?,
        fr: MeterFrame = frame(),
        st: MeterStrategy = strategy(),
    ): PlateBlockReading {
        val resources = listOfNotNull(res)
        val out = PlateBlockMeter.measure(listOf(seg), resources, fr, st)
        assertEquals("候选块须出一条结论", 1, out.size)
        return out[0]
    }

    // ─────────────────────────── 五类识别 ───────────────────────────

    /** 有效位图、比例正常、两维超内联限 → 真图版；改小尺寸档会落图标 / 印章档而红。 */
    @Test
    fun `真图版按原始比例折算格高`() {
        val reading = measureOne(segment(), resource())
        assertEquals(BlockKind.REAL_PLATE, reading.kind)
        assertFalse(reading.estimated)
        assertEquals(EstimateReason.NONE, reading.estimateReason)
        // 800×600 @18px 身 → 44.44×33.33 格，收进 40 格宽按 0.9 等比 → 40×30。
        assertEquals(40f, reading.measuredWidthCells, 0.01f)
        assertEquals(30f, reading.measuredHeightCells, 0.01f)
        assertEquals(30f, reading.occupancyCells, 0.01f)
    }

    /** 两维均在内联限内 → 内联小图标；尺寸档放宽到印章限以上会落真图版而红。 */
    @Test
    fun `内联小图标两维皆小判 INLINE_ICON`() {
        val reading = measureOne(segment(), resource(w = 36, h = 36))
        assertEquals(BlockKind.INLINE_ICON, reading.kind)
        assertEquals(2f, reading.measuredHeightCells, 0.01f)
        assertFalse(reading.estimated)
    }

    /** 近方形且边长不超印章限 → 印章；比例拉长成横条会落真图版而红。 */
    @Test
    fun `近方形小块判印章`() {
        val reading = measureOne(segment(), resource(w = 27, h = 27))
        assertEquals(BlockKind.SEAL, reading.kind)
        assertEquals(1.5f, reading.measuredHeightCells, 0.01f)
    }

    /** 无资源但段内有可排文字 → 题跋文字块，按正文行距折行量高。 */
    @Test
    fun `无资源有文字判题跋文字块`() {
        val seg = segment(text = "题跋：元丰五年寒食观画题记", marker = null)
        val reading = measureOne(seg, null)
        assertEquals(BlockKind.COLOPHON_TEXT, reading.kind)
        assertFalse(reading.estimated)
        // 14 字在 40 格宽内折 1 行，行高 ×1.8。
        assertEquals(1.8f, reading.measuredHeightCells, 0.01f)
    }

    /** 无资源且块内只剩占位标记 → 伪图版标记丢弃，零占位。 */
    @Test
    fun `无资源无文字伪标记丢弃不占位`() {
        val reading = measureOne(segment(text = "【图版】"), null)
        assertEquals(BlockKind.DISCARDED_MARKER, reading.kind)
        assertEquals(0f, reading.measuredHeightCells, 0.01f)
        assertEquals(0f, reading.occupancyCells, 0.01f)
        assertTrue(reading.estimated)
        assertEquals(EstimateReason.ID_MISSING, reading.estimateReason)
    }

    // ─────────────────────────── 兜底分支 ───────────────────────────

    /** DPI 缺失：不阻断量算，标 DPI_MISSING 保守估值。 */
    @Test
    fun `DPI 缺失标保守估值`() {
        val reading = measureOne(segment(), resource(dpi = null))
        assertTrue(reading.estimated)
        assertEquals(EstimateReason.DPI_MISSING, reading.estimateReason)
        assertEquals(30f, reading.measuredHeightCells, 0.01f)
    }

    /** 原始尺寸为 0：走兜底版 8×6 格，标 SIZE_MISSING。 */
    @Test
    fun `原始尺寸为零走兜底版高`() {
        val reading = measureOne(segment(), resource(w = 0, h = 0))
        assertTrue(reading.estimated)
        assertEquals(EstimateReason.SIZE_MISSING, reading.estimateReason)
        assertEquals(8f, reading.measuredWidthCells, 0.01f)
        assertEquals(6f, reading.measuredHeightCells, 0.01f)
    }

    /** 极端宽高比（>16:1）：夹回 16:1 可读带，标 EXTREME_RATIO。 */
    @Test
    fun `极端宽高比夹回比例带`() {
        val reading = measureOne(segment(), resource(w = 1600, h = 50))
        assertTrue(reading.estimated)
        assertEquals(EstimateReason.EXTREME_RATIO, reading.estimateReason)
        val ratio = reading.measuredWidthCells / reading.measuredHeightCells
        assertTrue("折算后比例 $ratio 不应超过 16:1", ratio <= 16.01f)
        assertTrue(reading.measuredHeightCells > 0f)
    }

    /** 图版 id 缺失：资源挂上但标识为空，结论照量并标 ID_MISSING 留痕。 */
    @Test
    fun `图版 id 缺失降级留痕`() {
        val reading = measureOne(segment(), resource(id = ""))
        assertTrue(reading.estimated)
        assertEquals(EstimateReason.ID_MISSING, reading.estimateReason)
        assertEquals("", reading.plateId)
    }

    // ─────────────────────────── 图注两规则 ───────────────────────────

    /** 规则一：图版 + 气口 + 图注行高不超单块上限，图注并入块带高。 */
    @Test
    fun `图注并入同块带高`() {
        val reading = measureOne(segment(), resource(caption = "图一 城濮之战阵势图"))
        assertNotNull(reading.caption)
        assertTrue(reading.caption!!.includedInBlock)
        assertFalse(reading.caption!!.deferred)
        // 图版 30 + 气口 0.5 + 图注 1 行 = 31.5，未超单块上限 34。
        assertEquals(31.5f, reading.measuredHeightCells, 0.01f)
    }

    /** 规则二：图注超高且允许分离，图注顺延不占本块高，块高只留图版。 */
    @Test
    fun `图注超高分离顺延`() {
        val longCaption = "图注".repeat(100)
        val reading = measureOne(segment(), resource(caption = longCaption))
        assertNotNull(reading.caption)
        assertFalse(reading.caption!!.includedInBlock)
        assertTrue(reading.caption!!.deferred)
        assertEquals(30f, reading.measuredHeightCells, 0.01f)
    }

    /** 策略禁分离：超高图注仍并入块带，不标顺延。 */
    @Test
    fun `禁分离策略下图注并入带留痕`() {
        val longCaption = "图注".repeat(100)
        val reading = measureOne(
            segment(),
            resource(caption = longCaption),
            st = strategy(allowSep = false),
        )
        assertNotNull(reading.caption)
        assertTrue(reading.caption!!.includedInBlock)
        assertFalse(reading.caption!!.deferred)
        assertTrue(reading.measuredHeightCells > 30f)
    }

    // ─────────────────────────── 确定性与边界 ───────────────────────────

    /** 同一输入两次量算逐项相等：纯函数确定性。 */
    @Test
    fun `同输入两次量算逐项相等`() {
        val seg = segment()
        val res = resource(caption = "图一")
        val first = PlateBlockMeter.measure(listOf(seg), listOf(res), frame())
        val second = PlateBlockMeter.measure(listOf(seg), listOf(res), frame())
        assertEquals(first, second)
    }

    /** 退化纯文本行入口：切段缺位时按 TextLine 清单出结论。 */
    @Test
    fun `退化纯文本行入口出图版结论`() {
        val line = TextLine(index = 0, text = "【图版二】", hasImage = true, marker = "【图版二】")
        val out = PlateBlockMeter.measureLines(listOf(line), listOf(resource(id = "p2")), frame())
        assertEquals(1, out.size)
        assertEquals(BlockKind.REAL_PLATE, out[0].kind)
        assertEquals(0, out[0].segmentOffset)
    }

    /** 全局边界：所有结论宽高非负、非 NaN，丢弃块高为 0。 */
    @Test
    fun `不返回负高或 NaN`() {
        val segs = listOf(
            segment(text = "【图版一】"),
            segment(offset = 10, text = "【图版】"),
            segment(offset = 20, text = "题跋：观画题记", marker = null),
        )
        val resources = listOf(resource(id = "p1"), resource(id = "p2", w = 0, h = 0))
        val out = PlateBlockMeter.measure(segs, resources, frame())
        assertTrue(out.isNotEmpty())
        for (reading in out) {
            assertFalse(reading.measuredHeightCells.isNaN())
            assertFalse(reading.measuredWidthCells.isNaN())
            assertTrue(reading.measuredHeightCells >= 0f)
            assertTrue(reading.measuredWidthCells >= 0f)
            assertTrue(reading.occupancyCells >= 0f)
        }
    }

    /** 空候选清单返回空结论，不造占位块。 */
    @Test
    fun `无候选返回空清单`() {
        val out = PlateBlockMeter.measure(emptyList(), listOf(resource()), frame())
        assertTrue(out.isEmpty())
    }
}

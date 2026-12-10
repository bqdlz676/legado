package io.legado.app.core.compute

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [PlateTextFlowArbiter] 图版块与正文混排裁决单测（纯 JVM）。
 *
 * 基线口径：一格 = 一字身；版心 40×30、当前页满余量为默认，边界用例逐项覆盖。每条用例
 * 注释标注改坏哪条生产规则会让它红。本件只判摆放与断开：整章分页切点归
 * [HorizontalPaginationBudget] / [VerticalPaginationBudget]，图注归属识别归
 * `core/caption/FigureCaptionResolver`，测试不触碰其口径。
 */
class PlateTextFlowArbiterTest {

    // ─────────────────────────── 便捷构造 ───────────────────────────

    private fun context(
        contentW: Float = 40f,
        contentH: Float = 30f,
        remainW: Float = 40f,
        remainH: Float = 30f,
        preceding: Int = 0,
        policy: CrossPagePolicy = CrossPagePolicy.WHOLE_ONLY,
        anchor: PageAnchor = PageAnchor.FLOW,
        baseline: AlignBaseline = AlignBaseline.MIDDLE,
        gap: Float = PlateTextFlowArbiter.INTER_PLATE_GAP_CELLS,
    ) = FlowContext(
        contentWidthCells = contentW,
        contentHeightCells = contentH,
        remainingWidthCells = remainW,
        remainingHeightCells = remainH,
        precedingPlateNo = preceding,
        interPlateGapCells = gap,
        policy = policy,
        anchor = anchor,
        baseline = baseline,
    )

    private fun spec(
        id: String = "p1",
        w: Float = 8f,
        h: Float = 4f,
        ratio: Float? = null,
        crop: Boolean = true,
        start: Int = 0,
        end: Int = 3,
        dir: FlowDirection = FlowDirection.HORIZONTAL,
        caption: CaptionSpec? = null,
    ) = PlateSpec(
        plateId = id,
        origWidthCells = w,
        origHeightCells = h,
        targetRatio = ratio,
        canCrop = crop,
        bodyLineStart = start,
        bodyLineEnd = end,
        direction = dir,
        caption = caption,
    )

    private fun caption(text: String = "图一", width: Float = 6f, lineH: Float = 1f) =
        CaptionSpec(text = text, requiredSamePage = true, widthCells = width, lineHeightCells = lineH)

    /** 取行内嵌入态；非该态会在类型断言处先红。 */
    private fun inlineOf(v: PlateFlowVerdict) = v as PlateFlowVerdict.InlineEmbed

    /** 取段落独占态；非该态会在类型断言处先红。 */
    private fun standaloneOf(v: PlateFlowVerdict) = v as PlateFlowVerdict.ParagraphStandalone

    /** 取页首尾独占态；非该态会在类型断言处先红。 */
    private fun pageStandaloneOf(v: PlateFlowVerdict) = v as PlateFlowVerdict.PageStandalone

    /** 取强制换页态；非该态会在类型断言处先红。 */
    private fun breakOf(v: PlateFlowVerdict) = v as PlateFlowVerdict.ForceBreak

    /** 取分离降级态；非该态会在类型断言处先红。 */
    private fun degradedOf(v: PlateFlowVerdict) = v as PlateFlowVerdict.CaptionSeparatedDegraded

    /** 取兜底态；非该态会在类型断言处先红。 */
    private fun fallbackOf(v: PlateFlowVerdict) = v as PlateFlowVerdict.UnplaceableFallback

    // ─────────────────────────── 六态结论各 ≥1 ───────────────────────────

    /** 横排小图占高在行内限内：判行内嵌入，编号 1，气口取正文清退常量。 */
    @Test
    fun `inline embed horizontal small plate`() {
        val verdict = PlateTextFlowArbiter.arbitrate(spec(w = 6f, h = 2f), context())
        val placed = inlineOf(verdict)
        assertEquals(1, placed.plate.plateNo)
        assertEquals(6f, placed.plate.rect.widthCells, 1e-6f)
        assertEquals(2f, placed.plate.rect.heightCells, 1e-6f)
        assertEquals(PlateTextFlowArbiter.PLATE_BODY_CLEARANCE_CELLS, placed.plate.clearanceCells, 1e-6f)
        assertEquals(AlignBaseline.MIDDLE, placed.plate.align)
        assertNull(placed.seam)
    }

    /** 横排高图超出行内带限：判段落独占，正文只在图上下流过。 */
    @Test
    fun `paragraph standalone horizontal tall plate`() {
        val verdict = PlateTextFlowArbiter.arbitrate(spec(w = 10f, h = 6f), context())
        val placed = standaloneOf(verdict)
        assertEquals(1, placed.plate.plateNo)
        assertEquals(10f, placed.plate.rect.widthCells, 1e-6f)
        assertEquals(6f, placed.plate.rect.heightCells, 1e-6f)
        // 横排水平居中；中对齐纵向居中于 30 格版心。
        assertEquals((40f - 10f) / 2f, placed.plate.rect.xCells, 1e-6f)
        assertEquals((30f - 6f) / 2f, placed.plate.rect.yCells, 1e-6f)
    }

    /** 竖排页首段：判页首独占，矩形落列带起点、顶对齐贴带顶。 */
    @Test
    fun `page standalone vertical page top anchor`() {
        val verdict = PlateTextFlowArbiter.arbitrate(
            spec(w = 6f, h = 8f, dir = FlowDirection.VERTICAL),
            context(anchor = PageAnchor.PAGE_TOP, baseline = AlignBaseline.TOP),
        )
        val placed = pageStandaloneOf(verdict)
        assertEquals(PageAnchor.PAGE_TOP, placed.anchor)
        assertEquals(0f, placed.plate.rect.xCells, 1e-6f)
        assertEquals(0f, placed.plate.rect.yCells, 1e-6f)
        assertEquals(8f, placed.plate.rect.heightCells, 1e-6f)
    }

    /** 当前页余量放不下整块、整页可容：整体换页，结论只给换页依据与下一页版心带。 */
    @Test
    fun `force break whole only when current page short`() {
        val verdict = PlateTextFlowArbiter.arbitrate(
            spec(w = 8f, h = 6f),
            context(remainH = 3f),
        )
        val broken = breakOf(verdict)
        assertEquals(BreakReason.NO_ROOM_CURRENT_PAGE, broken.reason)
        assertEquals(40f, broken.nextPageBand.widthCells, 1e-6f)
        assertEquals(30f, broken.nextPageBand.heightCells, 1e-6f)
        assertEquals(1, broken.plate.plateNo)
        // 换页图版落整页版心，横向居中。
        assertEquals((40f - 8f) / 2f, broken.plate.rect.xCells, 1e-6f)
    }

    /** 图版可单独落整页、图注无法同页：分离降级，图版先落、图注顺延并保留同号。 */
    @Test
    fun `caption separated degraded when together overflows fresh page`() {
        // 版心高 10：图版 7 格 + 气口 0.5 + 图注 3 格 = 10.5 超整页；图版单独 7 ≤ 10 可落。
        val verdict = PlateTextFlowArbiter.arbitrate(
            spec(w = 8f, h = 7f, caption = caption(width = 6f, lineH = 3f)),
            context(contentH = 10f, remainH = 2f),
        )
        val degraded = degradedOf(verdict)
        assertEquals(1, degraded.plate.plateNo)
        assertTrue(degraded.deferredCaption.deferred)
        assertFalse(degraded.deferredCaption.samePage)
        assertNull(degraded.deferredCaption.rect)
        assertEquals(degraded.plate.plateNo, degraded.deferredCaption.plateNo)
        assertEquals("图一", degraded.deferredCaption.text)
    }

    /** 不可裁切图版原始尺寸超整页：兜底 NON_CROPPABLE_OVERFLOW，不靠缩图硬塞。 */
    @Test
    fun `fallback non croppable overflow width`() {
        val verdict = PlateTextFlowArbiter.arbitrate(
            spec(w = 60f, h = 4f, crop = false),
            context(),
        )
        val fallback = fallbackOf(verdict)
        assertEquals(FallbackReason.NON_CROPPABLE_OVERFLOW, fallback.reason)
        assertTrue(fallback.detail.isNotBlank())
    }

    // ─────────────────────────── 竖排 / 横排各 ≥2 ───────────────────────────

    /** 横排第二例：带图注同页安置，图注矩形落图版下方、水平居中，气口 0.5 格。 */
    @Test
    fun `horizontal plate with same page caption`() {
        val verdict = PlateTextFlowArbiter.arbitrate(
            spec(w = 10f, h = 6f, caption = caption(width = 6f)),
            context(),
        )
        val placed = standaloneOf(verdict)
        val caption = requireNotNull(placed.caption) { "图注不应为空" }
        assertTrue(caption.samePage)
        assertFalse(caption.deferred)
        assertEquals(PlateTextFlowArbiter.CAPTION_PLATE_GAP_CELLS, caption.gapCells, 1e-6f)
        // 图注顶边 = 图版底边 + 气口。
        val captionRect = requireNotNull(caption.rect) { "图注矩形不应为空" }
        assertEquals(
            placed.plate.rect.yCells + placed.plate.rect.heightCells +
                PlateTextFlowArbiter.CAPTION_PLATE_GAP_CELLS,
            captionRect.yCells,
            1e-6f,
        )
    }

    /** 横排第三例：图注随整块带到下一页同页安置。 */
    @Test
    fun `force break carries caption together`() {
        val verdict = PlateTextFlowArbiter.arbitrate(
            spec(w = 8f, h = 6f, caption = caption()),
            context(remainH = 3f),
        )
        val broken = breakOf(verdict)
        val caption = requireNotNull(broken.caption) { "图注不应为空" }
        assertTrue(caption.samePage)
        assertEquals(broken.plate.plateNo, caption.plateNo)
    }

    /** 竖排第二例：小图骑进竖排行内流，矩形落列带起点。 */
    @Test
    fun `vertical inline embed small plate`() {
        val verdict = PlateTextFlowArbiter.arbitrate(
            spec(w = 4f, h = 2f, dir = FlowDirection.VERTICAL),
            context(),
        )
        val placed = inlineOf(verdict)
        assertEquals(0f, placed.plate.rect.xCells, 1e-6f)
        assertEquals(2f, placed.plate.rect.heightCells, 1e-6f)
    }

    // ─────────────────────────── 跨页分割接缝 ≥2 ───────────────────────────

    /** 横排跨页分割：按高切上下两段，各段不低于最小片段，共用图号，图注随末段。 */
    @Test
    fun `split across pages horizontal height seam`() {
        val verdict = PlateTextFlowArbiter.arbitrate(
            spec(w = 8f, h = 20f),
            context(remainH = 8f, policy = CrossPagePolicy.SPLIT_ALLOWED),
        )
        val placed = standaloneOf(verdict)
        val seam = requireNotNull(placed.seam) { "跨页接缝不应为空" }
        assertEquals(SeamAxis.HEIGHT_SEAM, seam.axis)
        assertEquals(8f, seam.upper.rect.heightCells, 1e-6f)
        assertEquals(12f, seam.lower.rect.heightCells, 1e-6f)
        assertEquals(1, seam.sharedPlateNo)
        assertTrue(seam.captionOnLower)
        assertFalse(seam.upper.continues)
        assertTrue(seam.lower.continues)
    }

    /** 竖排跨页分割：按宽切左右两段，右段落当前列带，左段续下一纵列。 */
    @Test
    fun `split across pages vertical width seam`() {
        val verdict = PlateTextFlowArbiter.arbitrate(
            spec(w = 20f, h = 8f, dir = FlowDirection.VERTICAL),
            context(remainW = 8f, policy = CrossPagePolicy.SPLIT_ALLOWED),
        )
        val placed = standaloneOf(verdict)
        val seam = requireNotNull(placed.seam) { "跨页接缝不应为空" }
        assertEquals(SeamAxis.WIDTH_SEAM, seam.axis)
        assertEquals(8f, seam.upper.rect.widthCells, 1e-6f)
        assertEquals(12f, seam.lower.rect.widthCells, 1e-6f)
        // 竖排右起：上段贴当前列带右边；下段落新版心右侧。
        assertEquals(0f, seam.upper.rect.xCells, 1e-6f)
        assertEquals(40f - 12f, seam.lower.rect.xCells, 1e-6f)
    }

    /** 分割片段低于最小尺寸：不切薄片，退回整体换页（SPLIT_DISALLOWED 口径）。 */
    @Test
    fun `split defers whole when upper segment below minimum`() {
        val verdict = PlateTextFlowArbiter.arbitrate(
            spec(w = 8f, h = 20f),
            context(remainH = 1f, policy = CrossPagePolicy.SPLIT_ALLOWED),
        )
        val broken = breakOf(verdict)
        assertEquals(BreakReason.SPLIT_DISALLOWED, broken.reason)
        assertNull(broken.caption)
    }

    // ─────────────────────────── 连续多图编号与气口 ≥2 ───────────────────────────

    /** 连续两图编号顺延：前序 0 → 第 1 图，前序 1 → 第 2 图，不重号。 */
    @Test
    fun `consecutive plates numbering continues`() {
        val first = PlateTextFlowArbiter.arbitrate(spec(id = "p1", w = 6f, h = 2f), context(preceding = 0))
        val second = PlateTextFlowArbiter.arbitrate(spec(id = "p2", w = 6f, h = 2f), context(preceding = 1))
        assertEquals(1, inlineOf(first).plate.plateNo)
        assertEquals(2, inlineOf(second).plate.plateNo)
    }

    /** 连续多图气口只计一次：图版-正文清退 0.5 格，图版间气口由上下文单列 2 格，
     *  落位气口不取两者之和（不叠加）。 */
    @Test
    fun `inter plate gap does not stack with body clearance`() {
        val ctx = context(gap = 2f)
        val verdict = PlateTextFlowArbiter.arbitrate(spec(w = 6f, h = 2f), ctx)
        val placed = inlineOf(verdict)
        assertEquals(PlateTextFlowArbiter.PLATE_BODY_CLEARANCE_CELLS, placed.plate.clearanceCells, 1e-6f)
        assertEquals(2f, ctx.interPlateGapCells, 1e-6f)
        // 若两气口叠加，落位气口会变成 0.5 + 2 = 2.5；锁定落位气口仍只取正文清退值。
        assertFalse(
            kotlin.math.abs(placed.plate.clearanceCells -
                (PlateTextFlowArbiter.PLATE_BODY_CLEARANCE_CELLS + ctx.interPlateGapCells)) < 1e-6f,
        )
    }

    // ─────────────────────────── 兜底闸口与确定性 ───────────────────────────

    /** 版心宽非正：INVALID_FRAME，不猜默认版心。 */
    @Test
    fun `fallback invalid frame zero width`() {
        val verdict = PlateTextFlowArbiter.arbitrate(spec(), context(contentW = 0f))
        assertEquals(FallbackReason.INVALID_FRAME, fallbackOf(verdict).reason)
    }

    /** 图版原始宽非正：PLATE_SIZE_NON_POSITIVE。 */
    @Test
    fun `fallback non positive plate size`() {
        val verdict = PlateTextFlowArbiter.arbitrate(spec(w = 0f, h = 4f), context())
        assertEquals(FallbackReason.PLATE_SIZE_NON_POSITIVE, fallbackOf(verdict).reason)
    }

    /** 行区间首行为负：LINE_RANGE_INVALID。 */
    @Test
    fun `fallback invalid line range`() {
        val verdict = PlateTextFlowArbiter.arbitrate(spec(start = -1, end = 3), context())
        assertEquals(FallbackReason.LINE_RANGE_INVALID, fallbackOf(verdict).reason)
    }

    /** 图注宽非正：CAPTION_SIZE_INVALID。 */
    @Test
    fun `fallback caption size invalid`() {
        val verdict = PlateTextFlowArbiter.arbitrate(
            spec(caption = caption(width = 0f)),
            context(),
        )
        assertEquals(FallbackReason.CAPTION_SIZE_INVALID, fallbackOf(verdict).reason)
    }

    /** 缩到可读下限仍超页：BELOW_MIN_SCALE，不继续压小。 */
    @Test
    fun `fallback below min scale ratio`() {
        val verdict = PlateTextFlowArbiter.arbitrate(spec(w = 200f, h = 10f), context())
        assertEquals(FallbackReason.BELOW_MIN_SCALE, fallbackOf(verdict).reason)
    }

    /** 同一输入两次裁决逐项相等：纯函数确定性，不读时钟 / 随机。 */
    @Test
    fun `same input yields identical verdict`() {
        val inputSpec = spec(w = 10f, h = 6f, caption = caption())
        val first = PlateTextFlowArbiter.arbitrate(inputSpec, context())
        val second = PlateTextFlowArbiter.arbitrate(inputSpec, context())
        assertEquals(first, second)
    }

    /** 空白图注按无图注层处理：不阻断裁决，图注槽为 `null`。 */
    @Test
    fun `blank caption treated as absent layer`() {
        val blank = CaptionSpec(text = "   ", requiredSamePage = true, widthCells = 6f)
        val verdict = PlateTextFlowArbiter.arbitrate(spec(caption = blank), context())
        val placed = standaloneOf(verdict)
        assertNull(placed.caption)
    }

    /** 底对齐基准：图版底边贴落位带底边，纵向坐标 = 带高 − 图高。 */
    @Test
    fun `bottom baseline aligns to band bottom`() {
        val verdict = PlateTextFlowArbiter.arbitrate(
            spec(w = 8f, h = 6f),
            context(baseline = AlignBaseline.BOTTOM),
        )
        val placed = standaloneOf(verdict)
        assertEquals(30f - 6f, placed.plate.rect.yCells, 1e-6f)
        assertEquals(AlignBaseline.BOTTOM, placed.plate.align)
    }
}

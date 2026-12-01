package io.legado.app.core.render

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 线装折页与锁线装订版式契约单测（纯 JVM，不依赖 Android / Compose 运行时）。
 *
 * 锁定口径：单帖 / 多帖 / 末帖不足成帖的切分边界；折缝位置与书脊折痕宽随脊宽比例折算；
 * 针位帖内均布、针距随帖厚收窄；叠压按右起左行首帖居外；折缝两侧版面区等宽、右叶镜像；
 * 页数 0、奇数每帖页、每帖页数 ≤ 0、针距 ≤ 0、脊宽 ≤ 0、非有限输入落显式拒绝分支；
 * 帖数超上限走 Adjusted 重切；同输入两次求解确定。
 */
class StitchBindingLayoutTest {

    private fun layout(
        pageCount: Int,
        pagesPerQuire: Int,
        spineWidthCells: Double = 1.2,
        stitchSpacingCells: Double = StitchBindingLayout.DEFAULT_STITCH_SPACING_CELLS,
        pageWidthCells: Double = StitchBindingLayout.DEFAULT_PAGE_WIDTH_CELLS,
    ) = StitchBindingLayout.layout(
        pageCount = pageCount,
        pagesPerQuire = pagesPerQuire,
        spineWidthCells = spineWidthCells,
        stitchSpacingCells = stitchSpacingCells,
        pageWidthCells = pageWidthCells,
    )

    /** 从 Bound 态取帖序列；非 Bound 直接断言失败，避免后续解包空指针掩盖真因。 */
    private fun requireBound(outcome: StitchBindingOutcome):
        StitchBindingOutcome.Bound {
        assertTrue("应装订成功，实得 $outcome", outcome is StitchBindingOutcome.Bound)
        return outcome as StitchBindingOutcome.Bound
    }

    /** 取某帖所锚定的针位；供针位均布与针距收窄逐项核对。 */
    private fun stitchesOf(bound: StitchBindingOutcome.Bound, quireIndex: Int) =
        bound.stitches.filter { it.quireIndex == quireIndex }

    @Test
    fun `single quire split covers all pages`() {
        // 单帖：8 页全归首帖，页序 0..7 连续无缺。
        val bound = requireBound(layout(pageCount = 8, pagesPerQuire = 8))
        assertEquals("单帖切分帖数", 1, bound.quires.size)
        val quire = bound.quires.first()
        assertEquals("首帖首页页序", 0, quire.firstPage)
        assertEquals("首帖末页页序", 7, quire.lastPage)
        assertEquals("首帖页数", 8, quire.pageCount)
    }

    @Test
    fun `multi quire split keeps contiguous ranges`() {
        // 多帖：24 页按每帖 8 页切三帖，帖内页段首尾相接、不重不漏。
        val bound = requireBound(layout(pageCount = 24, pagesPerQuire = 8))
        assertEquals("三帖切分帖数", 3, bound.quires.size)
        assertEquals("第一帖页段", 0 to 7, bound.quires[0].firstPage to bound.quires[0].lastPage)
        assertEquals("第二帖页段", 8 to 15, bound.quires[1].firstPage to bound.quires[1].lastPage)
        assertEquals("第三帖页段", 16 to 23, bound.quires[2].firstPage to bound.quires[2].lastPage)
    }

    @Test
    fun `last short quire still forms a quire`() {
        // 末帖不足：20 页 / 每帖 8 页 → 三帖，末帖 4 页独立成帖，不并入前帖。
        val bound = requireBound(layout(pageCount = 20, pagesPerQuire = 8))
        assertEquals("末帖不足仍成帖：帖数", 3, bound.quires.size)
        val last = bound.quires.last()
        assertEquals("末帖首页页序", 16, last.firstPage)
        assertEquals("末帖末页页序", 19, last.lastPage)
        assertEquals("末帖页数", 4, last.pageCount)
    }

    @Test
    fun `fold seam sits at spine center`() {
        // 折缝位置：折缝中轴落在脊宽中点，帖内折缝数 = 对折纸数（页数向上折半）。
        val bound = requireBound(layout(pageCount = 8, pagesPerQuire = 8, spineWidthCells = 1.2))
        val quire = bound.quires.first()
        val folds = quire.foldPositions
        assertEquals("8 页对折纸数", 4, folds.size)
        folds.forEach { fold ->
            assertEquals("折缝中轴 = 脊宽中点", 0.6, fold.seamX, 1e-9)
            assertTrue("折缝纵向位置在帖厚内",
                fold.alongSpineY >= 0.0 && fold.alongSpineY <= quire.thicknessCells + 1e-9)
        }
    }

    @Test
    fun `spine crease width scales with spine width`() {
        // 书脊折痕宽：按脊宽固定比例折算；脊宽加倍，折痕宽同比例加倍。
        val narrow = requireBound(layout(pageCount = 4, pagesPerQuire = 4, spineWidthCells = 1.0))
        val wide = requireBound(layout(pageCount = 4, pagesPerQuire = 4, spineWidthCells = 2.0))
        val narrowCrease = narrow.quires.first().creaseWidthCells
        val wideCrease = wide.quires.first().creaseWidthCells
        assertEquals("折痕宽 = 脊宽 × 折痕比例",
            1.0 * StitchBindingLayout.CREASE_WIDTH_RATIO, narrowCrease, 1e-9)
        assertEquals("脊宽加倍折痕宽加倍", 2.0 * narrowCrease, wideCrease, 1e-9)
    }

    @Test
    fun `stitches are evenly distributed within quire`() {
        // 针位均布：同一帖内相邻针距相等；首针无上一针，针距记 0。
        val bound = requireBound(layout(pageCount = 24, pagesPerQuire = 24))
        val slots = stitchesOf(bound, 0)
        assertTrue("单帖至少两针", slots.size >= 2)
        assertEquals("首针针距为 0", 0.0, slots.first().spacingCells, 1e-9)
        val gaps = slots.drop(1).map { it.spacingCells }
        val firstGap = gaps.first()
        gaps.forEach { gap ->
            assertEquals("帖内针距均布", firstGap, gap, 1e-9)
        }
    }

    @Test
    fun `stitch spacing shrinks with quire thickness`() {
        // 针距随帖厚：厚帖（24 页）针数不少于薄帖（4 页），平均针距小于薄帖。
        val thin = requireBound(layout(pageCount = 4, pagesPerQuire = 4))
        val thick = requireBound(layout(pageCount = 24, pagesPerQuire = 24))
        val thinSlots = stitchesOf(thin, 0)
        val thickSlots = stitchesOf(thick, 0)
        assertTrue("厚帖针数不少于薄帖", thickSlots.size >= thinSlots.size)
        val thinSpacing = thinSlots.drop(1).map { it.spacingCells }.average()
        val thickSpacing = thickSlots.drop(1).map { it.spacingCells }.average()
        assertTrue("厚帖平均针距小于薄帖：$thickSpacing ≤ $thinSpacing",
            thickSpacing <= thinSpacing + 1e-9)
    }

    @Test
    fun `stack order follows right to left convention`() {
        // 叠压次序：首帖叠在首帖之上（居右最外），后续帖叠在首帖之下，层序逐帖内收。
        val bound = requireBound(layout(pageCount = 24, pagesPerQuire = 8))
        val first = bound.quires[0]
        assertEquals("首帖叠压关系", StackRelation.OVER_FIRST_QUIR, first.relativeToFirst)
        assertEquals("首帖层序 0", 0, first.layerIndex)
        bound.quires.drop(1).forEach { quire ->
            assertEquals("后续帖叠在首帖之下", StackRelation.UNDER_FIRST_QUIR, quire.relativeToFirst)
            assertTrue("层序随帖号递增", quire.layerIndex > first.layerIndex)
        }
    }

    @Test
    fun `fold exposes both side page areas`() {
        // 折缝两侧版面区：左右叶等宽，右叶镜像、左叶不镜像；右叶在折缝另一侧。
        val bound = requireBound(layout(pageCount = 8, pagesPerQuire = 8, spineWidthCells = 1.2))
        val fold = bound.quires.first().foldPositions.first()
        assertEquals("左叶侧别", PageSide.LEFT, fold.leftArea.side)
        assertEquals("右叶侧别", PageSide.RIGHT, fold.rightArea.side)
        assertEquals("两侧叶宽相等", fold.leftArea.widthCells, fold.rightArea.widthCells, 1e-9)
        assertEquals("左叶不镜像", false, fold.leftArea.mirrored)
        assertEquals("右叶镜像覆盖", true, fold.rightArea.mirrored)
        assertTrue("右叶在折缝左侧、左叶在折缝右侧",
            fold.rightArea.xCells < fold.seamX && fold.seamX < fold.leftArea.xCells)
    }

    @Test
    fun `zero pages rejected as insufficient data`() {
        // 页数 0：无版面可折帖，落 InsufficientData，不产出空帖兜底。
        val outcome = layout(pageCount = 0, pagesPerQuire = 8)
        assertTrue("页数 0 落 InsufficientData，实得 $outcome",
            outcome is StitchBindingOutcome.InsufficientData)
        assertTrue("拒绝理由非空", (outcome as StitchBindingOutcome.InsufficientData).reason.isNotEmpty())
    }

    @Test
    fun `odd pages per quire rejected`() {
        // 每帖奇数页：线装一张纸对折两页，奇数无法成帖，落 Unsupported。
        val outcome = layout(pageCount = 14, pagesPerQuire = 7)
        assertTrue("奇数每帖页落 Unsupported，实得 $outcome",
            outcome is StitchBindingOutcome.Unsupported)
    }

    @Test
    fun `quire count over limit falls back to adjusted split`() {
        // 帖数超上限：100 页 / 每帖 2 页 = 50 帖 > 上限，走 Adjusted，调整后帖数压回上限内。
        val outcome = layout(pageCount = 100, pagesPerQuire = 2)
        assertTrue("超上限落 Adjusted，实得 $outcome",
            outcome is StitchBindingOutcome.Adjusted)
        val adjusted = outcome as StitchBindingOutcome.Adjusted
        assertTrue("调整前帖数超上限", adjusted.quires.size > StitchBindingLayout.MAX_QUIRES)
        assertTrue("调整后帖数在上限内",
            adjusted.quiresAfter.size <= StitchBindingLayout.MAX_QUIRES)
        assertTrue("调整理由写明上限", adjusted.reason.contains("上限"))
    }

    @Test
    fun `layout is deterministic across repeated calls`() {
        // 确定性：同输入两次求解，帖序列与针位序列逐项相等，无时钟 / 顺序抖动。
        val first = layout(pageCount = 20, pagesPerQuire = 8)
        val second = layout(pageCount = 20, pagesPerQuire = 8)
        assertEquals("两次求解结果一致", first, second)
    }

    @Test
    fun `non positive pages per quire rejected`() {
        // 每帖页数 ≤ 0：无切分粒度，落 Unsupported。
        val outcome = layout(pageCount = 8, pagesPerQuire = 0)
        assertTrue("每帖页数 0 落 Unsupported，实得 $outcome",
            outcome is StitchBindingOutcome.Unsupported)
    }

    @Test
    fun `non positive stitch spacing rejected`() {
        // 针距 ≤ 0：针位沿脊无合法间距，落 Unsupported。
        val outcome = layout(pageCount = 8, pagesPerQuire = 8, stitchSpacingCells = 0.0)
        assertTrue("针距 0 落 Unsupported，实得 $outcome",
            outcome is StitchBindingOutcome.Unsupported)
    }

    @Test
    fun `non positive spine width rejected`() {
        // 书脊宽 ≤ 0：折痕区无横向预算，落 Unsupported。
        val outcome = layout(pageCount = 8, pagesPerQuire = 8, spineWidthCells = 0.0)
        assertTrue("脊宽 0 落 Unsupported，实得 $outcome",
            outcome is StitchBindingOutcome.Unsupported)
    }

    @Test
    fun `non finite spine width rejected as insufficient data`() {
        // 非有限输入：NaN 无法参与几何折算，落 InsufficientData，不按 0 兜底。
        val outcome = layout(pageCount = 8, pagesPerQuire = 8, spineWidthCells = Double.NaN)
        assertTrue("NaN 落 InsufficientData，实得 $outcome",
            outcome is StitchBindingOutcome.InsufficientData)
    }

    @Test
    fun `negative page count rejected`() {
        // 负页数：规格外输入，落 Unsupported，不静默截断为 0。
        val outcome = layout(pageCount = -4, pagesPerQuire = 8)
        assertTrue("负页数落 Unsupported，实得 $outcome",
            outcome is StitchBindingOutcome.Unsupported)
    }
}

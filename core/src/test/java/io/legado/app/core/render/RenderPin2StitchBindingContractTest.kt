package io.legado.app.core.render

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [StitchBindingLayout] 决策表回归 pin 测试（纯 JVM，只用 org.junit，不引 Android / androidx / ui 类型）。
 *
 * 〔定位〕既有 [StitchBindingLayoutTest] 已覆盖单帖 / 多帖 / 末帖不足切分、折缝中轴、折痕比例、
 * 针位均布与收窄、叠压次序、两侧版面区、页数 0 / 奇数每帖页 / 每帖 ≤0 / 针距 ≤0 / 脊宽 ≤0 /
 * NaN 脊宽 / 负页数拒绝、超上限 Adjusted 与幂等；本件只钉既有测试未显式锚定的常量取值、帖厚
 * 公式、非有限针距 / 页宽闸、非正页宽闸、调整后每帖页数偶数口径、薄帖最少针数与默认叶宽。
 * 沿用既有实现，不新增口径；不引入新语义，只钉既有行为（W22）。每条断言注释回源被 pin 行号。
 *
 * 被 pin 源码：
 *  - core/src/main/java/io/legado/app/core/render/StitchBindingLayout.kt
 *
 * 单测只写不跑，留 B 段云端 CI 执行。
 */
class RenderPin2StitchBindingContractTest {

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

    /** 取 Bound 态；类型不符即失败，等价类型断言。 */
    private fun requireBound(outcome: StitchBindingOutcome): StitchBindingOutcome.Bound =
        outcome as StitchBindingOutcome.Bound

    /** 取 Adjusted 态；类型不符即失败。 */
    private fun requireAdjusted(outcome: StitchBindingOutcome): StitchBindingOutcome.Adjusted =
        outcome as StitchBindingOutcome.Adjusted

    @Test
    fun `常量区取值沿用现状逐项钉住`() {
        // 被 pin：常量区 StitchBindingLayout.kt:40,43,46,49,52,55,58,61,64,67。
        // 沿用既有实现，不新增口径；本件只锁定当前取值，阈值改动须回本常量单源。
        assertEquals("默认页宽（格）", 8.0, StitchBindingLayout.DEFAULT_PAGE_WIDTH_CELLS, 1e-9)
        assertEquals("单帖基础厚度（格）", 0.6, StitchBindingLayout.BASE_QUIRE_THICKNESS_CELLS, 1e-9)
        assertEquals("每页折算帖厚（格/页）", 0.02, StitchBindingLayout.PER_PAGE_THICKNESS_CELLS, 1e-9)
        assertEquals("参考帖厚（格）", 1.0, StitchBindingLayout.REFERENCE_THICKNESS_CELLS, 1e-9)
        assertEquals("帖数硬上限", 12, StitchBindingLayout.MAX_QUIRES)
        assertEquals("基准锁线针距（格）", 2.0, StitchBindingLayout.DEFAULT_STITCH_SPACING_CELLS, 1e-9)
        assertEquals("针距下限（格）", 0.5, StitchBindingLayout.MIN_STITCH_SPACING_CELLS, 1e-9)
        assertEquals("折痕宽占脊宽比例", 0.15, StitchBindingLayout.CREASE_WIDTH_RATIO, 1e-9)
        assertEquals("每帖最少针数", 2, StitchBindingLayout.MIN_STITCHES_PER_QUIRE)
        assertEquals("每帖折算针位预算页数", 6, StitchBindingLayout.PAGES_PER_STITCH)
    }

    @Test
    fun `帖厚按基础厚加每页线性折算`() {
        // 被 pin：帖厚公式 StitchBindingLayout.kt:220-221
        // thickness = BASE_QUIRE_THICKNESS_CELLS + PER_PAGE_THICKNESS_CELLS × pageCount。
        // 4 页帖：0.6 + 0.02 × 4 = 0.68 格。
        val bound = requireBound(layout(pageCount = 4, pagesPerQuire = 4))
        assertEquals("4 页帖厚", 0.68, bound.quires.first().thicknessCells, 1e-9)
    }

    @Test
    fun `非有限针距落数据不足分支`() {
        // 被 pin：非有限闸 StitchBindingLayout.kt:91-100；NaN 针距无法参与几何折算，
        // 落 InsufficientData，不按 0 兜底。既有测试只钉过 NaN 脊宽，本件补 NaN 针距。
        val outcome = layout(
            pageCount = 8,
            pagesPerQuire = 8,
            stitchSpacingCells = Double.NaN,
        )
        assertTrue("NaN 针距落 InsufficientData，实得 $outcome",
            outcome is StitchBindingOutcome.InsufficientData)
        assertTrue((outcome as StitchBindingOutcome.InsufficientData).reason.isNotEmpty())
    }

    @Test
    fun `非有限页宽落数据不足分支`() {
        // 被 pin：非有限闸 StitchBindingLayout.kt:91-100；NaN 页宽同样先于切分拦下。
        val outcome = layout(
            pageCount = 8,
            pagesPerQuire = 8,
            pageWidthCells = Double.POSITIVE_INFINITY,
        )
        assertTrue("非有限页宽落 InsufficientData，实得 $outcome",
            outcome is StitchBindingOutcome.InsufficientData)
    }

    @Test
    fun `非正页宽落不可受理分支`() {
        // 被 pin：页宽闸 StitchBindingLayout.kt:137-141；≤0 时两侧版面区无叶宽，落 Unsupported。
        val outcome = layout(pageCount = 8, pagesPerQuire = 8, pageWidthCells = 0.0)
        assertTrue("页宽 0 落 Unsupported，实得 $outcome",
            outcome is StitchBindingOutcome.Unsupported)
        assertTrue((outcome as StitchBindingOutcome.Unsupported).reason.isNotEmpty())
    }

    @Test
    fun `超上限调整后每帖页数为偶数且帖数压回上限内`() {
        // 被 pin：上限调整 StitchBindingLayout.kt:153-167；偶数向上取整 :326-329。
        // 100 页 / 每帖 2 页 = 50 帖 > 上限 12；adjustedPerQuire = evenCeil(ceil(100/12)=9)=10，
        // 调整后 10 帖、每帖 10 页（偶数），两套切分都回传。
        val adjusted = requireAdjusted(layout(pageCount = 100, pagesPerQuire = 2))
        assertTrue("调整前帖数超上限", adjusted.quires.size > StitchBindingLayout.MAX_QUIRES)
        assertTrue("调整后帖数在上限内",
            adjusted.quiresAfter.size <= StitchBindingLayout.MAX_QUIRES)
        assertEquals("调整后帖数", 10, adjusted.quiresAfter.size)
        adjusted.quiresAfter.forEach { quire ->
            assertEquals("调整后每帖页数为偶数", 0, quire.pageCount % 2)
        }
        assertTrue("调整理由写明上限", adjusted.reason.contains("上限"))
    }

    @Test
    fun `薄帖最少两针锁线不塌成单针`() {
        // 被 pin：针数双口径取大 StitchBindingLayout.kt:298；最少针数常量 :64。
        // 3 页 / 每帖 2 页 → 首帖 2 页、尾帖 1 页（奇数短帖），两帖针位均不少于两针。
        val bound = requireBound(layout(pageCount = 3, pagesPerQuire = 2))
        bound.quires.forEach { quire ->
            val slots = bound.stitches.filter { it.quireIndex == quire.quireIndex }
            assertTrue("帖 ${quire.quireIndex} 最少两针",
                slots.size >= StitchBindingLayout.MIN_STITCHES_PER_QUIRE)
        }
    }

    @Test
    fun `默认页宽折缝两侧叶宽等于默认宽`() {
        // 被 pin：两侧版面区叶宽 StitchBindingLayout.kt:239,246；默认页宽常量 :40。
        val bound = requireBound(layout(pageCount = 8, pagesPerQuire = 8))
        val fold = bound.quires.first().foldPositions.first()
        assertEquals("左叶宽 = 默认页宽",
            StitchBindingLayout.DEFAULT_PAGE_WIDTH_CELLS, fold.leftArea.widthCells, 1e-9)
        assertEquals("右叶宽 = 默认页宽",
            StitchBindingLayout.DEFAULT_PAGE_WIDTH_CELLS, fold.rightArea.widthCells, 1e-9)
    }

    @Test
    fun `调整结果同输入两次求解逐项相等幂等`() {
        // 被 pin：纯函数确定性口径 StitchBindingLayout.kt:72；全量入口 :83-89。
        val first = layout(pageCount = 100, pagesPerQuire = 2)
        val second = layout(pageCount = 100, pagesPerQuire = 2)
        assertEquals("两次求解结果一致", first, second)
    }
}

package io.legado.app.core.compute

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [SealStampLayout] 印章与封泥版式决策内核单测（纯 JVM，只用 org.junit，不引 Android / ui 类型）。
 *
 * 断言回源生产件 KDoc 口径：二字横排右先、三字回文序、四字田字序、圆形内切方近似、朱文 /
 * 白文墨量高低、做旧侵蚀与崩边、骑缝左右镜像对称、题签避让清退、印文空、字数越界、章面 0、
 * 偏移出章面、墨比非法、残缺度夹取、确定性；每条用例标注「改坏哪条规则会让它红」。
 */
class SealStampLayoutTest {

    /** 标准方章：边长 6 格，朱文，残缺度 0.2。 */
    private fun standardInput(
        text: String = "集古",
        face: SealFaceShape = SealFaceShape.SQUARE,
        script: SealScript = SealScript.ZHUWEN,
        edge: Float = 6f,
        offset: ImpressionOffsetCells? = null,
        wear: Float = 0.2f,
        folio: FolioSealInput? = null,
        titleBlock: RectCells? = null,
        inkOverride: Float? = null,
    ) = SealStampInput(
        text = text,
        face = face,
        script = script,
        edgeCells = edge,
        offset = offset,
        wearLevel = wear,
        folio = folio,
        titleBlock = titleBlock,
        inkRatioOverride = inkOverride,
    )

    /** 取 Laid 快照；非 Laid 直接失败（红点：主路径被误判到边界态）。 */
    private fun laidStamp(result: SealStampLayoutResult): SealStampLayoutSnapshot {
        assertTrue("主路径应落 Laid，实得 $result", result is SealStampLayoutResult.Laid)
        return (result as SealStampLayoutResult.Laid).stamp
    }

    @Test
    fun `二字横排两格并排右先于左`() {
        // 红点：二字被排成竖列、左右次序颠倒或字格越出章面，格数 / 左右关系 / 内含断言会红。
        val stamp = laidStamp(SealStampLayout.plan(standardInput(text = "集古")))
        assertEquals(SealPattern.TWO_HORIZONTAL, stamp.pattern)
        assertEquals(2, stamp.glyphs.size)
        val right = stamp.glyphs[0]
        val left = stamp.glyphs[1]
        assertTrue("首字应落右格", right.rect.xCells > left.rect.xCells)
        assertTrue("右格不得越章面右边", right.rect.xCells + right.rect.widthCells <= 6f + 1e-6f)
        assertTrue("左格不得越章面左边", left.rect.xCells >= -1e-6f)
        assertEquals('集', right.char)
        assertEquals('古', left.char)
    }

    @Test
    fun `三字回文右上右下左下`() {
        // 红点：三字格位排错象限或阅读序错位，象限坐标断言会红。
        val stamp = laidStamp(SealStampLayout.plan(standardInput(text = "金石录")))
        assertEquals(SealPattern.THREE_PALINDROME, stamp.pattern)
        assertEquals(3, stamp.glyphs.size)
        val mid = 3f
        val topRight = stamp.glyphs[0]
        val bottomRight = stamp.glyphs[1]
        val bottomLeft = stamp.glyphs[2]
        assertTrue(topRight.rect.xCells > mid && topRight.rect.yCells < mid)
        assertTrue(bottomRight.rect.xCells > mid && bottomRight.rect.yCells > mid)
        assertTrue(bottomLeft.rect.xCells < mid && bottomLeft.rect.yCells > mid)
        assertEquals('金', topRight.char)
        assertEquals('石', bottomRight.char)
        assertEquals('录', bottomLeft.char)
    }

    @Test
    fun `四字田字两乘二回文序`() {
        // 红点：四字排成一行 / 一列，或田字格序颠倒，格数与象限断言会红。
        val stamp = laidStamp(SealStampLayout.plan(standardInput(text = "大观园印")))
        assertEquals(SealPattern.FOUR_FIELD, stamp.pattern)
        assertEquals(4, stamp.glyphs.size)
        val mid = 3f
        assertTrue(stamp.glyphs[0].rect.xCells > mid && stamp.glyphs[0].rect.yCells < mid)
        assertTrue(stamp.glyphs[1].rect.xCells > mid && stamp.glyphs[1].rect.yCells > mid)
        assertTrue(stamp.glyphs[2].rect.xCells < mid && stamp.glyphs[2].rect.yCells < mid)
        assertTrue(stamp.glyphs[3].rect.xCells < mid && stamp.glyphs[3].rect.yCells > mid)
    }

    @Test
    fun `圆形章面按内切正方形排字走 Approximated`() {
        // 红点：圆章被当方形满方排字，或 Approximated 原因丢失，分支与内切方内含断言会红。
        val result = SealStampLayout.plan(standardInput(face = SealFaceShape.CIRCLE, text = "书画"))
        assertTrue(result is SealStampLayoutResult.Approximated)
        val approx = result as SealStampLayoutResult.Approximated
        assertEquals(ApproxReason.CIRCLE_INSCRIBED_SQUARE, approx.reason)
        val q = 6f * SealStampLayout.CIRCLE_INSCRIBED_SQUARE_RATIO
        val inset = (6f - q) / 2f
        approx.stamp.glyphs.forEach { slot ->
            assertTrue(slot.rect.xCells >= inset - 1e-6f)
            assertTrue(slot.rect.yCells >= inset - 1e-6f)
            assertTrue(slot.rect.xCells + slot.rect.widthCells <= inset + q + 1e-6f)
        }
    }

    @Test
    fun `朱文减字墨量只沾字面占比偏低`() {
        // 红点：朱文墨量被按满底推算到过半，墨量区间断言会红。
        val stamp = laidStamp(SealStampLayout.plan(standardInput(script = SealScript.ZHUWEN, text = "集古")))
        assertEquals(SealScript.ZHUWEN, stamp.script)
        assertTrue(stamp.inkRatio > SealStampLayout.MIN_INK_RATIO)
        assertTrue(stamp.inkRatio < 0.5f)
    }

    @Test
    fun `白文减底墨量满底剔字高于朱文`() {
        // 红点：白文被按字面薄墨推算，或朱白高低次序颠倒，墨量比较断言会红。
        val zhu = laidStamp(SealStampLayout.plan(standardInput(script = SealScript.ZHUWEN, text = "集古")))
        val bai = laidStamp(SealStampLayout.plan(standardInput(script = SealScript.BAIWEN, text = "集古")))
        assertEquals(SealScript.BAIWEN, bai.script)
        assertTrue(bai.inkRatio > zhu.inkRatio)
        assertTrue(bai.inkRatio > 0.5f)
        assertTrue(bai.inkRatio <= SealStampLayout.MAX_INK_RATIO)
    }

    @Test
    fun `做旧残缺度越高墨量越低崩边越多`() {
        // 红点：残缺度未侵蚀墨量，或崩边参数不随残缺度增长，墨量 / 崩边比较断言会红。
        val intact = laidStamp(SealStampLayout.plan(standardInput(wear = 0.2f, text = "集古")))
        val worn = laidStamp(SealStampLayout.plan(standardInput(wear = 0.8f, text = "集古")))
        assertTrue(worn.inkRatio < intact.inkRatio)
        assertTrue(worn.edgeChips > intact.edgeChips)
        assertTrue(worn.wearLevel in 0f..1f)
    }

    @Test
    fun `骑缝章左页贴书沟右缘`() {
        // 红点：左半章越进书沟另一侧，或间隙未按比例留，矩形边距断言会红。
        val folio = FolioSealInput(FolioSide.LEFT_PAGE, gutterXCells = 10f, spreadWidthCells = 20f, yCells = 4f)
        val stamp = laidStamp(SealStampLayout.plan(standardInput(folio = folio, text = "骑缝")))
        val placement = requireNotNull(stamp.folio) { "书沟印章不应为空" }
        val gap = 6f * SealStampLayout.FOLIO_GUTTER_GAP_RATIO
        assertEquals(gap, placement.gutterGapCells, 1e-6f)
        assertEquals(10f - gap, placement.rect.xCells + placement.rect.widthCells, 1e-6f)
        assertTrue(placement.rect.xCells > 0f)
    }

    @Test
    fun `骑缝章右页与左页以书沟镜像对称`() {
        // 红点：左右两半不对称（x 到沟距离不等 / 纵向错位），镜像相等断言会红。
        val leftFolio = FolioSealInput(FolioSide.LEFT_PAGE, 10f, 20f, 4f)
        val rightFolio = FolioSealInput(FolioSide.RIGHT_PAGE, 10f, 20f, 4f)
        val left = laidStamp(SealStampLayout.plan(standardInput(folio = leftFolio, text = "骑缝")))
        val right = laidStamp(SealStampLayout.plan(standardInput(folio = rightFolio, text = "骑缝")))
        val leftPlacement = requireNotNull(left.folio) { "左页印章不应为空" }
        val rightPlacement = requireNotNull(right.folio) { "右页印章不应为空" }
        assertEquals(leftPlacement.mirrorRect, rightPlacement.rect)
        assertEquals(rightPlacement.mirrorRect, leftPlacement.rect)
        assertEquals(leftPlacement.gutterGapCells, rightPlacement.gutterGapCells, 1e-6f)
        assertEquals(leftPlacement.rect.yCells, rightPlacement.rect.yCells, 1e-6f)
    }

    @Test
    fun `印章避让书名主体不相交且清退达标`() {
        // 红点：章面压进书名主体，或清退间隙不足阈值，相交 / 间隙断言会红。
        val titleBlock = RectCells(1f, 1f, 4f, 6f)
        val stamp = laidStamp(SealStampLayout.plan(standardInput(titleBlock = titleBlock, text = "落款")))
        assertTrue(!titleBlock.intersects(stamp.faceRect))
        assertTrue(stamp.titleClearanceCells >= SealStampLayout.TITLE_SEAL_CLEARANCE_CELLS - 1e-6f)
    }

    @Test
    fun `印文空走数据不足分支不产空章`() {
        // 红点：空印文被兜底成空 Laid 章面，原因枚举断言会红。
        val result = SealStampLayout.plan(standardInput(text = "   "))
        assertTrue(result is SealStampLayoutResult.InsufficientData)
        assertEquals(SealStampInsufficientReason.SEAL_TEXT_EMPTY, (result as SealStampLayoutResult.InsufficientData).reason)
    }

    @Test
    fun `章面边长为零走数据不足分支`() {
        // 红点：零边长章面被按 0 宽兜底排下去，原因枚举断言会红。
        val result = SealStampLayout.plan(standardInput(edge = 0f))
        assertTrue(result is SealStampLayoutResult.InsufficientData)
        assertEquals(SealStampInsufficientReason.FACE_NON_POSITIVE, (result as SealStampLayoutResult.InsufficientData).reason)
    }

    @Test
    fun `五字印文超字数区间拒绝不猜章式`() {
        // 红点：超字数印文被强行套入某一章式，或走错分支，原因枚举断言会红。
        val result = SealStampLayout.plan(standardInput(text = "五言绝句印"))
        assertTrue(result is SealStampLayoutResult.InsufficientData)
        assertEquals(
            SealStampInsufficientReason.CHAR_COUNT_OUT_OF_RANGE,
            (result as SealStampLayoutResult.InsufficientData).reason,
        )
    }

    @Test
    fun `压印偏移超出章面预算拒绝`() {
        // 红点：越界偏移被夹取后排下，或走错 Clamped 分支，原因枚举断言会红。
        val offset = ImpressionOffsetCells(dxCells = 5f, dyCells = 0f)
        val result = SealStampLayout.plan(standardInput(offset = offset))
        assertTrue(result is SealStampLayoutResult.InsufficientData)
        assertEquals(
            SealStampInsufficientReason.IMPRESSION_OFFSET_OUT_OF_FACE,
            (result as SealStampLayoutResult.InsufficientData).reason,
        )
    }

    @Test
    fun `显式墨量占比非法走数据不足分支`() {
        // 红点：越 [0,1] 墨比被就近截断后 Laid，原因枚举断言会红。
        val result = SealStampLayout.plan(standardInput(inkOverride = 1.5f))
        assertTrue(result is SealStampLayoutResult.InsufficientData)
        assertEquals(SealStampInsufficientReason.INK_RATIO_INVALID, (result as SealStampLayoutResult.InsufficientData).reason)
    }

    @Test
    fun `残缺度越界夹取到端点并标 Clamped`() {
        // 红点：越界残缺度被原样保留，或走 InsufficientData，夹取原因与端点值断言会红。
        val result = SealStampLayout.plan(standardInput(wear = 1.5f))
        assertTrue(result is SealStampLayoutResult.Clamped)
        val clamped = result as SealStampLayoutResult.Clamped
        assertEquals(SealStampClampReason.WEAR_LEVEL_CLAMPED, clamped.reason)
        val clampedStamp = requireNotNull(clamped.stamp) { "印章不应为空" }
        assertEquals(SealStampLayout.MAX_WEAR, clampedStamp.wearLevel, 1e-6f)
    }

    @Test
    fun `同输入两次推演逐项相等确定性`() {
        // 红点：推演混入时钟 / 平台随机源，两次快照不等，数据类相等断言会红。
        val first = SealStampLayout.plan(standardInput(text = "集古", folio =
            FolioSealInput(FolioSide.LEFT_PAGE, 10f, 20f, 4f)))
        val second = SealStampLayout.plan(standardInput(text = "集古", folio =
            FolioSealInput(FolioSide.LEFT_PAGE, 10f, 20f, 4f)))
        assertEquals(first, second)
    }
}

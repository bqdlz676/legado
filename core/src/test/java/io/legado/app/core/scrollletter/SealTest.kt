package io.legado.app.core.scrollletter

import io.legado.app.core.scrollletter.seal.SealPlanner
import io.legado.app.core.scrollletter.seal.SealPlannerSpec
import io.legado.app.core.scrollletter.seal.SealResult
import io.legado.app.core.scrollletter.seal.SealStampInput
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [SealPlanner] 印章避让决策单测（纯 JVM，只用 org.junit，不引 Android / ui 类型）。
 *
 * 断言回源生产件 KDoc 口径：字数避让宽度、同行并排、超宽下移、锚点行高折算、各规格闸、
 * 确定性；每条用例标注「改坏哪条规则会让它红」。
 */
class SealTest {

    /** 标准版心：宽 8 格，行高 4 格，首行锚点 y=2 格。 */
    private fun spec(stamps: List<SealStampInput>) =
        SealPlannerSpec(pageWidthCells = 8f, rowHeightCells = 4f, topAnchorY = 2f, stamps = stamps)

    @Test
    fun `空印章序列走占位分支给占位文案不崩`() {
        // 红点：空序列被兜底成空 Laid 排布，或抛异常，分支 / 文案断言会红。
        val result = SealPlanner.plan(spec(emptyList()))
        assertTrue(result is SealResult.Placeholder)
        val placeholder = result as SealResult.Placeholder
        assertEquals(SealPlanner.PLACEHOLDER_TEXT, placeholder.placeholderText)
    }

    @Test
    fun `单枚印章落首行行首`() {
        // 红点：首枚被误判下移，或 x 锚点落空，行序 / x 断言会红。
        val laid = SealPlanner.plan(spec(listOf(SealStampInput("甲", 3f))))
            as io.legado.app.core.scrollletter.seal.SealResult.Laid
        val band = laid.snapshot.bands[0]
        assertEquals(0, band.row)
        assertEquals(0f, band.xCells, 1e-6f)
        assertFalse(band.dropped)
    }

    @Test
    fun `避让宽度随落款字数放大`() {
        // 红点：长落款被印面宽度压窄，或字数未计入避让，宽度断言会红。
        val laid = SealPlanner.plan(spec(listOf(SealStampInput("一二三四五", 3f))))
            as io.legado.app.core.scrollletter.seal.SealResult.Laid
        // 文字宽 = 5 × 1 + 0.5 × 2 = 6 格，大于印面 3 格，避让宽取 6。
        assertEquals(6f, laid.snapshot.bands[0].widthCells, 1e-6f)
    }

    @Test
    fun `同行两枚左右并排第二枚接在首枚右缘`() {
        // 红点：并排两枚被重叠判定下移，或第二枚 x 错位，x / 行序断言会红。
        val stamps = listOf(SealStampInput("甲", 3f), SealStampInput("乙", 3f))
        val laid = SealPlanner.plan(spec(stamps))
            as io.legado.app.core.scrollletter.seal.SealResult.Laid
        assertEquals(0, laid.snapshot.bands[1].row)
        assertEquals(3f, laid.snapshot.bands[1].xCells, 1e-6f)
    }

    @Test
    fun `同行排不下整枚下移次行并留痕`() {
        // 红点：超宽印面在行内硬挤，或下移标记 / wrapped 丢失，行序 / 标记断言会红。
        val stamps = listOf(
            SealStampInput("甲", 3f),
            SealStampInput("乙", 3f),
            SealStampInput("丙", 3f),
        )
        val laid = SealPlanner.plan(spec(stamps))
            as io.legado.app.core.scrollletter.seal.SealResult.Laid
        val third = laid.snapshot.bands[2]
        assertEquals(1, third.row)
        assertTrue(third.dropped)
        assertTrue(laid.snapshot.wrapped)
    }

    @Test
    fun `下移后行锚点按行高折算 y 坐标`() {
        // 红点：y 坐标漏乘行高或锚点偏移，y 断言会红。
        val stamps = listOf(SealStampInput("甲", 3f), SealStampInput("乙", 3f), SealStampInput("丙", 3f))
        val laid = SealPlanner.plan(spec(stamps))
            as io.legado.app.core.scrollletter.seal.SealResult.Laid
        // 次行 y = 锚点 2 + 1 × 行高 4 = 6 格。
        assertEquals(6f, laid.snapshot.bands[2].yCells, 1e-6f)
    }

    @Test
    fun `版心宽非正走数据不足分支`() {
        // 红点：零宽版心被按 0 宽兜底排布，分支断言会红。
        val bad = SealPlannerSpec(0f, 4f, 2f, listOf(SealStampInput("甲", 3f)))
        val result = SealPlanner.plan(bad)
        assertTrue(result is SealResult.InsufficientData)
    }

    @Test
    fun `行高非正走数据不足分支`() {
        // 红点：零行高被猜单行高继续排布，分支断言会红。
        val bad = SealPlannerSpec(8f, 0f, 2f, listOf(SealStampInput("甲", 3f)))
        val result = SealPlanner.plan(bad)
        assertTrue(result is SealResult.InsufficientData)
    }

    @Test
    fun `首行锚点为负走数据不足分支`() {
        // 红点：负锚点被钳成 0 静默兜底，分支断言会红。
        val bad = SealPlannerSpec(8f, 4f, -1f, listOf(SealStampInput("甲", 3f)))
        val result = SealPlanner.plan(bad)
        assertTrue(result is SealResult.InsufficientData)
    }

    @Test
    fun `印面边长非正走数据不足分支`() {
        // 红点：零边长印面被按默认尺寸落槽，分支断言会红。
        val bad = SealPlannerSpec(8f, 4f, 2f, listOf(SealStampInput("甲", 0f)))
        val result = SealPlanner.plan(bad)
        assertTrue(result is SealResult.InsufficientData)
    }

    @Test
    fun `单枚避让宽超版心走数据不足分支`() {
        // 红点：超宽印面被落为悬空带，分支断言会红。
        val bad = SealPlannerSpec(
            pageWidthCells = 4f,
            rowHeightCells = 4f,
            topAnchorY = 2f,
            stamps = listOf(SealStampInput("一二三四五", 3f)),
        )
        val result = SealPlanner.plan(bad)
        assertTrue(result is SealResult.InsufficientData)
    }

    @Test
    fun `同输入两次排布逐位一致确定性可复现`() {
        // 红点：排布混入随机抖动导致两次结果发散，相等断言会红。
        val input = spec(listOf(SealStampInput("甲", 3f), SealStampInput("乙", 3f)))
        assertEquals(SealPlanner.plan(input), SealPlanner.plan(input))
    }
}

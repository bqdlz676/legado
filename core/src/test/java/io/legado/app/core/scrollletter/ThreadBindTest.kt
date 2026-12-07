package io.legado.app.core.scrollletter

import io.legado.app.core.scrollletter.threadbind.BindingSide
import io.legado.app.core.scrollletter.threadbind.FolioSide
import io.legado.app.core.scrollletter.threadbind.ThreadBindPlanner
import io.legado.app.core.scrollletter.threadbind.ThreadBindSpec
import io.legado.app.core.scrollletter.threadbind.ThreadBindResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [ThreadBindPlanner] 装订分栏决策单测（纯 JVM，只用 org.junit，不引 Android / ui 类型）。
 *
 * 断言回源生产件 KDoc 口径：栏距均分、栏槽递增、奇偶镜像方向、版心扣边距、各规格闸、
 * 确定性；每条用例标注「改坏哪条规则会让它红」。
 */
class ThreadBindTest {

    /** 标准规格：页宽 20 格，装订边距 2 格，栏距 2 格，三栏。 */
    private fun spec(cols: Int = 3, side: FolioSide = FolioSide.ODD) =
        ThreadBindSpec(pageWidthCells = 20f, sideMarginCells = 2f, gutterCells = 2f, columnCount = cols, side = side)

    @Test
    fun `标准规格落定快照回传`() {
        // 红点：规格原值被改写或漏回传，回传断言会红。
        val result = ThreadBindPlanner.plan(spec())
        assertTrue(result is ThreadBindResult.Laid)
        val laid = result as ThreadBindResult.Laid
        assertEquals(20f, laid.snapshot.spec.pageWidthCells, 1e-6f)
    }

    @Test
    fun `栏槽数等于分栏数`() {
        // 红点：栏槽多算 / 漏算，槽数断言会红。
        val laid = ThreadBindPlanner.plan(spec(cols = 3)) as ThreadBindResult.Laid
        assertEquals(3, laid.snapshot.slots.size)
    }

    @Test
    fun `各栏宽度均分相等`() {
        // 红点：栏宽未均分或尾差挤到单栏，栏宽相等断言会红。
        val laid = ThreadBindPlanner.plan(spec(cols = 3)) as ThreadBindResult.Laid
        assertEquals(laid.snapshot.slots[0].widthCells, laid.snapshot.slots[1].widthCells, 1e-6f)
        assertEquals(laid.snapshot.slots[1].widthCells, laid.snapshot.slots[2].widthCells, 1e-6f)
    }

    @Test
    fun `相邻栏间距一致等于规格栏距`() {
        // 红点：栏距被栏宽吞掉或间距不等，间距断言会红。
        val laid = ThreadBindPlanner.plan(spec(cols = 3)) as ThreadBindResult.Laid
        val slot0 = laid.snapshot.slots[0]
        val slot1 = laid.snapshot.slots[1]
        val gutter = slot1.xCells - (slot0.xCells + slot0.widthCells)
        assertEquals(2f, gutter, 1e-6f)
    }

    @Test
    fun `奇数页装订侧在左且非镜像`() {
        // 红点：奇数页装订侧判到右边，或镜像标记翻反，方向断言会红。
        val laid = ThreadBindPlanner.plan(spec(side = FolioSide.ODD)) as ThreadBindResult.Laid
        assertEquals(BindingSide.LEFT, laid.snapshot.bindingSide)
        assertFalse(laid.snapshot.mirrored)
    }

    @Test
    fun `偶数页装订侧在右且标记镜像`() {
        // 红点：偶数页装订侧未翻边，或镜像标记丢失，方向 / 标记断言会红。
        val laid = ThreadBindPlanner.plan(spec(side = FolioSide.EVEN)) as ThreadBindResult.Laid
        assertEquals(BindingSide.RIGHT, laid.snapshot.bindingSide)
        assertTrue(laid.snapshot.mirrored)
    }

    @Test
    fun `偶数页版心左缘取翻口零边距`() {
        // 红点：偶数页左侧仍压装订边距，左缘断言会红。
        val laid = ThreadBindPlanner.plan(spec(side = FolioSide.EVEN)) as ThreadBindResult.Laid
        assertEquals(0f, laid.snapshot.slots[0].xCells, 1e-6f)
    }

    @Test
    fun `偶数页版心右缘扣装订边距版心宽为页宽减边距`() {
        // 红点：右缘漏扣装订边距，版心宽断言会红。
        val laid = ThreadBindPlanner.plan(spec(side = FolioSide.EVEN)) as ThreadBindResult.Laid
        // 版心宽 = 20 - 2 = 18 格。
        assertEquals(18f, laid.snapshot.innerWidthCells, 1e-6f)
    }

    @Test
    fun `栏槽左缘按栏序递增`() {
        // 红点：栏槽顺序颠倒或重叠，递增断言会红。
        val laid = ThreadBindPlanner.plan(spec(cols = 3)) as ThreadBindResult.Laid
        assertTrue(laid.snapshot.slots[0].xCells < laid.snapshot.slots[1].xCells)
        assertTrue(laid.snapshot.slots[1].xCells < laid.snapshot.slots[2].xCells)
    }

    @Test
    fun `栏数小于一走数据不足分支`() {
        // 红点：零栏被兜底成单栏继续排布，分支断言会红。
        val result = ThreadBindPlanner.plan(spec(cols = 0))
        assertTrue(result is ThreadBindResult.InsufficientData)
    }

    @Test
    fun `页宽非正走数据不足分支`() {
        // 红点：零宽页被按 0 宽兜底分栏，分支断言会红。
        val bad = ThreadBindSpec(0f, 2f, 2f, 3, FolioSide.ODD)
        val result = ThreadBindPlanner.plan(bad)
        assertTrue(result is ThreadBindResult.InsufficientData)
    }

    @Test
    fun `装订边距为负走数据不足分支`() {
        // 红点：负边距被钳成 0 静默兜底，分支断言会红。
        val bad = ThreadBindSpec(20f, -1f, 2f, 3, FolioSide.ODD)
        val result = ThreadBindPlanner.plan(bad)
        assertTrue(result is ThreadBindResult.InsufficientData)
    }

    @Test
    fun `栏距为负走数据不足分支`() {
        // 红点：负栏距被钳成 0 静默兜底，分支断言会红。
        val bad = ThreadBindSpec(20f, 2f, -1f, 3, FolioSide.ODD)
        val result = ThreadBindPlanner.plan(bad)
        assertTrue(result is ThreadBindResult.InsufficientData)
    }

    @Test
    fun `边距吃掉整页宽走数据不足分支`() {
        // 红点：超宽边距被压缩栏宽硬排，分支断言会红。
        val bad = ThreadBindSpec(4f, 4f, 1f, 2, FolioSide.ODD)
        val result = ThreadBindPlanner.plan(bad)
        assertTrue(result is ThreadBindResult.InsufficientData)
    }

    @Test
    fun `同输入两次分栏逐位一致确定性可复现`() {
        // 红点：分栏混入随机抖动导致两次结果发散，相等断言会红。
        val input = spec(cols = 3, side = FolioSide.EVEN)
        assertEquals(ThreadBindPlanner.plan(input), ThreadBindPlanner.plan(input))
    }
}

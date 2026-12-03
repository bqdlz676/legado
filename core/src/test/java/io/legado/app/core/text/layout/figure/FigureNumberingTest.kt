package io.legado.app.core.text.layout.figure

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 图号编号单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖派单⑨按章重置与全书连续、⑩图号三式格式；附越界序号不抛。
 */
class FigureNumberingTest {

    @Test
    fun `按章重置跨章归零全书连续只累加`() {
        // 改坏：按章模式跨章不归零，或连续模式被章号打断，即红。
        val reset = FigureNumbering(NumberingMode.RESET_BY_CHAPTER, NumberStyle.FIGURE_CN)
        assertEquals(1, reset.next("ch1"))
        assertEquals(2, reset.next("ch1"))
        assertEquals(1, reset.next("ch2"))
        assertEquals(2, reset.next("ch2"))

        val continuous = FigureNumbering(NumberingMode.CONTINUOUS_BOOK, NumberStyle.FIGURE_CN)
        assertEquals(1, continuous.next("ch1"))
        assertEquals(2, continuous.next("ch1"))
        assertEquals(3, continuous.next("ch2"))
    }

    @Test
    fun `三式图号格式正确`() {
        val numbering = FigureNumbering(NumberingMode.RESET_BY_CHAPTER, NumberStyle.FIGURE_CN)

        assertEquals("图一", numbering.format(1, NumberStyle.FIGURE_CN))
        assertEquals("图 1", numbering.format(1, NumberStyle.FIGURE_ARABIC))
        assertEquals("图版一", numbering.format(1, NumberStyle.PLATE_CN))
        assertEquals("图十", numbering.format(10, NumberStyle.FIGURE_CN))
        assertEquals("图二十一", numbering.format(21, NumberStyle.FIGURE_CN))
    }

    @Test
    fun `越界序号不抛回落前缀或阿拉伯数字`() {
        val numbering = FigureNumbering(NumberingMode.RESET_BY_CHAPTER, NumberStyle.FIGURE_CN)

        assertEquals("图", numbering.format(0, NumberStyle.FIGURE_CN))
        assertEquals("图 0", numbering.format(0, NumberStyle.FIGURE_ARABIC))
        assertEquals("图版100", numbering.format(100, NumberStyle.PLATE_CN))
    }
}

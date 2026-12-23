package io.legado.app.core.stats.exporttext.cell

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/**
 * cell 子包单测：转义、列宽、数字、百分比四类。
 * 纯 JVM；只用 org.junit；不读系统钟、不取随机、不接 IO。编译与执行留待云端 CI。
 */
class CellExportTest {

    // ---- CellText 转义 ----

    @Test
    fun `普通文本原样返回`() {
        assertEquals("abc", CellText.escape("abc"))
    }

    @Test
    fun `null 归一为空串`() {
        assertEquals("", CellText.escape(null))
        assertEquals("", CellText.raw(null))
    }

    @Test
    fun `空串原样为空`() {
        assertEquals("", CellText.escape(""))
    }

    @Test
    fun `含逗号整体加引号`() {
        assertEquals("\"a,b\"", CellText.escape("a,b"))
    }

    @Test
    fun `内部引号翻倍`() {
        assertEquals("\"say \"\"hi\"\"\"", CellText.escape("say \"hi\""))
    }

    @Test
    fun `含换行整体加引号`() {
        assertEquals("\"a\nb\"", CellText.escape("a\nb"))
    }

    // ---- CellWidth 列宽 ----

    @Test
    fun `半角字符记一`() {
        assertEquals(3, CellWidth.measure("abc"))
    }

    @Test
    fun `全角汉字记二`() {
        assertEquals(4, CellWidth.measure("书名"))
    }

    @Test
    fun `半角全角混排宽度求和`() {
        assertEquals(3, CellWidth.measure("书a"))
    }

    @Test
    fun `一批标签取最宽`() {
        assertEquals(8, CellWidth.widest(listOf("书名", "阅读时长")))
    }

    // ---- CellNumber 数字 ----

    @Test
    fun `整数不带小数`() {
        assertEquals("123", CellNumber.integer(123L))
        assertEquals("0", CellNumber.integer(null))
    }

    @Test
    fun `小数保留固定位`() {
        assertEquals("3.14", CellNumber.fixed(3.14159, 2))
    }

    @Test
    fun `负零归一为正零`() {
        assertEquals("0.00", CellNumber.fixed(-0.0, 2))
        assertFalse(CellNumber.fixed(-0.0, 2).startsWith("-"))
    }

    // ---- CellPercent 百分比 ----

    @Test
    fun `比率转一位小数百分号`() {
        assertEquals("34.6%", CellPercent.of(0.3456))
    }

    @Test
    fun `比率越上限钳满`() {
        assertEquals("100.0%", CellPercent.of(1.2))
    }

    @Test
    fun `比率越下限钳零`() {
        assertEquals("0.0%", CellPercent.of(-0.2))
    }
}

package io.legado.app.core.stats.exporttext.lines

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * lines 子包单测：键值行、对齐排版、空表兜底、导出留痕四类。
 * 纯 JVM；只用 org.junit；不读系统钟、不取随机、不接 IO。编译与执行留待云端 CI。
 */
class LinesExportTest {

    // ---- LineRow 键值行 ----

    @Test
    fun `默认缩进档为零`() {
        val row = LineRow.of("书名", "红楼梦")
        assertEquals(0, row.level)
    }

    @Test
    fun `负缩进档钳到零`() {
        val row = LineRow("书名", "红楼梦", indent = -3)
        assertEquals(0, row.level)
    }

    // ---- LineBuild 对齐 ----

    @Test
    fun `左对齐标签右侧补空格`() {
        val text = LineBuild.build(
            listOf(LineRow("书名", "红楼梦"), LineRow("阅读时长", "120 分钟")),
            LineBuild.Align.LEFT,
        )
        // 标签列宽取最长「阅读时长」8 格：「书名」补 4 格到列宽，再加固定两空格分隔符，共 6 空格。
        assertTrue(text.startsWith("书名      红楼梦"))
    }

    @Test
    fun `右对齐标签左侧补空格`() {
        val text = LineBuild.build(
            listOf(LineRow("书名", "红楼梦"), LineRow("阅读时长", "120 分钟")),
            LineBuild.Align.RIGHT,
        )
        assertTrue(text.contains("  书名  红楼梦"))
    }

    @Test
    fun `缩进档每档两空格`() {
        val text = LineBuild.build(listOf(LineRow("子项", "值", indent = 1)))
        assertTrue(text.startsWith("  子项  值"))
    }

    @Test
    fun `空批排版返回空串`() {
        assertEquals("", LineBuild.build(emptyList()))
    }

    // ---- LineEmpty 空表兜底 ----

    @Test
    fun `空批兜底恒非空`() {
        val text = LineEmpty.render(emptyList())
        assertTrue(LineEmpty.isNonEmpty(text))
        assertTrue(text.contains(LineEmpty.DEFAULT_HINT))
    }

    @Test
    fun `自定义提示回落默认文案`() {
        val text = LineEmpty.render(emptyList(), hint = "   ")
        assertTrue(text.contains(LineEmpty.DEFAULT_HINT))
    }

    @Test
    fun `非空批不套兜底行`() {
        val rows = listOf(LineRow("书名", "红楼梦"))
        val text = LineEmpty.render(rows)
        assertFalse(text.contains(LineEmpty.DEFAULT_HINT))
        assertTrue(text.contains("红楼梦"))
    }

    // ---- ExportTrace 留痕 ----

    @Test
    fun `行数按换行符计数`() {
        val trace = ExportTrace.of("a\nb\n", truncated = false)
        assertEquals(2, trace.rowCount)
    }

    @Test
    fun `ASCII 字节估算每字符一`() {
        assertEquals(3, ExportTrace.estimateBytes("abc"))
    }

    @Test
    fun `汉字字节估算每字符三`() {
        assertEquals(6, ExportTrace.estimateBytes("书名"))
    }

    @Test
    fun `截断标记原样留痕`() {
        val trace = ExportTrace.of("x\n", truncated = true)
        assertEquals(true, trace.truncated)
        assertEquals(1, trace.rowCount)
        assertEquals(2, trace.byteEstimate)
    }

    @Test
    fun `空文本留痕为零行`() {
        val trace = ExportTrace.of("", truncated = false)
        assertEquals(0, trace.rowCount)
        assertEquals(0, trace.byteEstimate)
        assertEquals(false, trace.truncated)
    }
}

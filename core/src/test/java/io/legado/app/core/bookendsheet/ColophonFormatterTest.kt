package io.legado.app.core.bookendsheet

import io.legado.app.core.bookendsheet.colophon.Colophon
import io.legado.app.core.bookendsheet.colophon.ColophonFallback
import io.legado.app.core.bookendsheet.colophon.ColophonFormatter
import io.legado.app.core.bookendsheet.colophon.ColophonSourceTag
import io.legado.app.core.bookendsheet.colophon.ColophonStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ColophonFormatterTest {

    private fun model(
        title: String = "书名",
        author: String = "作者",
        source: String = "web",
        version: String = "v1",
        fields: Map<String, String> = emptyMap()
    ) = Colophon("b1", title, author, source, version, 1700000000000L, fields)

    @Test
    fun `compact 与 full 行数差异`() {
        val c = model(fields = mapOf("k1" to "v1", "k2" to "v2"))
        val compact = ColophonFormatter.format(c, ColophonStyle.COMPACT, 1L)
        val full = ColophonFormatter.format(c, ColophonStyle.FULL, 1L)
        assertTrue(full.size > compact.size) // FULL 在核心行之外追加扩展字段
        assertEquals(compact.size + 2, full.size)
    }

    @Test
    fun `full 扩展键值按 key 升序`() {
        val c = model(fields = mapOf("zeta" to "1", "alpha" to "2", "mid" to "3"))
        val full = ColophonFormatter.format(c, ColophonStyle.FULL, 2L)
        val keys = full.filter {
            it.startsWith("alpha") || it.startsWith("mid") || it.startsWith("zeta")
        }
        assertEquals(listOf("alpha：2", "mid：3", "zeta：1"), keys)
    }

    @Test
    fun `缺字段渲染未知不抛异常`() {
        val c = Colophon("b1", "", "  ", "", "", 0L, emptyMap())
        val lines = ColophonFormatter.format(c, ColophonStyle.FULL, 3L)
        assertEquals(5, lines.size)
        assertTrue(lines.any { it.contains("未知") })
        assertEquals(4, lines.count { it.contains("未知") }) // 四个核心文本字段全缺
    }

    @Test
    fun `来源标签归一化与兜底`() {
        assertEquals("local", ColophonSourceTag.tag("  Local File  "))
        assertEquals("web", ColophonSourceTag.tag("ONLINE"))
        assertEquals("custom", ColophonSourceTag.tag("星际来源"))
        assertEquals("custom", ColophonSourceTag.tag(""))
    }

    @Test
    fun `fallback 只补缺失不覆盖已有值`() {
        val c = Colophon("b1", "原名", "", "local", "", 1L, mapOf("old" to "x"))
        val filled = ColophonFallback.fillMissing(
            c, mapOf("title" to "默认书名", "author" to "默认作者", "old" to "y")
        )
        assertEquals("原名", filled.title) // 已有值不被覆盖
        assertEquals("默认作者", filled.author) // 空串视同缺失被补上
        assertEquals("local", filled.sourceName)
        assertEquals("x", filled.fields["old"]) // 扩展字段已有值不被覆盖
    }

    @Test
    fun `compact 不含扩展字段行`() {
        val c = model(fields = mapOf("secret" to "s"))
        val compact = ColophonFormatter.format(c, ColophonStyle.COMPACT, 4L)
        assertFalse(compact.any { it.startsWith("secret") })
    }
}

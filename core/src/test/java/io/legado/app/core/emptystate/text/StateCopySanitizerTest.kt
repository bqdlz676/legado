package io.legado.app.core.emptystate.text

import io.legado.app.core.emptystate.EmptyState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 文案净化与装配纯 JVM 校验（只用 org.junit）。
 * 断言回源生产件口径：缺参回落（书名→此书 / 关键词→相关内容 / 年份→空串）、英文占位符剔除、
 * 长度上限（标题 24 / 说明 80 / 按钮 12）、九态文案均可落地。每条用例标注改坏哪条规则会让它红。
 */
class StateCopySanitizerTest {

    private fun build(
        state: EmptyState,
        tone: CopyTone = CopyTone.Formal,
        bookName: String? = null,
        query: String? = null,
        year: String? = null,
    ) = StateCopyBuilder()
        .state(state)
        .tone(tone)
        .bookName(bookName)
        .query(query)
        .year(year)
        .build()

    @Test
    fun `标题超长截断到二十四字`() {
        // 红点：标题越过 24 字上限，本用例红。
        val copy = CopySanitizer.sanitizeTitle("字".repeat(30))
        assertEquals(24, copy.length)
    }

    @Test
    fun `说明超长截断到八十字`() {
        val copy = CopySanitizer.sanitizeDescription("文".repeat(100))
        assertEquals(80, copy.length)
    }

    @Test
    fun `动作键超长截断到十二字`() {
        val copy = CopySanitizer.sanitizeButton("键".repeat(15))
        assertEquals(12, copy.length)
    }

    @Test
    fun `缺书名回落为此书`() {
        // 红点：书名空串直出，或占位符外露，本用例红。
        val copy = build(EmptyState.NoData, bookName = null)
        assertTrue(copy.title.contains("此书"))
        assertFalse(copy.title.contains("{书名}"))
    }

    @Test
    fun `缺关键词回落为相关内容`() {
        val copy = build(EmptyState.SearchNoResult, query = null)
        assertTrue(copy.title.contains("相关内容"))
        assertFalse(copy.title.contains("{关键词}"))
    }

    @Test
    fun `缺年份回落为空串不留占位`() {
        val copy = build(EmptyState.YearMissing, year = null)
        assertFalse(copy.description.contains("{年份}"))
        assertFalse(copy.description.contains("1791"))
    }

    @Test
    fun `英文占位符被整段剔除`() {
        // 红点：{title} 这类英文占位符露给读者，本用例红。
        val cleaned = CopySanitizer.clamp("前缀 {title} 后缀", 24)
        assertFalse(cleaned.contains("{"))
        assertFalse(cleaned.contains("title"))
        assertTrue(cleaned.contains("前缀"))
        assertTrue(cleaned.contains("后缀"))
    }

    @Test
    fun `九态标题全部非空且不越上限`() {
        // 红点：任一态标题空白或超 24 字，本用例红。
        EmptyState.values().forEach { state ->
            val copy = build(state, bookName = "红楼梦", query = "红楼", year = "1791")
            assertTrue(state.name, copy.title.isNotBlank())
            assertTrue(state.name, copy.title.length <= CopySanitizer.TITLE_MAX)
        }
    }

    @Test
    fun `九态说明不越八十字上限`() {
        EmptyState.values().forEach { state ->
            val copy = build(state, bookName = "红楼梦", query = "红楼", year = "1791")
            assertTrue(state.name, copy.description.length <= CopySanitizer.DESCRIPTION_MAX)
        }
    }

    @Test
    fun `九态动作键不越十二字上限`() {
        EmptyState.values().forEach { state ->
            val copy = build(state, bookName = "红楼梦", query = "红楼", year = "1791")
            assertTrue(state.name, copy.actionLabel.length <= CopySanitizer.BUTTON_MAX)
        }
    }

    @Test
    fun `书面与简短两档标题可切换`() {
        val formal = build(EmptyState.Loading, tone = CopyTone.Formal)
        val brief = build(EmptyState.Loading, tone = CopyTone.Brief)
        assertEquals("正在加载", formal.title)
        assertEquals("加载中", brief.title)
    }

    @Test
    fun `纯空白书名按缺参回落`() {
        val copy = build(EmptyState.NoData, bookName = "   ")
        assertTrue(copy.title.contains("此书"))
    }

    @Test
    fun `填参后中文占位符不留存`() {
        val copy = build(EmptyState.NoData, bookName = "红楼梦", query = "红楼", year = "1791")
        assertFalse(copy.title.contains("{"))
        assertFalse(copy.description.contains("{"))
    }
}

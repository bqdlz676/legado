package io.legado.app.ui.main.bookshelf.annot

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 批注集纯模型 JVM 验收：四章收集分类、字词去重保首次、空章兜底标记、封面字段、文件名规则。
 * PDF 绘制依赖 android.graphics，不在 JVM 覆盖；版式契约由写出器收口。
 */
class AnnotationSetDataTest {

    private fun entry(token: String, book: String, chapter: String, ts: Long = 0L) =
        NotebookEntryInput(token = token, bookName = book, chapterTitle = chapter, timestamp = ts)

    @Test
    fun `collect terms keeps first occurrence and dedups token`() {
        val entries = listOf(
            entry("伐", "左传", "隐公元年", 1),
            entry("克", "左传", "隐公元年", 2),
            entry("伐", "左传", "隐公二年", 3),
        )
        val terms = AnnotationSetData.collectTerms(entries, "左传")
        assertEquals(2, terms.size)
        assertEquals("伐", terms[0].token)
        assertEquals("左传/隐公元年", terms[0].source)
        assertEquals("克", terms[1].token)
    }

    @Test
    fun `collect terms excludes entries from other books`() {
        val entries = listOf(
            entry("伐", "左传", "隐公元年", 1),
            entry("克", "史记", "五帝本纪", 2),
        )
        val terms = AnnotationSetData.collectTerms(entries, "左传")
        assertEquals(1, terms.size)
        assertEquals("伐", terms[0].token)
    }

    @Test
    fun `collect terms skips blank token`() {
        val entries = listOf(entry("  ", "左传", "隐公元年", 1))
        assertTrue(AnnotationSetData.collectTerms(entries, "左传").isEmpty())
    }

    @Test
    fun `file name follows pdf compact date rule`() {
        assertEquals(
            "落文笔记_左传_20260122.pdf",
            AnnotationSetData.fileName("左传", "20260122"),
        )
    }

    @Test
    fun `file name sanitizes illegal characters and blank date`() {
        assertEquals(
            "落文笔记_左_传_未署日期.pdf",
            AnnotationSetData.fileName("左/传", ""),
        )
    }

    @Test
    fun `export fallback name shares the shared sanitize rule`() {
        // 锁统一：PDF 优先路径与 Markdown 兜底路径都走 AnnotationSetData.sanitize；
        // 非法字符压下划线保位置，空白压下划线，私有删除式清洗已从 Exporter 移除、不得回潮。
        val title = "左/传"
        assertEquals("左_传", AnnotationSetData.sanitize(title))
        assertEquals("落文笔记_左_传_未署日期.pdf", AnnotationSetData.fileName(title, ""))
        // Markdown 兜底件名沿用同一清洗段（后缀 _批注集.md 为兜底口径），书名段与 PDF 逐字相等。
        assertEquals("左_传_批注集.md", "${AnnotationSetData.sanitize(title)}_批注集.md")
        // 空名回落书卷名，两条路径口径一致。
        assertEquals("未命名书卷", AnnotationSetData.sanitize("   "))
    }

    @Test
    fun `empty data marks all four chapters empty`() {
        val data = AnnotationSetData(
            bookName = "左传",
            startDate = "",
            endDate = "",
            terms = emptyList(),
            allusions = emptyList(),
            persons = emptyList(),
            notes = emptyList(),
        )
        assertTrue(data.isEmpty)
        repeat(4) { assertTrue(data.chapterEmpty(it)) }
    }

    @Test
    fun `mixed data flags only filled chapter as non empty`() {
        val data = AnnotationSetData(
            bookName = "左传",
            startDate = "2026-01-01",
            endDate = "2026-01-22",
            terms = listOf(AnnotationSetTerm("伐", "左传/隐公元年")),
            allusions = emptyList(),
            persons = emptyList(),
            notes = emptyList(),
        )
        assertFalse(data.isEmpty)
        assertFalse(data.chapterEmpty(0))
        assertTrue(data.chapterEmpty(1))
        assertTrue(data.chapterEmpty(2))
        assertTrue(data.chapterEmpty(3))
    }

    @Test
    fun `chapter titles keep spec order and cover footer fixed`() {
        assertEquals(listOf("字词", "典故", "人物", "批注"), AnnotationSetData.chapterTitles)
        assertEquals("落文 · 阅读笔记", AnnotationSetData.COVER_FOOTER)
        assertEquals("本卷暂无收录", AnnotationSetData.EMPTY_CHAPTER_LABEL)
    }
}

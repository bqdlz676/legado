package io.legado.app.core.annotate

import io.legado.app.core.annotate.AnnotationExport.ExportAnnotation
import io.legado.app.core.annotate.AnnotationExport.ExportMode
import io.legado.app.core.annotate.AnnotationExport.ExportOutcome
import io.legado.app.core.annotate.AnnotationExport.MergedEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [AnnotationExport] 批注摘录导出与整理单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：按书章 / 按时间 / 按标签三种组织、同段去重计数、回复二级缩进、
 * 章锚人话渲染、超上限分片、空批注 / 未知口径 / 空书名 / 超限摘录 / 标签缺失兜底；
 * 每条用例标注「改坏哪条生产规则会让它红」。
 */
class AnnotationExportTest {

    /** 夹具快捷构造条目；默认书名「红楼梦」、第三章、时间 1000，便于逐条覆盖边界字段。 */
    private fun entry(
        book: String = "红楼梦",
        chapterIndex: Int = 2,
        chapterTitle: String = "第三回",
        excerpt: String = "花谢花飞花满天",
        note: String = "葬花吟起",
        replies: List<String> = emptyList(),
        tags: List<String> = listOf("诗词"),
        timestamp: Long = 1_000L,
    ): ExportAnnotation = ExportAnnotation(
        bookTitle = book,
        chapterIndex = chapterIndex,
        chapterTitle = chapterTitle,
        excerpt = excerpt,
        note = note,
        replies = replies,
        tags = tags,
        timestamp = timestamp,
    )

    @Test
    fun `按书章序导出先书名再章序再时间`() {
        // 红点：排序键取错（时间优先 / 章序倒置），entries 顺序断言会红。
        val annotations = listOf(
            entry(book = "乙书", chapterIndex = 1, excerpt = "片段乙1", timestamp = 3_000L),
            entry(book = "甲书", chapterIndex = 0, excerpt = "片段甲0", timestamp = 2_000L),
            entry(book = "甲书", chapterIndex = 1, excerpt = "片段甲1", timestamp = 1_000L),
        )
        val exported = AnnotationExport.export(annotations, ExportMode.ByBookChapter) as ExportOutcome.Exported
        // 〔歧义、按实现对齐〕书名按字符串自然升序：乙(U+4E59) 先于 甲(U+7532)。
        assertEquals(listOf("乙书", "甲书", "甲书"), exported.doc.entries.map { it.bookTitle })
        assertEquals(listOf(1, 0, 1), exported.doc.entries.map { it.chapterIndex })
        assertTrue(exported.doc.markdown.contains("**甲书**"))
    }

    @Test
    fun `按时间倒序新条目排在前`() {
        // 红点：未按时间倒序、或同时间兜底次序不稳定，时间序列断言会红。
        val annotations = listOf(
            entry(excerpt = "片段早", timestamp = 1_000L),
            entry(excerpt = "片段晚", timestamp = 3_000L),
            entry(excerpt = "片段中", timestamp = 2_000L),
        )
        val exported = AnnotationExport.export(annotations, ExportMode.ByTimeDesc) as ExportOutcome.Exported
        assertEquals(listOf(3_000L, 2_000L, 1_000L), exported.doc.entries.map { it.timestamp })
    }

    @Test
    fun `按标签聚合分组渲染出标签小节`() {
        // 红点：标签分组丢失、小节头未出，markdown 小节断言会红。
        val annotations = listOf(
            entry(excerpt = "诗词句", tags = listOf("诗词"), timestamp = 1_000L),
            entry(excerpt = "人物句", tags = listOf("人物"), timestamp = 2_000L),
        )
        val exported = AnnotationExport.export(annotations, ExportMode.ByTag) as ExportOutcome.Exported
        assertTrue(exported.doc.markdown.contains("## #诗词"))
        assertTrue(exported.doc.markdown.contains("## #人物"))
        assertTrue(exported.doc.markdown.contains("诗词句"))
        assertTrue(exported.doc.markdown.contains("人物句"))
    }

    @Test
    fun `同段重复标注合并并累加次数`() {
        // 红点：去重键漏字段、次数未累加、批注被覆盖，条目数 / 次数 / 批注断言会红。
        val annotations = listOf(
            entry(excerpt = "同一段原文", note = "批注甲", timestamp = 1_000L),
            entry(excerpt = "同一段原文", note = "批注乙", timestamp = 2_000L),
        )
        val outcome = AnnotationExport.export(annotations, ExportMode.ByBookChapter)
        val deduped = outcome as ExportOutcome.Deduplicated
        assertEquals(1, deduped.doc.entries.size)
        assertEquals(2, deduped.doc.entries.first().occurrenceCount)
        assertEquals("批注甲；批注乙", deduped.doc.entries.first().note)
        assertEquals(1, deduped.merged.size)
        assertTrue(deduped.doc.markdown.contains("标注 2 次"))
    }

    @Test
    fun `含批注回复时按二级引用缩进`() {
        // 红点：回复未缩进 / 缩进层级与摘录相同，前缀断言会红。
        val annotations = listOf(
            entry(replies = listOf("跟帖一", "跟帖二")),
        )
        val exported = AnnotationExport.export(annotations, ExportMode.ByBookChapter) as ExportOutcome.Exported
        assertTrue(exported.doc.markdown.contains(">> 回复：跟帖一"))
        assertTrue(exported.doc.markdown.contains(">> 回复：跟帖二"))
        assertTrue(exported.doc.markdown.contains("> 原文："))
    }

    @Test
    fun `章锚渲染成人话书名 · 第三章`() {
        // 红点：序号未翻中文、章标题被序号覆盖、书名未加粗，锚点串断言会红。
        val annotations = listOf(
            entry(chapterIndex = 2, chapterTitle = "", excerpt = "无标题章"),
            entry(chapterIndex = 0, chapterTitle = "黛玉葬花", excerpt = "有标题章"),
        )
        val exported = AnnotationExport.export(annotations, ExportMode.ByBookChapter) as ExportOutcome.Exported
        assertTrue(exported.doc.markdown.contains("**红楼梦** · 第三章"))
        assertTrue(exported.doc.markdown.contains("**红楼梦** · 黛玉葬花"))
    }

    @Test
    fun `超过条目上限按段落分片并带分片序号`() {
        // 红点：未分片 / 分片条数错 / 分片序号从 0 起始，chunks 断言会红。
        val annotations = (1..25).map { i ->
            entry(excerpt = "片段 $i", timestamp = i.toLong())
        }
        val exported = AnnotationExport.export(annotations, ExportMode.ByTimeDesc) as ExportOutcome.Exported
        assertEquals(2, exported.chunks.size)
        assertEquals(1, exported.chunks.first().index)
        assertEquals(2, exported.chunks.last().index)
        assertEquals(2, exported.chunks.last().total)
        assertEquals(20, exported.chunks.first().entryCount)
        assertEquals(5, exported.chunks.last().entryCount)
        assertTrue(exported.chunks.last().markdown.startsWith("分片 2/2"))
    }

    @Test
    fun `批注列表为空落数据不足`() {
        // 红点：空列表被静默导出空文档，类型断言会红。
        val outcome = AnnotationExport.export(emptyList(), ExportMode.ByBookChapter)
        val insufficient = outcome as ExportOutcome.InsufficientData
        assertTrue(insufficient.reason.isNotBlank())
    }

    @Test
    fun `组织方式未知落数据不足`() {
        // 红点：null 口径被默认兜底成某一种方式，类型断言会红。
        val annotations = listOf(entry())
        val outcome = AnnotationExport.export(annotations, null)
        assertEquals(true, outcome is ExportOutcome.InsufficientData)
        assertNull(AnnotationExport.modeForKey("并不存在的口径"))
    }

    @Test
    fun `书名为空白落数据不足`() {
        // 红点：空书名被默认成匿名书继续导出，类型断言会红。
        val annotations = listOf(entry(book = "   "))
        val outcome = AnnotationExport.export(annotations, ExportMode.ByBookChapter)
        assertEquals(true, outcome is ExportOutcome.InsufficientData)
        assertTrue((outcome as ExportOutcome.InsufficientData).reason.contains("书名"))
    }

    @Test
    fun `标签缺失归入未分类兜底不丢弃条目`() {
        // 红点：空标签条目被丢弃 / 未挂兜底标签，条数与兜底标签断言会红。
        val annotations = listOf(entry(tags = emptyList()))
        val exported = AnnotationExport.export(annotations, ExportMode.ByTag) as ExportOutcome.Exported
        assertEquals(1, exported.doc.entries.size)
        assertEquals(1, exported.doc.untaggedCount)
        assertTrue(exported.doc.markdown.contains("#未分类"))
    }

    @Test
    fun `同一输入两次导出结果确定一致`() {
        // 红点：排序 / 分组依赖不稳定次序，两次 markdown 不一致断言会红。
        val annotations = listOf(
            entry(excerpt = "片段甲", timestamp = 2_000L, tags = listOf("诗词")),
            entry(excerpt = "片段乙", timestamp = 1_000L, tags = listOf("人物")),
            entry(excerpt = "片段丙", timestamp = 3_000L, tags = listOf("诗词")),
        )
        val first = AnnotationExport.export(annotations, ExportMode.ByTag) as ExportOutcome.Exported
        val second = AnnotationExport.export(annotations, ExportMode.ByTag) as ExportOutcome.Exported
        assertEquals(first.doc.markdown, second.doc.markdown)
        assertEquals(first.doc.entries.map { it.excerpt }, second.doc.entries.map { it.excerpt })
    }

    @Test
    fun `Markdown 特殊字符被转义不破格式`() {
        // 红点：特殊字符未转义被解析成加粗 / 链接 / 代码段，转义串或裸标记断言会红。
        val raw = "*花* [红楼] `诗` _词_"
        val annotations = listOf(entry(excerpt = raw))
        val exported = AnnotationExport.export(annotations, ExportMode.ByBookChapter) as ExportOutcome.Exported
        val markdown = exported.doc.markdown
        assertTrue(markdown.contains("\\*花\\*"))
        assertTrue(markdown.contains("\\[红楼\\]"))
        assertTrue(markdown.contains("\\`诗\\`"))
        assertFalse(markdown.contains("[红楼]"))
    }

    @Test
    fun `摘录超上限落截断态原文不被静默裁字`() {
        // 红点：超限摘录被静默截短继续导出，类型 / 有效条目断言会红。
        val longExcerpt = "字".repeat(AnnotationExport.MAX_EXCERPT_CHARS + 1)
        val annotations = listOf(
            entry(excerpt = longExcerpt),
            entry(excerpt = "正常片段", timestamp = 2_000L),
        )
        val outcome = AnnotationExport.export(annotations, ExportMode.ByBookChapter)
        val truncated = outcome as ExportOutcome.Truncated
        assertEquals(1, truncated.doc.entries.size)
        assertEquals("正常片段", truncated.doc.entries.first().excerpt)
        assertTrue(truncated.reason.contains("字上限"))
    }

    @Test
    fun `去重组段保留首末时间与批注并集`() {
        // 红点：首末时间取错、批注并集丢失，MergedEntry 字段断言会红。
        val annotations = listOf(
            entry(excerpt = "同段", note = "早批", replies = listOf("回一"), timestamp = 1_000L),
            entry(excerpt = "同段", note = "晚批", replies = listOf("回二"), timestamp = 4_000L),
            entry(excerpt = "同段", note = "中批", replies = emptyList(), timestamp = 2_000L),
        )
        val deduped = AnnotationExport.export(annotations, ExportMode.ByTimeDesc)
            as ExportOutcome.Deduplicated
        val merged: MergedEntry = deduped.merged.single()
        assertEquals(3, merged.occurrenceCount)
        assertEquals(1_000L, merged.firstTimestamp)
        assertEquals(4_000L, merged.lastTimestamp)
        assertEquals(listOf("早批", "中批", "晚批"), merged.notes)
        assertEquals(listOf("回一", "回二"), deduped.doc.entries.first().replies)
    }
}

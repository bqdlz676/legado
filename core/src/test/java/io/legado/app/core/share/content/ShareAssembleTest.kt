package io.legado.app.core.share.content

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [ShareAssemble] / [ShareContent] / [ShareCite] / [ShareKind] 单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：多段装配顺序与空行口径、批注另起段、超限分片与续块标题、
 * 出处首条摘录回落、缺字段不出空行、空内容拒绝；每条用例标注「改坏哪条生产规则会让它红」。
 */
class ShareAssembleTest {

    /** 夹具快捷构造摘录；默认《红楼梦》第三章「第三回」，进度「第 12 页 / 共 40 页」。 */
    private fun excerpt(
        book: String = "红楼梦",
        chapterIndex: Int = 2,
        chapterTitle: String = "第三回",
        text: String = "花谢花飞花满天",
        note: String = "葬花吟起",
        progress: String = "第 12 页 / 共 40 页",
    ): ShareAssemble.Excerpt = ShareAssemble.Excerpt(
        bookTitle = book,
        chapterIndex = chapterIndex,
        chapterTitle = chapterTitle,
        excerpt = text,
        note = note,
        progressLabel = progress,
    )

    @Test
    fun `单条摘录装配出单块 段落含摘录与批注两段`() {
        val outcome = ShareAssemble.assemble(
            excerpts = listOf(excerpt(note = "林黛玉作")),
            title = "读书笔记",
            signature = "落文读者",
        )
        assertTrue(outcome is ShareAssemble.AssembleOutcome.Assembled)
        val assembled = outcome as ShareAssemble.AssembleOutcome.Assembled
        assertEquals(1, assembled.chunks.size)
        val content = assembled.content
        assertEquals("读书笔记", content.title)
        assertEquals(listOf("花谢花飞花满天", "批注：林黛玉作"), content.paragraphs)
        assertEquals("落文读者", content.signature)
    }

    @Test
    fun `多段装配保持入参顺序 段间不在段落表内留空串`() {
        val outcome = ShareAssemble.assemble(
            excerpts = listOf(
                excerpt(text = "第一段", note = ""),
                excerpt(text = "第二段", note = ""),
                excerpt(text = "第三段", note = ""),
            ),
            title = "",
            signature = "",
        )
        val assembled = outcome as ShareAssemble.AssembleOutcome.Assembled
        assertEquals(listOf("第一段", "第二段", "第三段"), assembled.content.paragraphs)
        assertFalse(assembled.content.paragraphs.contains(""))
    }

    @Test
    fun `出处行取首条摘录 书名章节进度三段齐全`() {
        val outcome = ShareAssemble.assemble(
            excerpts = listOf(excerpt(book = "红楼梦", chapterTitle = "第三回", progress = "62%")),
            title = "",
            signature = "",
        )
        val assembled = outcome as ShareAssemble.AssembleOutcome.Assembled
        assertEquals("《红楼梦》 · 第三回 · 62%", assembled.content.cite)
    }

    @Test
    fun `摘录数为 0 拒绝装配`() {
        val outcome = ShareAssemble.assemble(emptyList(), title = "", signature = "")
        assertTrue(outcome is ShareAssemble.AssembleOutcome.Rejected)
        assertTrue((outcome as ShareAssemble.AssembleOutcome.Rejected).reason.isNotBlank())
    }

    @Test
    fun `摘录批注全空白拒绝装配 不产空内容`() {
        val outcome = ShareAssemble.assemble(
            excerpts = listOf(excerpt(text = "   ", note = "  ")),
            title = "",
            signature = "",
        )
        assertTrue(outcome is ShareAssemble.AssembleOutcome.Rejected)
    }

    @Test
    fun `超上限按段落切成多块 每块字数不超上限`() {
        val outcome = ShareAssemble.assemble(
            excerpts = listOf(
                excerpt(text = "一二三四五六", note = ""),
                excerpt(text = "七八九十十一十二", note = ""),
            ),
            title = "长文",
            signature = "落款",
            maxChars = 10,
        )
        val assembled = outcome as ShareAssemble.AssembleOutcome.Assembled
        assertTrue(assembled.chunks.size >= 2)
        assembled.chunks.forEach { chunk ->
            assertTrue(chunk.charCount <= 10)
        }
    }

    @Test
    fun `续块标题带续号 首块挂出处 末块挂落款`() {
        val outcome = ShareAssemble.assemble(
            excerpts = listOf(
                excerpt(text = "一二三四五六", note = ""),
                excerpt(text = "七八九十十一十二", note = ""),
            ),
            title = "长文",
            signature = "落款",
            maxChars = 10,
        )
        val chunks = (outcome as ShareAssemble.AssembleOutcome.Assembled).chunks
        assertEquals("长文", chunks.first().title)
        assertTrue(chunks.last().title.contains("续"))
        assertTrue(chunks.first().cite.isNotBlank())
        assertEquals("", chunks.last().cite)
        assertEquals("落款", chunks.last().signature)
        assertEquals("", chunks.first().signature)
    }

    @Test
    fun `出处缺书名省略书名段 不留悬挂分隔符`() {
        val cite = ShareCite.render(
            bookTitle = "  ",
            chapterIndex = 2,
            chapterTitle = "第三回",
            progressLabel = "62%",
        )
        assertEquals("第三回 · 62%", cite)
    }

    @Test
    fun `出处缺章标题按序号兜底第三章`() {
        val cite = ShareCite.render(
            bookTitle = "红楼梦",
            chapterIndex = 2,
            chapterTitle = "",
            progressLabel = "",
        )
        assertEquals("《红楼梦》 · 第三章", cite)
    }

    @Test
    fun `出处缺进度省略进度段 三段全缺返回空串`() {
        assertEquals("《红楼梦》 · 第三回", ShareCite.render("红楼梦", 2, "第三回", "  "))
        assertEquals("", ShareCite.render(" ", -1, "", ""))
    }

    @Test
    fun `内容结构体不可变 字数统计不含标题出处落款`() {
        val content = ShareContent(
            title = "标题",
            paragraphs = listOf("甲乙", "丙丁戊"),
            cite = "出处",
            signature = "落款",
        )
        assertEquals(5, content.charCount)
        assertFalse(content.isEmpty)
        assertEquals(listOf("甲乙", "丙丁戊"), content.paragraphsCopy())
    }

    @Test
    fun `分享形态四类齐全 顺序固定`() {
        assertEquals(4, ShareKind.entries.size)
        assertEquals(ShareKind.PlainText, ShareKind.entries[0])
        assertEquals(ShareKind.LongImage, ShareKind.entries[1])
        assertEquals(ShareKind.Grid, ShareKind.entries[2])
        assertEquals(ShareKind.Card, ShareKind.entries[3])
    }
}

package io.legado.app.core.library

import io.legado.app.core.library.model.BookMeta
import io.legado.app.core.library.model.BookStatus
import io.legado.app.core.library.model.BookSourceRef
import io.legado.app.core.library.model.ChapterMeta
import io.legado.app.core.library.model.LibraryCounters
import io.legado.app.core.library.model.ordered
import io.legado.app.core.library.model.rank
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * model 包纯函数单测（纯 JVM，只用 org.junit，禁 kotlin.test）。
 *
 * 断言回源生产件 KDoc 口径：sanitized 边界兜底、ordered 去重保序、rank 三级排序、
 * counters 结合律与单位元。每条用例标注「改坏哪条生产规则会让它红」。
 */
class LibraryModelTest {

    /** 造一本书：字段可覆盖，默认走合法口径。 */
    private fun meta(
        id: String = "b1",
        title: String = "书名",
        author: String = "作者",
        source: String = "http://example.com",
        words: Int = 100,
        chapters: Int = 3,
        status: BookStatus = BookStatus.Unknown,
    ) = BookMeta(id, title, author, source, "", words, chapters, 0L, status)

    // ---------- sanitized 边界 ----------

    @Test
    fun `sanitized 负字数归 0`() {
        // 红点：负值未钳位，汇总字数会被拖成负区间。
        assertEquals(0, meta(words = -50).sanitized().wordCount)
    }

    @Test
    fun `sanitized 负章数归 0`() {
        // 红点：负章数原样透出，目录计数口径红。
        assertEquals(0, meta(chapters = -7).sanitized().chapterCount)
    }

    @Test
    fun `sanitized 空标题兜底未命名`() {
        // 红点：空标题原样留空，清单首列空白。
        assertEquals("未命名", meta(title = "").sanitized().title)
    }

    @Test
    fun `sanitized 纯空白标题兜底未命名`() {
        // 红点：只判 isEmpty 未判空白，全角/空格标题会漏兜底。
        assertEquals("未命名", meta(title = "  　").sanitized().title)
    }

    @Test
    fun `sanitized 非空标题保留原文`() {
        // 红点：归一化误伤正常标题，去首尾空白之外再改写原文。
        val original = "  暗夜行路  "
        assertEquals(original.trim(), meta(title = original).sanitized().title)
    }

    @Test
    fun `sanitized 非负数值原样保留`() {
        // 红点：把 0 或正常值误钳位，字数章数被改小。
        val clean = meta(words = 0, chapters = 0).sanitized()
        assertEquals(0, clean.wordCount)
        assertEquals(0, clean.chapterCount)
    }

    @Test
    fun `sanitized 未知状态原样保留不猜测改判`() {
        // 红点：Unknown 被兜底成 Ongoing 之类，状态统计失真。
        assertEquals(BookStatus.Unknown, meta(status = BookStatus.Unknown).sanitized().status)
    }

    // ---------- ordered 章节排序 ----------

    @Test
    fun `ordered 按章节序号升序输出`() {
        // 红点：排序键换成标题或倒序，章节顺序错位。
        val list = listOf(
            ChapterMeta(3, "第三章", "u3", 30),
            ChapterMeta(1, "第一章", "u1", 10),
            ChapterMeta(2, "第二章", "u2", 20),
        )
        assertEquals(listOf(1, 2, 3), ordered(list).map { it.index })
    }

    @Test
    fun `ordered 重复序号保留先出现者`() {
        // 红点：后到同序号覆盖先到项，标题/URL 被换。
        val list = listOf(
            ChapterMeta(1, "先到", "first", 10),
            ChapterMeta(1, "后到", "second", 20),
            ChapterMeta(2, "第二章", "u2", 20),
        )
        val result = ordered(list)
        assertEquals(2, result.size)
        assertEquals("先到", result.first().title)
        assertEquals("first", result.first().url)
    }

    @Test
    fun `ordered 空清单返回空清单`() {
        // 红点：空输入落异常或返回 null。
        assertEquals(emptyList<ChapterMeta>(), ordered(emptyList()))
    }

    @Test
    fun `ordered 不修改入参清单`() {
        // 红点：件内就地排序/去重，调用方原清单被改序。
        val list = mutableListOf(ChapterMeta(2, "二", "u2", 20), ChapterMeta(1, "一", "u1", 10))
        val snapshot = list.toList()
        ordered(list)
        assertEquals(snapshot, list.toList())
    }

    // ---------- rank 书源排序 ----------

    @Test
    fun `rank 启用源排在停用源之前`() {
        // 红点：启用判定接反，停用源顶到前面。
        val list = listOf(
            BookSourceRef("s2", "停用源", "http://b", false, 1),
            BookSourceRef("s1", "启用源", "http://a", true, 5),
        )
        assertEquals(listOf("s1", "s2"), rank(list).map { it.id })
    }

    @Test
    fun `rank 同启用状态按权重升序`() {
        // 红点：权重倒序，小权重排后。
        val list = listOf(
            BookSourceRef("b", "源B", "http://b", true, 9),
            BookSourceRef("a", "源A", "http://a", true, 2),
            BookSourceRef("c", "源C", "http://c", true, 5),
        )
        assertEquals(listOf("a", "c", "b"), rank(list).map { it.id })
    }

    @Test
    fun `rank 同权重按 id 升序兜底保证确定`() {
        // 红点：同权重退化为哈希迭代序，并列项先后随机翻转。
        val list = listOf(
            BookSourceRef("zb", "源B", "http://b", true, 3),
            BookSourceRef("aa", "源A", "http://a", true, 3),
            BookSourceRef("mc", "源C", "http://c", true, 3),
        )
        assertEquals(listOf("aa", "mc", "zb"), rank(list).map { it.id })
    }

    // ---------- counters 单体 ----------

    @Test
    fun `counters bump 三分量各自累加`() {
        // 红点：某一分量漏加，快照与预期不符。
        val c = LibraryCounters.ZERO.bump(books = 2, chapters = 9, words = 300L)
        assertEquals(LibraryCounters(2, 9, 300L), c)
    }

    @Test
    fun `counters 满足结合律分片归并终值一致`() {
        // 红点：合并非结合（如带截断/顺序敏感状态），两种归并括号结果不等。
        val a = LibraryCounters(1, 2, 3L)
        val b = LibraryCounters(4, 5, 6L)
        val c = LibraryCounters(7, 8, 9L)
        val left = (a.merge(b)).merge(c)
        val right = a.merge(b.merge(c))
        assertEquals(left, right)
    }

    @Test
    fun `counters ZERO 为单位元`() {
        // 红点：单位元分量不为 0，merge 后原值被抬升。
        val c = LibraryCounters(3, 4, 5L)
        assertEquals(c, c.merge(LibraryCounters.ZERO))
    }

    @Test
    fun `counters snapshot 不随后续 bump 改变`() {
        // 红点：快照返回可变引用，后续累加污染已上报快照。
        val base = LibraryCounters(1, 1, 1L)
        val snap = base.snapshot()
        base.bump(1, 1, 1L)
        assertEquals(LibraryCounters(1, 1, 1L), snap)
    }

    @Test
    fun `counters merge 不修改两侧入参`() {
        // 红点：件内就地改分量，调用方原值被消耗。
        val a = LibraryCounters(1, 2, 3L)
        val b = LibraryCounters(4, 5, 6L)
        a.merge(b)
        assertEquals(LibraryCounters(1, 2, 3L), a)
        assertEquals(LibraryCounters(4, 5, 6L), b)
    }

    @Test
    fun `rank 同输入两次排序逐序一致`() {
        // 红点：结论依赖哈希迭代序，两次返回顺序不等。
        val list = listOf(
            BookSourceRef("s2", "停用源", "http://b", false, 1),
            BookSourceRef("s1", "启用源", "http://a", true, 5),
        )
        assertEquals(rank(list), rank(list))
    }
}

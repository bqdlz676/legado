package io.legado.app.core.library

import io.legado.app.core.library.model.BookMeta
import io.legado.app.core.library.model.BookSourceRef
import io.legado.app.core.library.model.BookStatus
import io.legado.app.core.library.model.ChapterMeta
import io.legado.app.core.library.validate.detectBroken
import io.legado.app.core.library.validate.findDuplicates
import io.legado.app.core.library.validate.SourceVerdict
import io.legado.app.core.library.validate.detectBroken
import io.legado.app.core.library.validate.findDuplicates
import io.legado.app.core.library.validate.validate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * validate 包单测（纯 JVM，只用 org.junit，禁 kotlin.test）。
 *
 * 断言回源生产件 KDoc 口径：URL 协议前缀、身份非空、权重区间、规模上限理由可读、
 * 重复归一化（全角半角 / 空白 / 大小写）、断链三判与确定性输出。
 * 两个顶层 `validate` 按入参类型重载解析：书源引用走书源规则，书籍元数据走书籍规则。
 */
class LibraryValidateTest {

    private fun ref(
        id: String = "s1",
        name: String = "书源",
        url: String = "https://example.com",
        enabled: Boolean = true,
        priority: Int = 5,
    ) = BookSourceRef(id, name, url, enabled, priority)

    private fun book(
        id: String = "b1",
        title: String = "书名",
        author: String = "作者",
        source: String = "https://example.com",
        words: Int = 100,
        chapters: Int = 3,
    ) = BookMeta(id, title, author, source, "", words, chapters, 0L, BookStatus.Unknown)

    private fun reasonsOf(verdict: SourceVerdict): List<String> =
        (verdict as SourceVerdict.Reject).reasons

    // ---------- 书源校验 ----------

    @Test
    fun `http 协议前缀通过`() {
        // 红点：http 被误判非合规协议。
        assertEquals(SourceVerdict.Ok, validate(ref(url = "http://a.com")))
    }

    @Test
    fun `https 协议前缀通过`() {
        assertEquals(SourceVerdict.Ok, validate(ref(url = "https://a.com")))
    }

    @Test
    fun `ftp 协议被驳回并给出协议理由`() {
        // 红点：非 http/https 前缀漏拦，或驳回理由不含协议提示。
        val verdict = validate(ref(url = "ftp://a.com"))
        assertTrue(verdict is SourceVerdict.Reject)
        assertTrue(reasonsOf(verdict).any { it.contains("http") })
    }

    @Test
    fun `空书源 id 驳回`() {
        val verdict = validate(ref(id = "  "))
        assertTrue(verdict is SourceVerdict.Reject)
        assertTrue(reasonsOf(verdict).any { it.contains("id") })
    }

    @Test
    fun `空书源名称驳回`() {
        val verdict = validate(ref(name = ""))
        assertTrue(verdict is SourceVerdict.Reject)
        assertTrue(reasonsOf(verdict).any { it.contains("名称") })
    }

    @Test
    fun `权重负一驳回`() {
        val verdict = validate(ref(priority = -1))
        assertTrue(verdict is SourceVerdict.Reject)
        assertTrue(reasonsOf(verdict).any { it.contains("权重") })
    }

    @Test
    fun `权重一百驳回`() {
        val verdict = validate(ref(priority = 100))
        assertTrue(verdict is SourceVerdict.Reject)
    }

    @Test
    fun `权重边界零与九十九通过`() {
        // 红点：闭区间写成开区间，边界值被误驳。
        assertEquals(SourceVerdict.Ok, validate(ref(priority = 0)))
        assertEquals(SourceVerdict.Ok, validate(ref(priority = 99)))
    }

    @Test
    fun `全部规则通过落 Ok`() {
        assertEquals(SourceVerdict.Ok, validate(ref()))
    }

    // ---------- 书籍校验 ----------

    @Test
    fun `书籍标题为空驳回`() {
        val verdict = validate(book(title = ""))
        assertTrue(verdict is SourceVerdict.Reject)
        assertTrue(reasonsOf(verdict).any { it.contains("标题") })
    }

    @Test
    fun `书籍来源为空驳回`() {
        val verdict = validate(book(source = "　"))
        assertTrue(verdict is SourceVerdict.Reject)
        assertTrue(reasonsOf(verdict).any { it.contains("来源") })
    }

    @Test
    fun `章数超十万驳回且理由可读`() {
        val verdict = validate(book(chapters = 100_001))
        assertTrue(verdict is SourceVerdict.Reject)
        val reason = reasonsOf(verdict).first { it.contains("章节数") }
        assertTrue(reason.contains("100000"))
    }

    @Test
    fun `字数超五千万驳回且理由可读`() {
        val verdict = validate(book(words = 50_000_001))
        assertTrue(verdict is SourceVerdict.Reject)
        assertTrue(reasonsOf(verdict).any { it.contains("字数") })
    }

    @Test
    fun `章数等于十万边界通过`() {
        // 红点：上限写成开区间，恰好在 100000 的合法目录被误驳。
        assertEquals(SourceVerdict.Ok, validate(book(chapters = 100_000)))
    }

    @Test
    fun `字数等于五千万边界通过`() {
        assertEquals(SourceVerdict.Ok, validate(book(words = 50_000_000)))
    }

    @Test
    fun `合法书籍落 Ok`() {
        assertEquals(SourceVerdict.Ok, validate(book()))
    }

    // ---------- 重复归并 ----------

    @Test
    fun `重复归并忽略英文大小写`() {
        // 红点：未小写归一，Dream 与 dream 被拆两组。
        val books = listOf(
            book(id = "b1", title = "Dream", author = "Xueqin"),
            book(id = "b2", title = "dream", author = "xueqin"),
        )
        val dup = findDuplicates(books)
        assertEquals(1, dup.size)
        assertEquals(listOf("b1", "b2"), dup.values.first())
    }

    @Test
    fun `全角字母数字折半角后判为重复`() {
        // 红点：不处理全角，ＡＢＣ 与 ABC 漏判重复。
        val books = listOf(
            book(id = "b1", title = "ＡＢＣ", author = "曹"),
            book(id = "b2", title = "ABC", author = "曹"),
        )
        assertEquals(1, findDuplicates(books).size)
    }

    @Test
    fun `空白差异归一后判为重复`() {
        // 红点：未去空白，带空格书名拆两组。
        val books = listOf(
            book(id = "b1", title = " 冬 梅 ", author = "鲁"),
            book(id = "b2", title = "冬梅", author = "鲁"),
        )
        assertEquals(1, findDuplicates(books).size)
    }

    @Test
    fun `不重复的书不进重复清单`() {
        val books = listOf(
            book(id = "b1", title = "甲", author = "作者A"),
            book(id = "b2", title = "乙", author = "作者B"),
        )
        assertTrue(findDuplicates(books).isEmpty())
    }

    // ---------- 断链三判 ----------

    @Test
    fun `无章节条目判为断链`() {
        val books = listOf(book(id = "b1"))
        assertEquals(listOf("b1"), detectBroken(books, emptyMap()))
    }

    @Test
    fun `章节全空标题判为断链`() {
        val books = listOf(book(id = "b1"))
        val chaps = mapOf(
            "b1" to listOf(ChapterMeta(0, "  ", "u1", 0), ChapterMeta(1, "", "u2", 0)),
        )
        assertEquals(listOf("b1"), detectBroken(books, chaps))
    }

    @Test
    fun `来源为空判为断链`() {
        val books = listOf(book(id = "b1", source = ""))
        val chaps = mapOf("b1" to listOf(ChapterMeta(0, "第一章", "u1", 10)))
        assertEquals(listOf("b1"), detectBroken(books, chaps))
    }

    @Test
    fun `章节齐全且来源正常不断链`() {
        val books = listOf(book(id = "b1"))
        val chaps = mapOf("b1" to listOf(ChapterMeta(0, "第一章", "u1", 10)))
        assertTrue(detectBroken(books, chaps).isEmpty())
    }

    @Test
    fun `断链清单按 id 升序输出`() {
        // 红点：输出依赖入参或哈希迭代序，两次顺序不等。
        val books = listOf(book(id = "z9"), book(id = "a1"), book(id = "m4"))
        val chaps = emptyMap<String, List<ChapterMeta>>()
        assertEquals(listOf("a1", "m4", "z9"), detectBroken(books, chaps))
    }
}

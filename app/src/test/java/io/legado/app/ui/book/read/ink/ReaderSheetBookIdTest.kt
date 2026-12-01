package io.legado.app.ui.book.read.ink

import io.legado.app.ui.book.read.page.ReaderDetailKind
import io.legado.app.ui.book.read.page.ReaderDetailRequest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Q-843 bookId 兜底注入规则单测（纯 JVM，JUnit4；不引 Android 类型）。
 *
 * 规则（生产件同包 [withBookIdFallback]）：
 *  - bookId 为 null + bookUrl 非空 → 结果 bookId 等于该 bookUrl；
 *  - bookId 为空白串 + bookUrl 非空 → 空白被 bookUrl 覆盖；
 *  - bookId 已有非空值 → 原样保留，不覆盖；
 *  - bookUrl 为 null 或纯空白 → bookId 保持原值（含 null），不写入空串。
 */
class ReaderSheetBookIdTest {

    private fun req(bookId: String?): ReaderDetailRequest =
        ReaderDetailRequest(kind = ReaderDetailKind.PERSON, token = "孔子", bookId = bookId)

    @Test
    fun `bookId 为 null 且 bookUrl 非空 注入为当前书 bookUrl`() {
        val result = withBookIdFallback(req(bookId = null), "https://legado.local/book/lugu")
        assertEquals("https://legado.local/book/lugu", result.bookId)
    }

    @Test
    fun `bookId 为空白串且 bookUrl 非空 覆盖为 bookUrl`() {
        val result = withBookIdFallback(req(bookId = "  "), "https://legado.local/book/lugu")
        assertEquals("https://legado.local/book/lugu", result.bookId)
    }

    @Test
    fun `bookId 已有非空值 原样保留不覆盖`() {
        val result = withBookIdFallback(
            req(bookId = "https://legado.local/book/other"),
            "https://legado.local/book/lugu",
        )
        assertEquals("https://legado.local/book/other", result.bookId)
    }

    @Test
    fun `bookUrl 为 null bookId 保持 null 不写入空串`() {
        val result = withBookIdFallback(req(bookId = null), null)
        assertNull(result.bookId)
    }

    @Test
    fun `bookUrl 为纯空白 bookId 保持 null 不写入空串`() {
        val result = withBookIdFallback(req(bookId = null), "   ")
        assertNull(result.bookId)
    }
}

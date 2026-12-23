package io.legado.app.core.i18n.text

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [TextKeyNormalizer] / [TextKeyValidator] / [TextKeyLengthGuard] / [TextKeyHierarchy] 单测。
 * 纯 JVM，只用 org.junit；每条用例标注「改坏哪条生产规则会让它红」，断言给固定值。
 */
class TextKeyTest {

    /** 1. 规范点分键原样归一：段数 / 首末段与原文一致。 */
    @Test
    fun normalizePlainDottedKey() {
        val result = TextKeyNormalizer.normalize("book.chapter.title")
        assertEquals("book.chapter.title", result.canonical)
        assertEquals(3, result.segments.size)
        assertEquals("title", result.segments.last())
    }

    /** 2. 下划线 / 斜杠 / 空格 / 连字符全部折叠为单点分隔。 */
    @Test
    fun normalizeSeparatorsCollapsed() {
        val result = TextKeyNormalizer.normalize("book_chapter/title sub-tag")
        assertEquals("book.chapter.title.sub.tag", result.canonical)
    }

    /** 3. 首尾点与连续点剥离折叠，不出空段。 */
    @Test
    fun normalizeEdgeDotsStripped() {
        val result = TextKeyNormalizer.normalize(".book..chapter.")
        assertEquals("book.chapter", result.canonical)
        assertEquals(listOf("book", "chapter"), result.segments)
    }

    /** 4. 空串归一落 INVALID，canonical 与 segments 均为空。 */
    @Test
    fun normalizeEmptyInvalid() {
        val result = TextKeyNormalizer.normalize("")
        assertEquals(TextKeyNormalizer.Mark.INVALID, result.mark)
        assertEquals("", result.canonical)
    }

    /** 5. 纯空白串同样落 INVALID，不猜默认键名。 */
    @Test
    fun normalizeBlankInvalid() {
        val result = TextKeyNormalizer.normalize("   \t ")
        assertEquals(TextKeyNormalizer.Mark.INVALID, result.mark)
    }

    /** 6. 全合法字符校验落 VALID，canonical 逐字保留。 */
    @Test
    fun validatorAllLegal() {
        val result = TextKeyValidator.validate("book.chapter_1")
        assertEquals(TextKeyValidator.Status.VALID, result.status)
        assertEquals("book.chapter_1", result.canonical)
    }

    /** 7. 非法字符（空格）替换为连字符，SANITIZED 并留痕非法字符。 */
    @Test
    fun validatorIllegalSanitized() {
        val result = TextKeyValidator.validate("a 1b")
        assertEquals(TextKeyValidator.Status.SANITIZED, result.status)
        assertTrue(result.illegalChars.contains(" "))
        assertEquals("a-1b", result.canonical)
    }

    /** 8. 仅由非法字符构成的串兜底后为空，落 INVALID。 */
    @Test
    fun validatorOnlyIllegalInvalid() {
        val result = TextKeyValidator.validate("@@@")
        assertEquals(TextKeyValidator.Status.INVALID, result.status)
        assertEquals("", result.canonical)
    }

    /** 9. 短键长度合规落 OK。 */
    @Test
    fun lengthReportOk() {
        val report = TextKeyLengthGuard.report("book.chapter")
        assertEquals(TextKeyLengthGuard.Mark.OK, report.mark)
    }

    /** 10. 全长超 64 落 CLAMPED，原因留痕全长超限。 */
    @Test
    fun lengthReportOverTotalClamped() {
        val longKey = "a".repeat(70)
        val report = TextKeyLengthGuard.report(longKey)
        assertEquals(TextKeyLengthGuard.Mark.CLAMPED, report.mark)
        assertTrue(report.reason.contains("全长"))
    }

    /** 11. 超长截断在完整段边界收口，不截出半段。 */
    @Test
    fun trimToLimitBoundary() {
        val trimmed = TextKeyLengthGuard.trimToLimit("aaa.bbb.ccc", maxTotal = 8)
        assertEquals(TextKeyLengthGuard.Mark.CLAMPED, trimmed.mark)
        assertEquals("aaa.bbb", trimmed.key)
    }

    /** 12. 层级拆分：深度、首段、末段、父键分别正确。 */
    @Test
    fun hierarchyParse() {
        val hierarchy = TextKeyHierarchy.parse("book.chapter.title")
        assertEquals(3, hierarchy.depth)
        assertEquals("book", hierarchy.first)
        assertEquals("title", hierarchy.last)
        assertEquals("book.chapter", hierarchy.parent)
    }

    /** 13. 父子归属：直系子孙为 true，同级兄弟不为 true。 */
    @Test
    fun isChildOf() {
        assertTrue(TextKeyHierarchy.isChildOf("book.chapter.title", "book.chapter"))
        assertTrue(!TextKeyHierarchy.isChildOf("book.other.title", "book.chapter"))
    }
}

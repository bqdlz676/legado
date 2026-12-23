package io.legado.app.core.importx

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * NAV-IMPORT-01 外部导入兜底内核测试。
 * 断言：文本/图片受理；图片入手动录入不假 OCR；不支持格式给原因与替代；失效深链出说明页不白屏。
 * 纯 JVM。
 */
class ImportFallbackTest {

    @Test
    fun `text share accepted`() {
        val outcome = ImportFallbackPolicy.classify(ImportKind.TEXT, null, null)
        assertTrue(outcome.accepted)
        assertFalse(outcome.manualEntrySuggested)
    }

    @Test
    fun `image share queues manual entry without fake ocr`() {
        val outcome = ImportFallbackPolicy.classify(ImportKind.IMAGE, "cover.jpg", null)
        assertTrue(outcome.accepted)
        assertTrue(outcome.manualEntrySuggested)
        assertTrue(outcome.noticeCopy.isNotBlank())
    }

    @Test
    fun `unsupported book format rejected with alternative`() {
        val outcome = ImportFallbackPolicy.classify(ImportKind.BOOK_FILE, "book.xyz", null)
        assertFalse(outcome.accepted)
        assertTrue(outcome.manualEntrySuggested)
        assertTrue(outcome.unsupportedReason!!.isNotBlank())
    }

    @Test
    fun `supported book format accepted`() {
        val outcome = ImportFallbackPolicy.classify(ImportKind.BOOK_FILE, "novel.epub", null)
        assertTrue(outcome.accepted)
    }

    @Test
    fun `invalid deep link produces notice page`() {
        val outcome = ImportFallbackPolicy.classify(ImportKind.DEEP_LINK, null, "https://example.com/x")
        assertFalse(outcome.accepted)
        val notice = ImportFallbackPolicy.invalidLinkNotice("https://example.com/x")
        assertTrue(notice.actionCopy.isNotBlank())
        assertTrue(notice.reason.isNotBlank())
    }

    @Test
    fun `valid deep link accepted`() {
        val outcome = ImportFallbackPolicy.classify(ImportKind.DEEP_LINK, null, "legado://book/1")
        assertTrue(outcome.accepted)
    }
}

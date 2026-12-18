package io.legado.app.core.importing

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [IngestPipeline] 与 [DeepLinkResolver] 外部导入内核单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源 NAV-IMPORT-01 口径：text/plain 与 image/* 两类分享均能落库；
 * 失效链接出说明页不白屏；识别失败给手动录入入口；格式不支持给可行动提示；
 * 空输入不崩；写入失败回滚不崩；重复内容去重/标记；失败三要素非空。
 */
class ImportingKernelTest {

    /** 固定识别文本的 OCR 桩：返回构造时给定文本，失败给 null。 */
    private class StubOcr(private val text: String?) : OcrRecognizer {
        override fun recognize(envelope: ImportEnvelope): String? = text
    }

    /** 测试注册表：一条应用内深链命中。 */
    private fun registry(): InMemoryDeepLinkRegistry = InMemoryDeepLinkRegistry(
        mapOf("legado://book/123" to DeepLinkTarget("book/123", "红楼梦")),
    )

    /** text/plain 分享落库：记录写入内存端口，类型为 TEXT。 */
    @Test
    fun textPlain_sharedIngestsToStorage() {
        val storage = InMemoryImportStorage()
        val envelope = ImportEnvelope(
            mimeType = "text/plain",
            text = "红楼梦　曹雪芹",
            sourceApp = "某阅读",
        )
        val result = IngestPipeline.ingest(envelope, storage)
        assertTrue(result is ImportResult.Success)
        val record = (result as ImportResult.Success).record
        assertEquals(ImportKind.TEXT, record.kind)
        assertEquals("红楼梦　曹雪芹", record.title)
        assertFalse(record.duplicated)
        assertEquals(1, storage.snapshot().size)
    }

    /** image/* 分享落库：注入识别桩，OCR 文本进入记录并落库。 */
    @Test
    fun imageSharedWithRecognizerIngestsToStorage() {
        val storage = InMemoryImportStorage()
        val envelope = ImportEnvelope(
            mimeType = "image/png",
            uri = "content://media/cover.jpg",
            sourceApp = "某相册",
        )
        val result = IngestPipeline.ingest(envelope, storage, StubOcr("三体　刘慈欣"))
        assertTrue(result is ImportResult.Success)
        val record = (result as ImportResult.Success).record
        assertEquals(ImportKind.IMAGE, record.kind)
        assertEquals("三体　刘慈欣", record.title)
        assertEquals("content://media/cover.jpg", record.uri)
        assertEquals(1, storage.snapshot().size)
    }

    /** 不支持格式：失败提示三要素可行动，替代方案给手动录入/复制文本。 */
    @Test
    fun unsupportedFormat_givesActionableNotice() {
        val storage = InMemoryImportStorage()
        val envelope = ImportEnvelope(
            mimeType = "application/pdf",
            uri = "content://media/book.pdf",
        )
        val result = IngestPipeline.ingest(envelope, storage)
        assertTrue(result is ImportResult.Failure)
        val failure = result as ImportResult.Failure
        assertEquals(FailureCode.UNSUPPORTED_FORMAT, failure.notice.code)
        assertTrue(failure.notice.isActionable())
        assertTrue(failure.notice.alternative.contains("手动录入") || failure.notice.alternative.contains("粘贴"))
        assertEquals(0, storage.snapshot().size)
    }

    /** 空输入：不抛异常，落空输入失败提示。 */
    @Test
    fun emptyInput_doesNotCrash() {
        val storage = InMemoryImportStorage()
        val envelope = ImportEnvelope(mimeType = null, text = null, uri = null, deepLink = null)
        val result = IngestPipeline.ingest(envelope, storage)
        assertTrue(result is ImportResult.Failure)
        assertEquals(FailureCode.EMPTY_INPUT, (result as ImportResult.Failure).notice.code)
    }

    /** OCR 失败：回挂手动录入入口，动作键为手动录入，入口可用非空白。 */
    @Test
    fun ocrFallback_manualEntryEntryAvailable() {
        val storage = InMemoryImportStorage()
        val envelope = ImportEnvelope(mimeType = "image/jpeg", uri = "content://media/blur.jpg")
        val result = IngestPipeline.ingest(envelope, storage, StubOcr(null))
        assertTrue(result is ImportResult.Failure)
        val failure = result as ImportResult.Failure
        assertEquals(FailureCode.OCR_FAILED, failure.notice.code)
        assertNotNull(failure.fallback)
        assertEquals(ManualEntryFallback.ACTION_MANUAL_ENTRY, failure.fallback!!.actionKey)
        assertTrue(failure.fallback!!.title.isNotBlank())
        assertTrue(failure.fallback!!.hint.isNotBlank())
    }

    /** 失效深链：出说明页，正文带收录声明，入口可操作，不白屏。 */
    @Test
    fun invalidDeepLink_showsNoticePageWithDeclaration() {
        val landing = DeepLinkResolver.resolve("legado://book/999", registry())
        assertTrue(landing is DeepLinkResolver.Landing.NotFound)
        val notFound = landing as DeepLinkResolver.Landing.NotFound
        assertTrue(notFound.page.body.contains(NotFoundPageModel.DECLARATION))
        assertTrue(notFound.page.allowIndexedBySearchEngine)
        assertTrue(notFound.page.invalidStateText.isNotBlank())
        assertTrue(notFound.page.actions.isNotEmpty())
        assertTrue(notFound.notice.isActionable())
    }

    /** 未知 scheme 与空链接：同样落说明页，不崩、不白屏。 */
    @Test
    fun unknownScheme_andEmptyLink_showNoticePage() {
        val unknown = DeepLinkResolver.resolve("ftp://files/cover.png", registry())
        assertTrue(unknown is DeepLinkResolver.Landing.NotFound)
        assertEquals(
            FailureCode.UNKNOWN_SCHEME,
            (unknown as DeepLinkResolver.Landing.NotFound).notice.code,
        )
        val empty = DeepLinkResolver.resolve("", registry())
        assertTrue(empty is DeepLinkResolver.Landing.NotFound)
        assertEquals(
            FailureCode.INVALID_LINK,
            (empty as DeepLinkResolver.Landing.NotFound).notice.code,
        )
    }

    /** 有效深链：注册表命中，落到目标。 */
    @Test
    fun validDeepLink_resolvesToTarget() {
        val landing = DeepLinkResolver.resolve("legado://book/123", registry())
        assertTrue(landing is DeepLinkResolver.Landing.Resolved)
        val resolved = landing as DeepLinkResolver.Landing.Resolved
        assertEquals("book/123", resolved.target.route)
        assertEquals("红楼梦", resolved.target.title)
    }

    /** 写入失败：回滚不留半截记录，管道不抛异常，给写入失败提示。 */
    @Test
    fun storageWriteFailure_rollsBackWithoutCrash() {
        val storage = InMemoryImportStorage()
        storage.failNextSave = true
        val envelope = ImportEnvelope(mimeType = "text/plain", text = "落文兜底文本")
        val result = IngestPipeline.ingest(envelope, storage)
        assertTrue(result is ImportResult.Failure)
        assertEquals(FailureCode.STORAGE_WRITE_FAILED, (result as ImportResult.Failure).notice.code)
        assertTrue(storage.snapshot().isEmpty())
    }

    /** 重复内容：第二次回挂既有记录并标 duplicated，不重复建条目。 */
    @Test
    fun duplicateContent_markedDuplicated() {
        val storage = InMemoryImportStorage()
        val envelope = ImportEnvelope(mimeType = "text/plain", text = "同一篇分享文本")
        val first = IngestPipeline.ingest(envelope, storage)
        assertTrue(first is ImportResult.Success)
        val second = IngestPipeline.ingest(envelope, storage)
        assertTrue(second is ImportResult.Success)
        val record = (second as ImportResult.Success).record
        assertTrue(record.duplicated)
        assertEquals(1, storage.snapshot().size)
    }

    /** 失败三要素：所有失败分支的原因/下一步/替代方案均非空白。 */
    @Test
    fun failureNotices_threeElementsNonBlank() {
        val notices = mutableListOf<ImportFailureNotice>()

        val emptyStorage = InMemoryImportStorage()
        val emptyResult = IngestPipeline.ingest(
            ImportEnvelope(mimeType = null),
            emptyStorage,
        )
        (emptyResult as ImportResult.Failure).let { notices += it.notice }

        val badStorage = InMemoryImportStorage()
        val badResult = IngestPipeline.ingest(
            ImportEnvelope(mimeType = "application/pdf", uri = "content://x.pdf"),
            badStorage,
        )
        (badResult as ImportResult.Failure).let { notices += it.notice }

        val ocrStorage = InMemoryImportStorage()
        val ocrResult = IngestPipeline.ingest(
            ImportEnvelope(mimeType = "image/png", uri = "content://x.png"),
            ocrStorage,
            StubOcr(null),
        )
        (ocrResult as ImportResult.Failure).let { notices += it.notice }

        val failStorage = InMemoryImportStorage()
        failStorage.failNextSave = true
        val failResult = IngestPipeline.ingest(
            ImportEnvelope(mimeType = "text/plain", text = "三要素兜底"),
            failStorage,
        )
        (failResult as ImportResult.Failure).let { notices += it.notice }

        val link = DeepLinkResolver.resolve("legado://book/404", registry())
        (link as DeepLinkResolver.Landing.NotFound).let { notices += it.notice }

        assertEquals(5, notices.size)
        notices.forEach { notice ->
            assertTrue(notice.reason.isNotBlank())
            assertTrue(notice.nextAction.isNotBlank())
            assertTrue(notice.alternative.isNotBlank())
            assertTrue(notice.isActionable())
        }
    }

    /** 图片未接 OCR 桩：按识别失败兜底，回手动录入入口。 */
    @Test
    fun imageWithoutRecognizer_fallsBackToManualEntry() {
        val storage = InMemoryImportStorage()
        val envelope = ImportEnvelope(mimeType = "image/webp", uri = "content://media/cover.webp")
        val result = IngestPipeline.ingest(envelope, storage)
        assertTrue(result is ImportResult.Failure)
        val failure = result as ImportResult.Failure
        assertNotNull(failure.fallback)
        assertEquals(ManualEntryFallback.ACTION_MANUAL_ENTRY, failure.fallback!!.actionKey)
        assertEquals(0, storage.snapshot().size)
    }
}

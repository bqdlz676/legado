package io.legado.app.core.importer

import io.legado.app.core.importer.model.ImportFormat
import io.legado.app.core.importer.model.ImportProgress
import io.legado.app.core.importer.model.ImportSource
import io.legado.app.core.importer.model.TaskState
import io.legado.app.core.importer.model.detect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/**
 * model 包单测：格式识别（扩展名 / MIME / Unknown 兜底）、进度百分比除零、状态机各态。
 * 纯 JVM，只用 org.junit 断言框架。
 */
class ImportModelTest {

    /** 夹具快捷构造来源。 */
    private fun src(uri: String, name: String = "书", size: Long = 100L, mime: String = "") =
        ImportSource(uri, name, size, mime)

    // ---- 扩展名识别 ----

    @Test
    fun `扩展名 txt 识别为 Txt`() {
        // 红点：扩展名映射错或落 Unknown，格式断言会红。
        assertEquals(ImportFormat.Txt, detect(src("file:///书.txt")))
    }

    @Test
    fun `扩展名 epub 识别为 Epub`() {
        assertEquals(ImportFormat.Epub, detect(src("file:///书.epub")))
    }

    @Test
    fun `扩展名 pdf 识别为 Pdf`() {
        assertEquals(ImportFormat.Pdf, detect(src("file:///书.pdf")))
    }

    @Test
    fun `扩展名 mobi 识别为 Mobi`() {
        assertEquals(ImportFormat.Mobi, detect(src("file:///书.mobi")))
    }

    @Test
    fun `大写扩展名归一后识别`() {
        // 红点：未做小写归一导致大写后缀落 Unknown，格式断言会红。
        assertEquals(ImportFormat.Epub, detect(src("file:///书.EPUB")))
    }

    // ---- MIME 兜底 ----

    @Test
    fun `扩展名缺失时 MIME text plain 兜底 Txt`() {
        // 红点：MIME 兜底未生效落 Unknown，格式断言会红。
        assertEquals(ImportFormat.Txt, detect(src("file:///无后缀", mime = "text/plain")))
    }

    @Test
    fun `MIME epub zip 兜底 Epub`() {
        assertEquals(ImportFormat.Epub, detect(src("file:///无后缀", mime = "application/epub+zip")))
    }

    @Test
    fun `扩展名与 MIME 都识别不了落 Unknown 不抛异常`() {
        // 红点：识别不了时抛异常或误猜格式，这里应稳落 Unknown。
        assertEquals(ImportFormat.Unknown, detect(src("file:///怪文件.xyz", mime = "application/octet-stream")))
    }

    @Test
    fun `扩展名优先于冲突 MIME`() {
        // 红点：MIME 覆盖了扩展名；书.epub 即便被标 text/plain 也应认作 Epub。
        assertEquals(ImportFormat.Epub, detect(src("file:///书.epub", mime = "text/plain")))
    }

    // ---- 进度百分比 ----

    @Test
    fun `完成率按完成数除总量`() {
        // 红点：分子分母口径错，百分比断言会红。
        assertEquals(0.5f, ImportProgress(total = 4, done = 2, failed = 0, skipped = 0).percent(), 0.0001f)
    }

    @Test
    fun `总量为零完成率返回零且不产生 NaN`() {
        // 红点：0/0 出 NaN 污染进度条；这里必须是 0f 且非 NaN。
        val percent = ImportProgress(total = 0, done = 0, failed = 0, skipped = 0).percent()
        assertEquals(0f, percent, 0.0001f)
        assertFalse(percent.isNaN())
    }

    @Test
    fun `完成率满额为一失败跳过不计分子`() {
        // 红点：失败/跳过被计入完成分子，满额完成率超过 1。
        val percent = ImportProgress(total = 4, done = 4, failed = 2, skipped = 1).percent()
        assertEquals(1.0f, percent, 0.0001f)
    }

    @Test
    fun `总量为负完成率同样兜底零`() {
        // 红点：负总量进入除法产生异常或 NaN，兜底断言会红。
        val percent = ImportProgress(total = -1, done = 3, failed = 0, skipped = 0).percent()
        assertEquals(0f, percent, 0.0001f)
        assertFalse(percent.isNaN())
    }

    // ---- 状态机各态 ----

    @Test
    fun `Done 状态携带 bookId`() {
        // 红点：完成态丢 bookId，取值断言会红。
        val done = TaskState.Done("book-42")
        assertEquals("book-42", done.bookId)
    }

    @Test
    fun `其余四态为无参单例对象`() {
        // 红点：某态构造形态与规格不符，同一性断言会红。
        assertEquals(TaskState.Pending, TaskState.Pending)
        assertEquals(TaskState.Running, TaskState.Running)
        assertEquals(TaskState.Failed, TaskState.Failed)
        assertEquals(TaskState.Skipped, TaskState.Skipped)
    }

    @Test
    fun `来源元数据字段原样保留`() {
        // 红点：值对象丢字段，回读断言会红。
        val source = src("file:///书.txt", name = "长恨歌", size = 2048L, mime = "text/plain")
        assertEquals("file:///书.txt", source.uri)
        assertEquals("长恨歌", source.displayName)
        assertEquals(2048L, source.sizeBytes)
        assertEquals("text/plain", source.mimeHint)
    }
}

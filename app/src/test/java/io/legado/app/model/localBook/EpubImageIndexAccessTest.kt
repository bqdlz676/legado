package io.legado.app.model.localBook

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * X83 接线单测：EpubFile 侧索引委托 / 取流缓存 / 封面特例的契约核对。
 *
 * EpubFile 实例化依赖 Android 框架（AppLog / PFD / 解压），JVM 单测不构造实例；
 * 入口存在性、缓存键、取流接线、封面与失败分支以源码文本契约核对，
 * 密封结果类型的分派在纯 JVM 下直接验证。
 */
class EpubImageIndexAccessTest {

    /** 空索引 fixture：章节列表为空，计数与字节均为 0。 */
    private fun emptyIndex() = EpubImageIndex(
        chapters = emptyList(),
        totalImages = 0,
        foundCount = 0,
        missingCount = 0,
        embeddedCount = 0,
        totalBytes = 0L,
        missing = emptyList(),
    )

    @Test
    fun `index result branches dispatch without throwing`() {
        val index = emptyIndex()

        val ready = EpubImageIndexResult.Ready(index)
        assertTrue(ready is EpubImageIndexResult.Ready)
        assertSame(index, ready.index)
        assertTrue(EpubImageIndexResult.NotEpub is EpubImageIndexResult.NotEpub)

        val missing = EpubImageIndexResult.BookMissing(null)
        assertTrue(missing is EpubImageIndexResult.BookMissing)

        val failed = EpubImageIndexResult.ReadFailed(IllegalStateException("bad epub"))
        assertTrue(failed is EpubImageIndexResult.ReadFailed)
        assertEquals("bad epub", (failed as EpubImageIndexResult.ReadFailed).cause?.message)
    }

    @Test
    fun `cache result branches dispatch without throwing`() {
        val file = File("images/a.png")
        val cached = EpubImageCacheResult.Cached(file)
        assertTrue(cached is EpubImageCacheResult.Cached)
        assertSame(file, cached.file)
        assertTrue(EpubImageCacheResult.NotFound === EpubImageCacheResult.NotFound)
    }

    private val epubFileSource = readProjectFile(
        "src/main/java/io/legado/app/model/localBook/EpubFile.kt"
    )

    @Test
    fun `index entry exposes per-book cached delegate result`() {
        assertTrue(epubFileSource.contains("fun getEpubImageIndex(book: Book): EpubImageIndexResult"))
        // 缓存键取书籍主键 bookUrl，与既有 EpubFile 复用口径一致
        assertTrue(epubFileSource.contains("cached.bookUrl == book.bookUrl"))
        assertTrue(epubFileSource.contains("CachedEpubIndex(book.bookUrl, index)"))
        // 非 EPUB 先收口
        assertTrue(epubFileSource.contains("EpubImageIndexResult.NotEpub"))
    }

    @Test
    fun `image cache entry routes resolvedHref through existing ImageProvider chain`() {
        assertTrue(
            epubFileSource.contains(
                "suspend fun cacheEpubImage(book: Book, resolvedHref: String): EpubImageCacheResult"
            )
        )
        // 真实签名：ImageProvider.cacheImage(book, src, bookSource)；EPUB 链路 bookSource 传 null
        assertTrue(epubFileSource.contains("ImageProvider.cacheImage(book, resolvedHref, null)"))
        assertTrue(epubFileSource.contains("EpubImageCacheResult.NotFound"))
    }

    @Test
    fun `cover synthetic handle retained and package cover files use same stream path`() {
        assertTrue(epubFileSource.contains("\"cover.jpeg\""))
        // 清单精确命中之后走 X73 容错阶梯（前缀 / 大小写 / 后缀路径），包内 cover.jpg / cover.png 同路径可取
        assertTrue(epubFileSource.contains("EpubImagePathResolver.lookup(decoded, resources)"))
    }

    @Test
    fun `existing parser cache lifecycle strings preserved`() {
        // 既有生命周期单测（LocalBookReaderLifecycleTest）依赖这些文本，接线不得删除
        assertTrue(epubFileSource.contains("private val openedBookUrl = book.bookUrl"))
        assertTrue(epubFileSource.contains("matches = { it.openedBookUrl == book.bookUrl }"))
        assertTrue(epubFileSource.contains("cache.clearIf"))
        assertTrue(epubFileSource.contains("it.openedBookUrl == bookUrl"))
    }

    @Test
    fun `failure states cover missing and corrupt epub`() {
        assertTrue(epubFileSource.contains("EpubImageIndexResult.BookMissing(failure)"))
        assertTrue(epubFileSource.contains("EpubImageIndexResult.ReadFailed(failure)"))
    }

    private fun readProjectFile(pathInApp: String): String {
        val file = sequenceOf(File(pathInApp), File("app/$pathInApp"))
            .firstOrNull(File::isFile)
        requireNotNull(file) { "Project file not found: $pathInApp" }
        return file.readText()
    }
}

package io.legado.app.model.localBook

import me.ag2s.epublib.domain.EpubBook
import me.ag2s.epublib.domain.Resource
import me.ag2s.epublib.domain.Resources
import me.ag2s.epublib.domain.Spine
import me.ag2s.epublib.domain.SpineReference
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64

/**
 * X73 EPUB 插图抽取数据层单测。
 *
 * 用内存构造的 epublib 对象（不依赖解压真实 EPUB、不依赖 Android 框架）核对：
 * 相对路径 / URL 编码 / OEBPS 前缀 / 大小写阶梯命中、spine 与文档内归属顺序、
 * 字节数与文件头尺寸、缺失资源只标记不抛异常。
 */
class EpubImageExtractorTest {

    /** 1×1 透明 PNG  fixture，IHDR 宽高字段可读。 */
    private val pngBytes: ByteArray = Base64.getDecoder().decode(
        "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAAC0lEQVR42mNk+M9QDwADhgGAWjR9awAAAABJRU5ErkJggg=="
    )

    private fun chapterResource(href: String, body: String): Resource =
        Resource("<html><body>$body</body></html>".toByteArray(), href)

    private fun imageResource(href: String, bytes: ByteArray): Resource =
        Resource(bytes, href)

    private fun buildBook(vararg pairs: Pair<String, String>): EpubBook {
        val resources = Resources()
        val spineReferences = mutableListOf<SpineReference>()
        pairs.forEachIndexed { index, (href, body) ->
            val chapter = chapterResource(href, body)
            spineReferences.add(SpineReference(chapter))
            resources.add(chapter)
        }
        val book = EpubBook()
        book.resources = resources
        book.spine = Spine(spineReferences)
        return book
    }

    @Test
    fun `relative path from chapter directory resolves to package resource`() {
        val png = imageResource("OEBPS/Images/a.png", pngBytes)
        val book = buildBook(
            "OEBPS/Text/ch1.xhtml" to "<img src=\"../Images/a.png\"/>",
        )
        book.resources.add(png)

        val index = EpubImageExtractor.extract(book)
        assertEquals(1, index.chapters.size)
        val images = index.imagesOf("OEBPS/Text/ch1.xhtml")
        assertEquals(1, images.size)

        val ref = images[0]
        assertEquals(EpubImageStatus.FOUND, ref.status)
        assertEquals("OEBPS/Images/a.png", ref.resolvedHref)
        assertEquals(EpubImageSource.IMG, ref.source)
        assertEquals(1, ref.pixelWidth)
        assertEquals(1, ref.pixelHeight)
        assertEquals(pngBytes.size.toLong(), ref.byteSize)
        assertEquals(1, index.foundCount)
        assertEquals(0, index.missingCount)
    }

    @Test
    fun `stripped OEBPS prefix manifest href still matches`() {
        // 清单登记为不带 OEBPS/ 前缀的 href，章节 src 解析后带前缀，前缀阶梯应能对上。
        val jpgLike = imageResource("Images/c.jpg", gifBytes(2, 1))
        val book = buildBook(
            "OEBPS/Text/ch2.xhtml" to "<img src=\"../Images/c.jpg\"/>",
        )
        book.resources.add(jpgLike)

        val index = EpubImageExtractor.extract(book)
        val ref = index.imagesOf("OEBPS/Text/ch2.xhtml").single()
        assertEquals(EpubImageStatus.FOUND, ref.status)
        assertEquals("Images/c.jpg", ref.resolvedHref)
        assertEquals(2, ref.pixelWidth)
        assertEquals(1, ref.pixelHeight)
    }

    @Test
    fun `url-encoded href is decoded before lookup`() {
        val chinese = imageResource("OEBPS/Images/图.png", pngBytes)
        val book = buildBook(
            "OEBPS/Text/ch3.xhtml" to "<img src=\"../Images/%E5%9B%BE.png\"/>",
        )
        book.resources.add(chinese)

        val index = EpubImageExtractor.extract(book)
        val ref = index.imagesOf("OEBPS/Text/ch3.xhtml").single()
        assertEquals(EpubImageStatus.FOUND, ref.status)
        assertEquals("OEBPS/Images/图.png", ref.resolvedHref)
    }

    @Test
    fun `case-insensitive href match works`() {
        val upper = imageResource("OEBPS/Images/E.PNG", pngBytes)
        val book = buildBook(
            "OEBPS/Text/ch4.xhtml" to "<img src=\"../Images/e.png\"/>",
        )
        book.resources.add(upper)

        val index = EpubImageExtractor.extract(book)
        val ref = index.imagesOf("OEBPS/Text/ch4.xhtml").single()
        assertEquals(EpubImageStatus.FOUND, ref.status)
        assertEquals("OEBPS/Images/E.PNG", ref.resolvedHref)
    }

    @Test
    fun `missing resource is marked without throwing and listed`() {
        val book = buildBook(
            "OEBPS/Text/ch5.xhtml" to "<img src=\"Images/nope.png\"/>",
        )

        val index = EpubImageExtractor.extract(book)
        val ref = index.imagesOf("OEBPS/Text/ch5.xhtml").single()
        assertEquals(EpubImageStatus.MISSING, ref.status)
        assertNull(ref.resolvedHref)
        assertEquals(0L, ref.byteSize)
        assertNull(ref.pixelWidth)
        assertNull(ref.pixelHeight)

        assertEquals(1, index.missingCount)
        assertEquals(1, index.missing.size)
        val missing = index.missing.single()
        assertEquals("OEBPS/Text/ch5.xhtml", missing.chapterUrl)
        assertEquals("Images/nope.png", missing.rawSrc)
        assertEquals("not-in-resources", missing.reason)
    }

    @Test
    fun `svg image xlink href extracted with header dimensions`() {
        val svg = imageResource(
            "OEBPS/Images/d.svg",
            "<svg xmlns=\"http://www.w3.org/2000/svg\" width=\"32\" height=\"24\"></svg>".toByteArray(),
        )
        val book = buildBook(
            "OEBPS/Text/ch6.xhtml" to
                "<svg><image xlink:href=\"../Images/d.svg\"/></svg>",
        )
        book.resources.add(svg)

        val index = EpubImageExtractor.extract(book)
        val ref = index.imagesOf("OEBPS/Text/ch6.xhtml").single()
        assertEquals(EpubImageSource.SVG_IMAGE, ref.source)
        assertEquals(EpubImageStatus.FOUND, ref.status)
        assertEquals(32, ref.pixelWidth)
        assertEquals(24, ref.pixelHeight)
    }

    @Test
    fun `data uri image is counted embedded with decoded bytes`() {
        val dataUri = "data:image/png;base64," +
            Base64.getEncoder().encodeToString(pngBytes)
        val book = buildBook(
            "OEBPS/Text/ch7.xhtml" to "<img src=\"$dataUri\"/>",
        )

        val index = EpubImageExtractor.extract(book)
        val ref = index.imagesOf("OEBPS/Text/ch7.xhtml").single()
        assertEquals(EpubImageStatus.EMBEDDED, ref.status)
        assertTrue(ref.dataUri)
        assertEquals(pngBytes.size.toLong(), ref.byteSize)
        // embeddedCount 是整书索引位（data: 内嵌条目数），不在单条 EpubImageRef 上；
        // 本用例仅一条内嵌图，索引计数与条目状态互证。
        assertEquals(1, index.embeddedCount)
        assertEquals(1, index.totalImages)
    }

    @Test
    fun `chapter and image order follow spine order and document order`() {
        val book = buildBook(
            "OEBPS/Text/ch1.xhtml" to
                "<img src=\"../Images/a.png\"/><img src=\"../Images/also.png\"/>",
            "OEBPS/Text/ch2.xhtml" to "<img src=\"../Images/b.png\"/>",
        )
        book.resources.add(imageResource("OEBPS/Images/a.png", pngBytes))
        book.resources.add(imageResource("OEBPS/Images/b.png", pngBytes))
        // also.png 不登记，落 Missing，但占位顺序不变。

        val index = EpubImageExtractor.extract(book)
        assertEquals(2, index.chapters.size)
        assertEquals(0, index.chapters[0].chapterIndex)
        assertEquals(1, index.chapters[1].chapterIndex)

        val first = index.chapters[0].images
        assertEquals(2, first.size)
        assertEquals(0, first[0].indexInChapter)
        assertEquals(1, first[1].indexInChapter)
        assertEquals(EpubImageStatus.FOUND, first[0].status)
        assertEquals(EpubImageStatus.MISSING, first[1].status)

        val second = index.chapters[1].images
        assertEquals(1, second.size)
        assertEquals(0, second[0].indexInChapter)
        assertEquals(EpubImageStatus.FOUND, second[0].status)
    }

    /** 拼一个 GIF89a 头，宽高为小端 16 位，用于非 PNG 分支兜底核对。 */
    private fun gifBits(width: Int, height: Int): ByteArray = byteArrayOf(
        'G'.code.toByte(), 'I'.code.toByte(), 'F'.code.toByte(), '8'.code.toByte(), '9'.code.toByte(), 'a'.code.toByte(),
        (width and 0xFF).toByte(), ((width shr 8) and 0xFF).toByte(),
        (height and 0xFF).toByte(), ((height shr 8) and 0xFF).toByte(),
    )

    private fun gifBytes(width: Int, height: Int): ByteArray = gifBits(width, height)
}

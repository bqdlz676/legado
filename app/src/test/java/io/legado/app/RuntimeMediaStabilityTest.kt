package io.legado.app

import io.legado.app.data.entities.Book
import io.legado.app.service.buildHttpTtsCacheFileName
import io.legado.app.ui.book.info.normalizeWebFileName
import io.legado.app.ui.widget.image.coverBitmapCacheKey
import io.legado.app.ui.widget.image.normalizeCoverText
import io.legado.app.utils.calculateSvgBitmapSize
import io.legado.app.utils.isForegroundServiceStartDenied
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class RuntimeMediaStabilityTest {

    @Test
    fun webFileNameNormalizesDeclaredSuffix() {
        assertEquals("book.txt", normalizeWebFileName("book.txt", "txt"))
        assertEquals("book.TXT", normalizeWebFileName("book.TXT", ".txt"))
        assertEquals("book.epub", normalizeWebFileName("book.txt", "epub"))
        assertEquals("book.txt", normalizeWebFileName("book", " txt "))
        assertEquals("book.txt", normalizeWebFileName("book.", "txt"))
        assertEquals("book", normalizeWebFileName("book", "..."))
        assertEquals("book", normalizeWebFileName("book", "../txt"))
        assertEquals(
            "Version 2.0.txt",
            normalizeWebFileName("Version 2.0", "txt", replaceExistingSuffix = false)
        )
    }

    @Test
    fun svgBitmapSizeFitsAndFillsTargetBounds() {
        assertEquals(100 to 50, calculateSvgBitmapSize(200, 100, 100, 100))
        assertEquals(200 to 100, calculateSvgBitmapSize(100, 50, 200, 200))
        assertEquals(100 to 67, calculateSvgBitmapSize(150, 100, 100, 100))
        assertEquals(2048 to 2048, calculateSvgBitmapSize(100, 100, 100_000, 100_000))
        assertEquals(4 to 4096, calculateSvgBitmapSize(1, 1000, 100_000, null))
    }

    @Test
    fun customCoverOnlyInheritsIdentityOnTheSameOrigin() {
        val book = Book(
            origin = "https://books.example.com",
            coverUrl = "https://books.example.com/cover.jpg",
        )
        assertEquals(book.origin, book.getCoverSourceOrigin())

        book.customCoverUrl = "https://books.example.com/custom-cover.jpg"
        assertEquals(book.origin, book.getCoverSourceOrigin())

        book.customCoverUrl = "https://images.example.com/cover.jpg"
        assertNull(book.getCoverSourceOrigin())

        book.customCoverUrl = "https://images.example.net/cover.jpg"
        assertNull(book.getCoverSourceOrigin())

        book.persistedCoverUrl = "/data/user/0/io.legado.app/files/covers/local.cover"
        assertEquals(book.persistedCoverUrl, book.getDisplayCover())
        assertNull(book.getCoverSourceOrigin())

        book.persistedCoverUrl = null
        assertEquals(book.customCoverUrl, book.getDisplayCover())
    }

    @Test
    fun emptyCoverSkipsDelayedNetworkFallback() {
        val source = listOf(File("src/main/java"), File("app/src/main/java"))
            .first { it.isDirectory }
            .resolve("io/legado/app/ui/widget/image/CoverImageView.kt")
            .readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")
        val load = source.substringAfter("path: String? = null,")
            .substringBefore("override fun onDetachedFromWindow")
        val emptyPath = load.substringAfter("if (currentPath == null) {")
            .substringBefore("if (BookCover.drawBookName")

        assertTrue(load.contains("currentJob?.cancel()"))
        assertTrue(load.contains("triggerChannel.tryReceive()"))
        assertTrue(load.contains("path?.takeIf { it.isNotBlank() }"))
        assertTrue(load.contains("this.name = currentName"))
        assertTrue(load.contains("this.author = currentAuthor"))
        assertTrue(emptyPath.contains("needNameBitmap.put(currentPath.toString(), true)"))
        assertTrue(emptyPath.contains("ImageLoader.load(context, BookCover.defaultDrawable)"))
        assertTrue(emptyPath.contains("invalidate()"))
        assertTrue(emptyPath.contains("onLoadFinish?.invoke()"))
        assertTrue(emptyPath.contains("return"))
        assertFalse(emptyPath.contains("glideListener"))
    }

    @Test
    fun visibleTextCoverSurvivesSharedCacheEviction() {
        val source = listOf(File("src/main/java"), File("app/src/main/java"))
            .first { it.isDirectory }
            .resolve("io/legado/app/ui/widget/image/CoverImageView.kt")
            .readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")
        val cache = source.substringAfter("companion object {")
            .substringBefore("private val needNameBitmap")
        val generation = source.substringAfter("private fun generateCoverAsync")
            .substringBefore("private fun generateCoverBitmap")
        val localCache = source.substringAfter("private fun getNameBitmap")
            .substringBefore("private fun drawNameAuthor")

        assertTrue(cache.contains("LruCache<String, Bitmap>(33)"))
        assertTrue(source.contains("private var currentNameBitmap: Pair<String, Bitmap>? = null"))
        assertTrue(localCache.contains("currentBitmap?.first == cacheKey"))
        assertTrue(localCache.contains("currentNameBitmap = cacheKey to it"))
        assertTrue(generation.contains("if (getNameBitmap(cacheKey) != null)"))
        assertTrue(generation.contains("nameBitmapCache.put(cacheKey, bitmap)"))
        assertTrue(generation.contains("currentNameBitmap = cacheKey to bitmap"))
        assertTrue(generation.contains("postInvalidate()"))
    }

    @Test
    fun verticalTextCoverRestoresOriginalStaggeredLayout() {
        val source = listOf(File("src/main/java"), File("app/src/main/java"))
            .first { it.isDirectory }
            .resolve("io/legado/app/ui/widget/image/CoverImageView.kt")
            .readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")
        val titleLoop = source.substringAfter("var startY = viewHeight * 0.2f")
            .substringBefore("if (!drawAuthor)")

        assertTrue(titleLoop.contains("namePaint.textSize = viewWidth / 7"))
        assertTrue(titleLoop.contains("?: (viewWidth / 10)"))
        assertTrue(titleLoop.contains("?: (viewWidth / 9)"))
        assertTrue(titleLoop.contains("startX += namePaint.textSize"))
        assertFalse(titleLoop.contains("titleColumns"))
    }

    @Test
    fun coverTextOptionsPreservePunctuationAndSeparateRenderCaches() {
        assertEquals("Title Author", normalizeCoverText("Title, Author", false))
        assertEquals("Title, Author", normalizeCoverText("Title, Author", true))
        assertEquals("Title", normalizeCoverText("  Title  ", true))
        assertNotEquals(
            coverBitmapCacheKey("ab", "c", 105, 140, false, true, 1, 2),
            coverBitmapCacheKey("a", "bc", 105, 140, false, true, 1, 2)
        )
        assertNotEquals(
            coverBitmapCacheKey("Title", "Author", 105, 140, false, true, 1, 2),
            coverBitmapCacheKey("Title", "Author", 105, 140, true, true, 1, 2)
        )
        assertNotEquals(
            coverBitmapCacheKey("Title", "Author", 105, 140, true, true, 1, 2),
            coverBitmapCacheKey("Title", "Author", 105, 140, true, true, 3, 4)
        )
        assertNotEquals(
            coverBitmapCacheKey("Title", "Author", 105, 140, true, true, 1, 2, true),
            coverBitmapCacheKey("Title", "Author", 105, 140, true, true, 1, 2, false)
        )
        assertNotEquals(
            coverBitmapCacheKey("Title", "Author", 105, 140, true, true, 1, 2, fontCacheKey = "font-a"),
            coverBitmapCacheKey("Title", "Author", 105, 140, true, true, 1, 2, fontCacheKey = "font-b")
        )
    }

    @Test
    fun horizontalTextCoverHonorsReportedLayoutContract() {
        val source = listOf(File("src/main/java"), File("app/src/main/java"))
            .first { it.isDirectory }
            .resolve("io/legado/app/ui/widget/image/CoverImageView.kt")
            .readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")
        val horizontal = source.substringAfter("private fun drawHorizontalTextCover")
            .substringBefore("fun setHeight")

        assertTrue(horizontal.contains("HORIZONTAL_TITLE_MAX_LINES"))
        assertTrue(horizontal.contains("setMaxLines(HORIZONTAL_TITLE_MAX_LINES)"))
        assertTrue(horizontal.contains("TextUtils.TruncateAt.END"))
        assertTrue(horizontal.contains("titlePaint.measureText(title) > titleWidth"))
        assertTrue(horizontal.contains("textAlign = Paint.Align.RIGHT"))
        assertTrue(horizontal.contains("textSize = viewWidth / 10"))
        assertTrue(horizontal.contains("viewHeight * 0.92f"))

        assertTrue(source.contains("sourceName = name"))
        assertTrue(source.contains("updateNormalizedText()"))
        assertTrue(source.contains("val renderWidth = width"))
        assertTrue(source.contains("val renderHeight = height"))
        assertTrue(source.contains("currentJob?.cancel()"))
        // 旧 CoverConfigFragment / CoverFontConfigFragment 已随设置页 Compose 重写拆除（commit 93e1946）；
        // 默认封面选择回写 CoverSection 并重算封面模型；书名自适应开关归 CoverFontSection。
        // 旧 EventBus.BOOKSHELF_REFRESH 广播口径已拆除，书架侧由 onResume 重载封面接管。
        val coverSection = File(
            "src/main/java/io/legado/app/ui/config/sections/CoverSection.kt"
        ).takeIf { it.isFile }
            ?: File("app/src/main/java/io/legado/app/ui/config/sections/CoverSection.kt")
        assertTrue(coverSection.readText().contains("PreferKey.useDefaultCover"))
        assertTrue(coverSection.readText().contains("BookCover.upDefaultCover()"))
        val fontSection = coverSection.resolveSibling("CoverFontSection.kt")
        assertTrue(fontSection.readText().contains("PreferKey.coverTitleAdaptive"))
    }

    @Test
    fun audioCoverUsesTheBookScopedSourceOrigin() {
        // 2026-12-14：封面装载移到 AudioPlayScreen（Compose 化），语义不变——来源仍是书维度 sourceOrigin，
        // 断言改为「Activity 供 origin + Screen 用 origin」，同时禁直取 bookSourceUrl。
        val base = listOf(File("src/main/java"), File("app/src/main/java"))
            .first { it.isDirectory }
            .resolve("io/legado/app/ui/book/audio")
        fun src(name: String) = base.resolve(name).readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")
        val activity = src("AudioPlayActivity.kt")
        val screen = src("AudioPlayScreen.kt")

        assertTrue(activity.contains("coverSourceOrigin = AudioPlay.book?.getCoverSourceOrigin()"))
        assertTrue(screen.contains("sourceOrigin = state.coverSourceOrigin"))
        assertTrue(screen.contains("BookCover.loadBlur("))
        assertTrue(screen.contains("BookCover.load("))
        assertFalse(activity.contains("bookSource?.bookSourceUrl") || screen.contains("bookSource?.bookSourceUrl"))
    }

    @Test
    fun httpTtsCacheKeyTracksSessionInputs() {
        val base = buildHttpTtsCacheFileName(
            "chapter",
            "https://tts.example",
            10,
            "voice=a",
            "Authorization: token-a",
            "content",
        )
        assertEquals(
            base,
            buildHttpTtsCacheFileName(
                "chapter",
                "https://tts.example",
                10,
                "voice=a",
                "Authorization: token-a",
                "content",
            )
        )
        assertNotEquals(
            base,
            buildHttpTtsCacheFileName(
                "chapter",
                "https://tts.example",
                10,
                "voice=b",
                "Authorization: token-a",
                "content",
            )
        )
        assertNotEquals(
            base,
            buildHttpTtsCacheFileName(
                "chapter",
                "https://tts.example",
                10,
                "voice=a",
                "Authorization: token-b",
                "content",
            )
        )
        assertNotEquals(
            buildHttpTtsCacheFileName("chapter", "url", 10, "a", "b-|-c", "content"),
            buildHttpTtsCacheFileName("chapter", "url", 10, "a-|-b", "c", "content"),
        )
    }

    @Test
    fun foregroundServiceDenialIsRecognizedThroughCauses() {
        val denied = ForegroundServiceStartNotAllowedException()
        assertTrue(denied.isForegroundServiceStartDenied())
        assertTrue(IllegalStateException(denied).isForegroundServiceStartDenied())
        assertFalse(IllegalStateException("other").isForegroundServiceStartDenied())
    }

    private class ForegroundServiceStartNotAllowedException : RuntimeException()
}

package io.legado.app.ui2.shelfpage

import io.legado.app.ui.components.ComponentPalette
import io.legado.app.ui.components.ShelfParams
import io.legado.app.ui2.shelfpage.state.RawSpineEntry
import io.legado.app.ui2.shelfpage.state.ShelfBook
import io.legado.app.ui2.shelfpage.state.ShelfSpineProducer
import io.legado.app.ui2.shelfpage.state.ShelfSpineTokens
import io.legado.app.ui2.shelfpage.state.ShelfSpineValidator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书脊 token 单源与四段链纯函数单测。
 *
 * 断言一律引用真实 token 常量（占比 / 字号 / 线宽 / 色值），不写字面量副本；
 * 覆盖：书脊高度 0.42 屏高取整、进度 0 / 0.5 / 1 竖线长度、长书名截断、无书不产出书脊数据。
 */
class ShelfSpineTokensTest {

    // ── 书脊高度 = 屏高 × 0.42（取整） ──

    @Test
    fun `height ratio is forty two percent of screen`() {
        assertEquals(0.42f, ShelfSpineTokens.SPINE_HEIGHT_SCREEN_RATIO, 1e-6f)
    }

    @Test
    fun `height rounds forty two percent of seven hundred twenty dp screen`() {
        // 0.42 × 720 = 302.4，四舍五入取整 302。
        assertEquals(302, ShelfSpineTokens.spineHeightDp(720))
    }

    @Test
    fun `height falls back to zero on missing or negative screen height`() {
        assertEquals(0, ShelfSpineTokens.spineHeightDp(0))
        assertEquals(0, ShelfSpineTokens.spineHeightDp(-10))
    }

    // ── 进度竖线已读段长度（进度 0 / 0.5 / 1） ──

    @Test
    fun `progress line length is zero at progress zero`() {
        assertEquals(0.0, ShelfSpineTokens.progressLineDp(0f, 200.0), 1e-9)
    }

    @Test
    fun `progress line length is half spine at half progress`() {
        assertEquals(100.0, ShelfSpineTokens.progressLineDp(0.5f, 200.0), 1e-9)
    }

    @Test
    fun `progress line length fills spine at full progress`() {
        assertEquals(200.0, ShelfSpineTokens.progressLineDp(1f, 200.0), 1e-9)
    }

    @Test
    fun `progress line clamps out of range and non finite progress`() {
        assertEquals(0.0, ShelfSpineTokens.progressLineDp(Float.NaN, 200.0), 1e-9)
        assertEquals(200.0, ShelfSpineTokens.progressLineDp(1.6f, 200.0), 1e-9)
        assertEquals(0.0, ShelfSpineTokens.progressLineDp(-0.2f, 200.0), 1e-9)
        assertEquals(0.0, ShelfSpineTokens.progressLineDp(0.5f, 0.0), 1e-9)
    }

    // ── 长书名截断 ──

    @Test
    fun `short title is kept verbatim`() {
        assertEquals("诗经", ShelfSpineTokens.truncateTitle("诗经"))
    }

    @Test
    fun `long title keeps first chars and ends with ellipsis`() {
        val long = "一二三四五六七八九十十一三" // 13 字
        val truncated = ShelfSpineTokens.truncateTitle(long)
        assertEquals(ShelfSpineTokens.TITLE_MAX_CHARS, truncated.length)
        assertEquals("…", truncated.last().toString())
        assertEquals(long.first(), truncated.first())
    }

    @Test
    fun `title at max char count is kept`() {
        val exact = "一二三四五六七八九十十二" // 12 字 = TITLE_MAX_CHARS
        assertEquals(ShelfSpineTokens.TITLE_MAX_CHARS, exact.length)
        assertEquals(exact, ShelfSpineTokens.truncateTitle(exact))
    }

    // ── 转发档位不抄第二份字面量 ──

    @Test
    fun `title sp and bold forward to shelf params`() {
        assertEquals(ShelfParams.TITLE_SP_TWO_COL, ShelfSpineTokens.TITLE_SP, 1e-9)
        assertEquals(ShelfParams.TITLE_BOLD, ShelfSpineTokens.TITLE_BOLD)
        assertEquals(ShelfParams.PROGRESS_LINE_WIDTH_DP, ShelfSpineTokens.PROGRESS_LINE_WIDTH_DP, 1e-9)
    }

    @Test
    fun `colors forward to existing palette constants`() {
        assertEquals(ComponentPalette.TEXT_PRIMARY, ShelfSpineTokens.titleColor)
        assertEquals(ComponentPalette.TEXT_ACCENT, ShelfSpineTokens.progressColor)
        assertEquals(ComponentPalette.TEXT_TERTIARY, ShelfSpineTokens.trackColor)
        assertEquals(ComponentPalette.BRAND_GOLD, ShelfSpineTokens.goldDotColor)
    }

    // ── 生产者 / 校验：无书不产出，不合规剔除 ──

    @Test
    fun `empty raw list produces empty spine shelf`() {
        val shelf = ShelfSpineProducer.produce(emptyList())
        assertTrue(shelf.isEmpty)
        assertTrue(shelf.books.isEmpty())
    }

    @Test
    fun `blank title entry is dropped by validator and producer`() {
        val raw = listOf(
            RawSpineEntry(id = "b1", title = "   ", author = "佚名", coverSeed = 1L, progress = 0.3f, unread = 1, spineWidthDp = 28f),
            RawSpineEntry(id = "b2", title = "史记", author = "司马迁", coverSeed = 2L, progress = 0.4f, unread = 0, spineWidthDp = 30f),
        )
        val shelf = ShelfSpineProducer.produce(raw)
        assertEquals(1, shelf.books.size)
        assertEquals("b2", shelf.books.first().id)
        assertFalse(ShelfSpineValidator.rawWellFormed(raw[0]))
        assertTrue(ShelfSpineValidator.rawWellFormed(raw[1]))
    }

    @Test
    fun `non finite progress entry is rejected`() {
        val raw = listOf(
            RawSpineEntry(id = "b1", title = "楚辞", author = "屈原", coverSeed = 1L, progress = Float.NaN, unread = 1, spineWidthDp = 28f),
        )
        assertTrue(ShelfSpineProducer.produce(raw).isEmpty)
    }

    @Test
    fun `produced book keeps identity and normalizes progress`() {
        val raw = listOf(
            RawSpineEntry(id = "b9", title = "春秋左传", author = "杜预", coverSeed = 42L, progress = 1.6f, unread = -3, spineWidthDp = 8f),
        )
        val book: ShelfBook = ShelfSpineProducer.produce(raw).books.first()
        assertEquals("b9", book.id)
        assertEquals("春秋左传", book.title)
        assertEquals(1f, book.progress, 1e-6f)
        assertEquals(0, book.unread)
        assertEquals(ShelfBook.MIN_SPINE_WIDTH_DP, book.spineWidthDp, 1e-6f)
        assertTrue(ShelfSpineValidator.isWellFormed(book))
    }
}

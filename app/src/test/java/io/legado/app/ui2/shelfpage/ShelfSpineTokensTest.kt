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
import java.io.File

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

    // ── 书脊宽度 = 屏宽 × 0.28（取整，24dp 下限兜底，上限夹到屏宽） ──

    @Test
    fun `width ratio is twenty eight percent of screen`() {
        assertEquals(0.28f, ShelfSpineTokens.SPINE_WIDTH_SCREEN_RATIO, 1e-6f)
    }

    @Test
    fun `width rounds twenty eight percent of seven hundred twenty dp screen`() {
        // 0.28 × 720 = 201.6，四舍五入取整 202。
        assertEquals(202, ShelfSpineTokens.spineWidthDp(720))
    }

    @Test
    fun `width falls back to floor on missing or negative screen width`() {
        assertEquals(ShelfSpineTokens.MIN_SPINE_WIDTH_DP.toInt(), ShelfSpineTokens.spineWidthDp(0))
        assertEquals(ShelfSpineTokens.MIN_SPINE_WIDTH_DP.toInt(), ShelfSpineTokens.spineWidthDp(-10))
    }

    @Test
    fun `width stays within floor and screen bounds`() {
        val narrow = ShelfSpineTokens.spineWidthDp(10)
        assertEquals(ShelfSpineTokens.MIN_SPINE_WIDTH_DP.toInt(), narrow)
        for (w in listOf(320, 360, 720)) {
            val width = ShelfSpineTokens.spineWidthDp(w)
            assertTrue(width >= ShelfSpineTokens.MIN_SPINE_WIDTH_DP.toInt())
            assertTrue(width <= w)
        }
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

    // ── 字数按脊高预算动态收口 ──

    @Test
    fun `title budget keeps at least one char on very short spine height`() {
        val budget = ShelfSpineTokens.maxTitleChars(200)
        assertTrue(budget >= 1)
        val longTitle = "一二三四五六七八九十十一三"
        val truncated = ShelfSpineTokens.truncateTitle(longTitle, budget)
        assertTrue(truncated.isNotEmpty())
        assertEquals(longTitle.first(), truncated.first())
        assertEquals("…", truncated.last().toString())
    }

    @Test
    fun `title budget is monotonic non decreasing with taller spine`() {
        assertTrue(
            ShelfSpineTokens.maxTitleChars(720) >= ShelfSpineTokens.maxTitleChars(200),
        )
    }

    @Test
    fun `title budget caps at max chars on very tall spine`() {
        assertEquals(ShelfSpineTokens.TITLE_MAX_CHARS, ShelfSpineTokens.maxTitleChars(20000))
    }

    @Test
    fun `title budget guards non positive or nan font scale`() {
        assertEquals(
            ShelfSpineTokens.maxTitleChars(720, 1f),
            ShelfSpineTokens.maxTitleChars(720, 0f),
        )
        assertEquals(
            ShelfSpineTokens.maxTitleChars(720, 1f),
            ShelfSpineTokens.maxTitleChars(720, Float.NaN),
        )
    }

    @Test
    fun `one char budget keeps first char and ellipsis`() {
        val truncated = ShelfSpineTokens.truncateTitle("春秋左传", 1)
        assertEquals("春…", truncated)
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
            RawSpineEntry(id = "b1", title = "   ", author = "佚名", coverSeed = 1L, progress = 0.3f, unread = 1),
            RawSpineEntry(id = "b2", title = "史记", author = "司马迁", coverSeed = 2L, progress = 0.4f, unread = 0),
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
            RawSpineEntry(id = "b1", title = "楚辞", author = "屈原", coverSeed = 1L, progress = Float.NaN, unread = 1),
        )
        assertTrue(ShelfSpineProducer.produce(raw).isEmpty)
    }

    @Test
    fun `produced book keeps identity and normalizes progress`() {
        val raw = listOf(
            RawSpineEntry(id = "b9", title = "春秋左传", author = "杜预", coverSeed = 42L, progress = 1.6f, unread = -3),
        )
        val book: ShelfBook = ShelfSpineProducer.produce(raw).books.first()
        assertEquals("b9", book.id)
        assertEquals("春秋左传", book.title)
        assertEquals(1f, book.progress, 1e-6f)
        assertEquals(0, book.unread)
        assertTrue(ShelfSpineValidator.isWellFormed(book))
    }

    // ── 规格字面量冻结守卫（切片-10:8、切片-25:19/20） ──

    @Test
    fun `spine title spec is twenty two sp bold`() {
        // 切片-10:8「竖排书名 22sp 墨色加粗」、切片-25:19「书名竖排 22sp 墨色 Bold」。
        assertEquals(22.0, ShelfSpineTokens.TITLE_SP, 1e-9)
        assertTrue(ShelfSpineTokens.TITLE_BOLD)
    }

    @Test
    fun `spine geometry spec matches screen ratios and gold dot`() {
        // 切片-25:20「宽=屏宽×0.28，高=屏高×0.42」；切片-25:19「进度竖线 2dp」「金点 6dp」。
        assertEquals(0.42f, ShelfSpineTokens.SPINE_HEIGHT_SCREEN_RATIO, 1e-6f)
        assertEquals(0.28f, ShelfSpineTokens.SPINE_WIDTH_SCREEN_RATIO, 1e-6f)
        assertEquals(2.0, ShelfSpineTokens.PROGRESS_LINE_WIDTH_DP, 1e-9)
        assertEquals(6f, ShelfSpineTokens.GOLD_DOT_DIAMETER_DP, 1e-6f)
        assertEquals(4f, ShelfSpineTokens.GOLD_DOT_MARGIN_DP, 1e-6f)
    }

    // ── 源码守卫：书脊渲染层必须引用金点 / 进度竖线 / 书名 token，不内联色值与字面量 ──

    @Test
    fun `spine view references gold dot and progress line tokens`() {
        val spine = spineViewSource
        listOf(
            "ShelfSpineTokens.goldDotColor",
            "ShelfSpineTokens.GOLD_DOT_DIAMETER_DP",
            "ShelfSpineTokens.progressColor",
            "ShelfSpineTokens.trackColor",
            "ShelfSpineTokens.PROGRESS_LINE_WIDTH_DP",
            "ShelfSpineTokens.TITLE_SP",
            "ShelfSpineTokens.TITLE_BOLD",
        ).forEach { ref ->
            assertTrue("ShelfSpine.kt 缺少 token 引用 $ref", spine.contains(ref))
        }
    }

    @Test
    fun `spine view has no inline color hex or fixed dimension literals`() {
        val code = stripComments(spineViewSource)
        assertFalse("书脊视图不得内联颜色 hex", code.contains(Regex("0x[0-9A-Fa-f]{6,8}")))
        assertFalse("书脊视图不得内联固定 dp 字面量", code.contains(Regex("\\b\\d+(\\.\\d+)?\\.dp\\b")))
        assertFalse("书脊视图不得内联固定 sp 字面量", code.contains(Regex("\\b\\d+(\\.\\d+)?\\.sp\\b")))
        assertFalse("书脊高度不得写死 140dp", code.contains("140"))
    }

    @Test
    fun `height ratio zero forty two is single sourced in tokens`() {
        // 0.42 高度系数只许出现在 token 单源；视图层只调 spineHeightDp，不得另写系数。
        val tokenCode = stripComments(spineTokenSource)
        assertEquals(1, Regex("0\\.42f").findAll(tokenCode).count())
        val viewCode = stripComments(spineViewSource)
        assertFalse("书脊视图不得另写 0.42 高度系数", viewCode.contains("0.42"))
    }

    @Test
    fun `spine function names carry no separator characters`() {
        val forbidden = setOf('.', ':', ';', '/', '[', ']', '\\', '<', '>')
        listOf(spineViewSource, spineTokenSource).forEach { source ->
            val names = Regex("fun\\s+([A-Za-z_][A-Za-z0-9_]*)")
                .findAll(source).map { it.groupValues[1] }.toList()
            assertTrue("源码中未解析到函数名", names.isNotEmpty())
            names.forEach { name ->
                forbidden.forEach { ch ->
                    assertTrue("方法名 $name 含非法字符 '$ch'", !name.contains(ch))
                }
            }
        }
    }

    private val sourceRoot: File by lazy {
        sequenceOf(File("src/main/java"), File("app/src/main/java")).first { it.isDirectory }
    }

    private val spineViewSource: String by lazy {
        File(sourceRoot, "io/legado/app/ui2/shelfpage/view/ShelfSpine.kt").readText()
    }

    private val spineTokenSource: String by lazy {
        File(sourceRoot, "io/legado/app/ui2/shelfpage/state/ShelfSpineTokens.kt").readText()
    }

    private fun stripComments(source: String): String = source.lines()
        .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
        .joinToString("\n")
}

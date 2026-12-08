package io.legado.app.core.host.excerptcard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 摘录卡片生成单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 * 测试框架 org.junit 4；不引 kotlin.test，不读系统钟，时间戳全部入参透传。
 */
class ExcerptCardTest {

    private val ts: Long = 1700000000000L

    private fun card(
        book: String = "长恨歌",
        chapter: String = "第一回",
        text: String = "在天愿作比翼鸟，在地愿为连理枝。",
        note: String = "",
        createdAtMs: Long = ts,
    ) = ExcerptCard(bookTitle = book, chapterTitle = chapter, text = text, note = note, createdAtMs = createdAtMs)

    private fun options(
        style: CardStyle = CardStyle.Silk,
        maxChars: Int = 200,
        showNote: Boolean = true,
    ) = CardOptions(style = style, maxChars = maxChars, showNote = showNote)

    private val fmt: (Long) -> String = { ms -> "t-$ms" }

    @Test
    fun `body over limit truncates with ellipsis`() {
        val host = ExcerptCardHost()
        val longText = "字".repeat(30)
        val render = host.build(card(text = longText), options(maxChars = 25), fmt)
        assertTrue(render.body.endsWith(ExcerptCardHost.ELLIPSIS))
        assertEquals(25 + 1, render.body.length)
        assertEquals(1, host.stats.snapshot().truncated)
    }

    @Test
    fun `body within limit stays intact`() {
        val host = ExcerptCardHost()
        val render = host.build(card(text = "短正文"), options(maxChars = 200), fmt)
        assertEquals("短正文", render.body)
        assertEquals(0, host.stats.snapshot().truncated)
    }

    @Test
    fun `maxChars below lower bound clamps to twenty`() {
        val host = ExcerptCardHost()
        val longText = "字".repeat(30)
        val render = host.build(card(text = longText), options(maxChars = 5), fmt)
        assertEquals(ExcerptCardHost.MIN_CHARS + 1, render.body.length)
    }

    @Test
    fun `maxChars above upper bound clamps to two thousand`() {
        val host = ExcerptCardHost()
        val longText = "字".repeat(ExcerptCardHost.MAX_CHARS + 1)
        val render = host.build(card(text = longText), options(maxChars = 99999), fmt)
        assertEquals(ExcerptCardHost.MAX_CHARS + 1, render.body.length)
    }

    @Test
    fun `blank note ignored even when showNote on`() {
        val host = ExcerptCardHost()
        val render = host.build(card(text = "正文", note = "   "), options(showNote = true), fmt)
        assertEquals("正文", render.body)
        assertFalse(render.body.contains("注："))
    }

    @Test
    fun `non blank note appended under body`() {
        val host = ExcerptCardHost()
        val render = host.build(card(text = "正文", note = "此处存疑"), options(showNote = true), fmt)
        assertEquals("正文\n注：此处存疑", render.body)
    }

    @Test
    fun `showNote off drops note`() {
        val host = ExcerptCardHost()
        val render = host.build(card(text = "正文", note = "旁注"), options(showNote = false), fmt)
        assertEquals("正文", render.body)
    }

    @Test
    fun `footer joins book chapter and formatted timestamp`() {
        val host = ExcerptCardHost()
        val render = host.build(card(), options(), fmt)
        assertEquals("长恨歌 · 第一回 · t-$ts", render.footer)
    }

    @Test
    fun `formatMs receives the card timestamp without clock read`() {
        val host = ExcerptCardHost()
        var received: Long? = null
        val render = host.build(card(createdAtMs = 42L), options()) { received = it; "幕" }
        assertEquals(42L, received)
        assertEquals("长恨歌 · 第一回 · 幕", render.footer)
    }

    @Test
    fun `batch empty list returns empty list`() {
        val host = ExcerptCardHost()
        assertTrue(host.batch(emptyList(), options(), fmt).isEmpty())
    }

    @Test
    fun `batch keeps input order and renders each`() {
        val host = ExcerptCardHost()
        val cards = listOf(card(book = "甲", text = "文一"), card(book = "乙", text = "文二"))
        val renders = host.batch(cards, options(), fmt)
        assertEquals(listOf("甲", "乙"), renders.map { it.title })
        assertEquals(listOf("文一", "文二"), renders.map { it.body })
        assertEquals(2, host.stats.snapshot().built)
    }

    @Test
    fun `validate reports empty book title`() {
        val host = ExcerptCardHost()
        val issues = host.validate(card(book = "  "))
        assertEquals(listOf("书名不能为空"), issues)
        assertEquals(1, host.stats.snapshot().rejected)
    }

    @Test
    fun `validate reports empty body`() {
        val host = ExcerptCardHost()
        val issues = host.validate(card(text = ""))
        assertEquals(listOf("正文不能为空"), issues)
    }

    @Test
    fun `validate reports over length note`() {
        val host = ExcerptCardHost()
        val longNote = "注".repeat(ExcerptCardHost.NOTE_MAX + 1)
        val issues = host.validate(card(note = longNote))
        assertEquals(1, issues.size)
        assertTrue(issues.single().startsWith("批注超出最大长度"))
    }

    @Test
    fun `validate passes clean card with empty issue list`() {
        val host = ExcerptCardHost()
        assertTrue(host.validate(card()).isEmpty())
        assertEquals(0, host.stats.snapshot().rejected)
    }

    @Test
    fun `three styles do not alter text`() {
        val host = ExcerptCardHost()
        val base = host.build(card(), options(style = CardStyle.Silk), fmt)
        val ink = host.build(card(), options(style = CardStyle.Ink), fmt)
        val paper = host.build(card(), options(style = CardStyle.Paper), fmt)
        assertEquals(base, ink)
        assertEquals(base, paper)
    }

    @Test
    fun `stats three counters bump independently`() {
        val host = ExcerptCardHost()
        host.build(card(text = "短"), options(), fmt)
        host.build(card(text = "字".repeat(30)), options(maxChars = 25), fmt)
        host.validate(card(book = ""))
        val snap = host.stats.snapshot()
        assertEquals(2, snap.built)
        assertEquals(1, snap.truncated)
        assertEquals(1, snap.rejected)
    }

    @Test
    fun `stats merge adds per counter and leaves sources intact`() {
        val a = ExcerptCardStats().apply { bumpBuilt(2) }
        val b = ExcerptCardStats().apply { bumpTruncated(3); bumpRejected(1) }
        val merged = a.merge(b)
        assertEquals(CardStatsSnapshot(built = 2, truncated = 3, rejected = 1), merged.snapshot())
        assertEquals(CardStatsSnapshot(2, 0, 0), a.snapshot())
        assertEquals(CardStatsSnapshot(0, 3, 1), b.snapshot())
    }

    @Test
    fun `snapshot is immutable against later bumps`() {
        val stats = ExcerptCardStats()
        stats.bumpBuilt(1)
        val frozen = stats.snapshot()
        stats.bumpBuilt(4)
        stats.bumpTruncated(2)
        assertEquals(CardStatsSnapshot(1, 0, 0), frozen)
    }

    @Test
    fun `一张卡片多条缺陷逐条出提示`() {
        val host = ExcerptCardHost()
        val issues = host.validate(
            card(book = "  ", text = "", note = "注".repeat(ExcerptCardHost.NOTE_MAX + 1))
        )
        assertEquals(listOf("书名不能为空", "正文不能为空", "批注超出最大长度 500 字"), issues)
        assertEquals(1, host.stats.snapshot().rejected)
    }

    @Test
    fun `负计数不回退且空章节落款仍拼三段`() {
        val stats = ExcerptCardStats()
        stats.bumpBuilt(-5)
        stats.bumpTruncated(-2)
        stats.bumpRejected(-1)
        assertEquals(CardStatsSnapshot(0, 0, 0), stats.snapshot())

        val host = ExcerptCardHost()
        val render = host.build(card(chapter = ""), options(), fmt)
        assertEquals("长恨歌 ·  · t-$ts", render.footer)
    }
}

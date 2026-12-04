package io.legado.app.core.text.layout.searchhit

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 检索命中定位单测：逐章扫描、命中相交、上下文窗口、分页切片、统计回放。
 * 纯 JVM 夹具，不读资产、不联网、不引用 core 任何兄弟包。
 */
class SearchHitTest {

    /** ① 单章多处命中：同一章内关键词出现几次就入列几处，章节下标对齐。 */
    @Test
    fun `scan finds every occurrence in one chapter`() {
        val result = HitScan.scan(listOf("荆州在荆州城外，关羽领兵取荆州。"), "荆州", caseSensitive = true)
        assertEquals(3, result.hits.size)
        assertFalse(result.emptyKeyword)
        assertEquals(0, result.hits.first().chapterIndex)
        assertEquals("荆州", result.hits.first().matchedText)
    }

    /** ② 相邻不重叠命中：端点相接不算重叠，各计一处；真正区间相交才判 overlaps。 */
    @Test
    fun `adjacent hits do not overlap and are counted separately`() {
        val result = HitScan.scan(listOf("AAAA"), "AA", caseSensitive = true)
        assertEquals(2, result.hits.size)
        val first = result.hits[0]
        val second = result.hits[1]
        assertEquals(0, first.charStart)
        assertEquals(2, second.charStart)
        assertFalse(first.overlaps(second))

        val realOverlap = Hit(0, 0, 2, "AA")
        val other = Hit(0, 1, 3, "AA")
        assertTrue(realOverlap.overlaps(other))
    }

    /** ③ 空关键词：返回空列表并标 emptyKeyword，不抛异常。 */
    @Test
    fun `empty keyword returns empty list with flag`() {
        val result = HitScan.scan(listOf("随便一段正文"), "", caseSensitive = true)
        assertTrue(result.hits.isEmpty())
        assertTrue(result.emptyKeyword)
    }

    /** ④ 大小写开关：敏感只匹配同形；不敏感两侧归一后匹配全部大小写形态。 */
    @Test
    fun `case sensitivity switch takes effect`() {
        val text = "Jingzhou jingzhou JINGZHOU"
        val sensitive = HitScan.scan(listOf(text), "jingzhou", caseSensitive = true)
        assertEquals(1, sensitive.hits.size)
        assertEquals("jingzhou", sensitive.hits.first().matchedText)

        val insensitive = HitScan.scan(listOf(text), "jingzhou", caseSensitive = false)
        assertEquals(3, insensitive.hits.size)
    }

    /** ⑤ 窗口前后字数：中段命中，前后各取 5 字，三段文本与边界留痕逐项对齐。 */
    @Test
    fun `window keeps exact before and after char counts`() {
        val text = "abcdefghijklmnopqrstuvwxyz"
        val hit = Hit(0, 10, 13, "klm")
        val win = Context.window(text, hit, beforeChars = 5, afterChars = 5)

        assertEquals("fghij", win.beforeText)
        assertEquals("klm", win.matchedText)
        assertEquals("nopqr", win.afterText)
        assertFalse(win.headTrim)
        assertFalse(win.tailTrim)
        assertFalse(win.clamped)
        assertFalse(win.crossChapter)
    }

    /** ⑥ 章首被截：命中贴章首，前段求而不足，标 headTrim，前段留空。 */
    @Test
    fun `window at chapter head is trimmed and flagged`() {
        val text = "荆州在城外，关羽领兵。"
        val hit = Hit(0, 0, 3, "荆州")
        val win = Context.window(text, hit, beforeChars = 10, afterChars = 2)

        assertTrue(win.headTrim)
        assertEquals("", win.beforeText)
        assertFalse(win.tailTrim)
    }

    /** ⑦ 窗口字数为 0：回落默认 40 并标 clamped；回落仍按默认字数切。 */
    @Test
    fun `zero window falls back to default with clamped flag`() {
        val text = "abcdefghijklmnopqrstuvwxyz"
        val hit = Hit(0, 10, 13, "klm")
        val win = Context.window(text, hit, beforeChars = 0, afterChars = 0)

        assertTrue(win.clamped)
        assertEquals("abcdefghij", win.beforeText)
        assertEquals("nopqrstuvwxyz", win.afterText)
    }

    /** ⑧ 分页：页大小与页下标切片正确，总页数按向上取整计。 */
    @Test
    fun `page slicing and total pages are correct`() {
        val hits = (0 until 25).map { Hit(0, it, it + 1, "字") }

        val first = HitPage.page(hits, pageSize = 10, pageIndex = 0)
        assertEquals(10, first.hits.size)
        assertEquals(3, first.totalPages)
        assertFalse(first.clamped)

        val middle = HitPage.page(hits, pageSize = 10, pageIndex = 1)
        assertEquals(10, middle.hits.size)

        val last = HitPage.page(hits, pageSize = 10, pageIndex = 2)
        assertEquals(5, last.hits.size)
    }

    /** ⑨ 页下标越界：返回空页并标 outOfRange，不回绕首页；负下标同样越界。 */
    @Test
    fun `out-of-range page returns empty page with flag`() {
        val hits = (0 until 25).map { Hit(0, it, it + 1, "字") }

        val beyond = HitPage.page(hits, pageSize = 10, pageIndex = 99)
        assertTrue(beyond.outOfRange)
        assertTrue(beyond.hits.isEmpty())
        assertEquals(3, beyond.totalPages)

        val negative = HitPage.page(hits, pageSize = 10, pageIndex = -1)
        assertTrue(negative.outOfRange)
        assertTrue(negative.hits.isEmpty())
    }

    /** ⑩ 跨章命中：终点超出本章正文长度，以起点所在章切片并标 crossChapter。 */
    @Test
    fun `bleeding past chapter tail is flagged cross chapter`() {
        val text = "短章正文。"
        val hit = Hit(0, 3, 9, "跨章命中词")
        val win = Context.window(text, hit, beforeChars = 5, afterChars = 5)

        assertTrue(win.crossChapter)
        assertEquals("短章正", win.beforeText)
        assertEquals("", win.afterText)
    }

    /** ⑪ 统计回放：扫描 / 窗口 / 分页序列逐项入账，快照与独立复算一致。 */
    @Test
    fun `stats match recorded scan window and page sequence`() {
        val stats = HitStats()
        val scan = HitScan.scan(
            listOf("荆州在荆州城外，取荆州。", "本章平安无事。"),
            "荆州",
            caseSensitive = true,
        )
        stats.recordScan(scan)

        val first = scan.hits.first()
        val clampedWin = Context.window("荆州在荆州城外，取荆州。", first, beforeChars = 0, afterChars = 0)
        stats.recordWindow(clampedWin)

        val bleed = Hit(0, 3, 9, "跨章命中词")
        val bleedWin = Context.window("短章正文。", bleed, beforeChars = 5, afterChars = 5)
        stats.recordWindow(bleedWin)

        val emptyPage = HitPage.page(scan.hits, pageSize = 0, pageIndex = 99)
        stats.recordPage(emptyPage)

        stats.recordEmptyKeyword()
        stats.recordInvalid()

        val snap = stats.snapshot()
        assertEquals(3, snap.totalHits)
        assertEquals(1, snap.chapterCount)
        assertEquals(1, snap.invalid)
        assertEquals(1, snap.emptyKeyword)
        assertEquals(2, snap.clamped) // 窗口回落 1 + 页大小回落 1
        assertEquals(1, snap.outOfRange)
        assertEquals(1, snap.crossChapter)
        assertEquals(2, snap.maxHitLength)
    }

    /** 附：关键词长于章节正文跳过该章，空章节列表同样安全返回空结果。 */
    @Test
    fun `longer keyword and empty chapter list skip safely`() {
        val longKeyword = HitScan.scan(listOf("短"), "长得多的关键词", caseSensitive = true)
        assertTrue(longKeyword.hits.isEmpty())
        assertFalse(longKeyword.emptyKeyword)

        val noChapter = HitScan.scan(emptyList(), "荆州", caseSensitive = true)
        assertTrue(noChapter.hits.isEmpty())
    }

    /** 附：非法命中三态判据——章下标负、起点负、终点不大于起点；合法命中长度正确。 */
    @Test
    fun `invalid hit detection covers three bad shapes`() {
        assertTrue(Hit(-1, 0, 1, "x").invalid)
        assertTrue(Hit(0, -1, 2, "x").invalid)
        assertTrue(Hit(0, 2, 2, "x").invalid)
        assertTrue(Hit(0, 3, 2, "x").invalid)

        val valid = Hit(0, 0, 2, "荆州")
        assertFalse(valid.invalid)
        assertEquals(2, valid.length)
    }

    /** 附：章尾被截标 tailTrim；空命中列表总页数为 0，任意下标均越界。 */
    @Test
    fun `tail trim and empty hit list boundaries`() {
        val text = "前后只有六个字。"
        val hit = Hit(0, 0, 2, "前后")
        val win = Context.window(text, hit, beforeChars = 3, afterChars = 20)
        assertTrue(win.tailTrim)

        val empty = HitPage.page(emptyList(), pageSize = 20, pageIndex = 0)
        assertEquals(0, empty.totalPages)
        assertTrue(empty.outOfRange)
        assertTrue(empty.hits.isEmpty())
    }

    /** 附：页大小 ≤0 回落默认 20 并标 clamped；生效页大小与总页数对齐。 */
    @Test
    fun `page size zero falls back to default with clamped flag`() {
        val hits = (0 until 25).map { Hit(0, it, it + 1, "字") }
        val page = HitPage.page(hits, pageSize = 0, pageIndex = 0)

        assertTrue(page.clamped)
        assertEquals(20, page.effectivePageSize)
        assertEquals(2, page.totalPages)
        assertEquals(20, page.hits.size)
    }
}

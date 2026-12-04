package io.legado.app.core.text.layout.noteref

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 注号编号体系与正文↔注区双向定位单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖派单①–⑪：章内重置、全书连续、圈码成串、圈码超范围回落、五种格式、
 * 重复登记留首次、跳注区、跳正文、映射缺失返 null、空表统计为零、统计与输入一致；
 * 附页内重置、中文数字、无号空串。
 */
class NoteRefTest {

    // ① 章内重置后每章从 1 开始
    @Test
    fun `① 章内重置后每章从 1 开始`() {
        val numberer = NoteNumberer(NumberingMode.RESET_CHAPTER)

        assertEquals(1, numberer.next(chapterIndex = 0, pageOrdinal = 0))
        assertEquals(2, numberer.next(chapterIndex = 0, pageOrdinal = 0))
        assertEquals(1, numberer.next(chapterIndex = 1, pageOrdinal = 1))
        assertEquals(2, numberer.next(chapterIndex = 1, pageOrdinal = 1))
    }

    // ② 全书连续递增
    @Test
    fun `② 全书连续递增跨章不回卷`() {
        val numberer = NoteNumberer(NumberingMode.CONTINUOUS_BOOK)

        assertEquals(1, numberer.next(chapterIndex = 0, pageOrdinal = 0))
        assertEquals(2, numberer.next(chapterIndex = 0, pageOrdinal = 0))
        assertEquals(3, numberer.next(chapterIndex = 1, pageOrdinal = 1))
        assertEquals(4, numberer.next(chapterIndex = 2, pageOrdinal = 2))
    }

    // ③ 圈码格式正确（1→①，20→⑳）
    @Test
    fun `③ 圈码 1 到 20 成串正确`() {
        assertEquals("①", NoteNumbering.format(1, NoteMarkStyle.CIRCLED).mark)
        assertEquals("⑳", NoteNumbering.format(20, NoteMarkStyle.CIRCLED).mark)
        assertFalse(NoteNumbering.format(20, NoteMarkStyle.CIRCLED).fallback)
    }

    // ④ 超圈码范围回落方括号并标 fallback
    @Test
    fun `④ 超圈码范围回落方括号并标 fallback`() {
        val over21 = NoteNumbering.format(21, NoteMarkStyle.CIRCLED)
        val over30 = NoteNumbering.format(30, NoteMarkStyle.CIRCLED)

        assertEquals("〔21〕", over21.mark)
        assertTrue(over21.fallback)
        assertEquals("〔30〕", over30.mark)
        assertTrue(over30.fallback)
    }

    // ⑤ 五种格式各自成串
    @Test
    fun `⑤ 五种格式各自成串`() {
        assertEquals("③", NoteNumbering.format(3, NoteMarkStyle.CIRCLED).mark)
        assertEquals("〔3〕", NoteNumbering.format(3, NoteMarkStyle.SQUARE_BRACKET).mark)
        assertEquals("（三）", NoteNumbering.format(3, NoteMarkStyle.FULLWIDTH_PAREN).mark)
        assertEquals("***", NoteNumbering.format(3, NoteMarkStyle.ASTERISK).mark)
        assertEquals("", NoteNumbering.format(1, NoteMarkStyle.NONE).mark)
    }

    // ⑥ 重复登记只留首次并标 duplicated
    @Test
    fun `⑥ 重复登记只留首次并标 duplicated`() {
        val registry = NoteRegistry()
        registry.register("n1", chapterIndex = 0, anchorOrdinal = 0, number = 1)
        val again = registry.register("n1", chapterIndex = 0, anchorOrdinal = 1, number = 2)

        assertTrue(again.duplicated)
        assertEquals(1, registry.size())
        assertEquals(1, registry.duplicatedCount)

        val kept = registry.get("n1")
        requireNotNull(kept)
        assertEquals(0, kept.anchorOrdinal)
        assertEquals(1, kept.number)
        assertFalse(kept.duplicated)
    }

    // ⑦ jumpToNote 给注区位置
    @Test
    fun `⑦ jumpToNote 返回注区页序与注序`() {
        val jump = NoteJump(
            noteAreaIndex = mapOf("n1" to NoteAnchor(pageOrdinal = 2, noteOrdinal = 0)),
            bodyAnchorIndex = emptyMap(),
        )

        val anchor = jump.jumpToNote("n1")
        requireNotNull(anchor)
        assertEquals(2, anchor.pageOrdinal)
        assertEquals(0, anchor.noteOrdinal)
        assertEquals(1, jump.noteJumpSuccessCount)
        assertEquals(1, jump.jumpSuccessCount)
    }

    // ⑧ jumpBack 给正文位置
    @Test
    fun `⑧ jumpBack 返回正文页序与行序`() {
        val jump = NoteJump(
            noteAreaIndex = emptyMap(),
            bodyAnchorIndex = mapOf("n1" to BodyAnchor(pageOrdinal = 1, lineOrdinal = 4)),
        )

        val anchor = jump.jumpBack("n1")
        requireNotNull(anchor)
        assertEquals(1, anchor.pageOrdinal)
        assertEquals(4, anchor.lineOrdinal)
        assertEquals(1, jump.backJumpSuccessCount)
        assertEquals(1, jump.jumpSuccessCount)
    }

    // ⑨ 映射缺失返回 null 不抛
    @Test
    fun `⑨ 映射缺失返回 null 且不计成功`() {
        val jump = NoteJump(
            noteAreaIndex = mapOf("n1" to NoteAnchor(0, 0)),
            bodyAnchorIndex = mapOf("n1" to BodyAnchor(0, 0)),
        )

        assertNull(jump.jumpToNote("missing"))
        assertNull(jump.jumpBack("missing"))
        assertEquals(0, jump.jumpSuccessCount)
        assertEquals(0, jump.noteJumpSuccessCount)
        assertEquals(0, jump.backJumpSuccessCount)
    }

    // ⑩ 空登记表统计为 0
    @Test
    fun `⑩ 空登记表统计全为零`() {
        val registry = NoteRegistry()
        val stats = NoteRefStatsBuilder().build(registry, null)

        assertEquals(0, stats.noteCount)
        assertTrue(stats.perFormat.isEmpty())
        assertEquals(0, stats.fallbackCount)
        assertEquals(0, stats.duplicatedCount)
        assertEquals(0, stats.jumpSuccessCount)
        assertEquals(NoteRefStats.Empty, stats)
    }

    // ⑪ 统计与输入一致
    @Test
    fun `⑪ 统计口径与登记成串跳转输入一致`() {
        val registry = NoteRegistry()
        registry.register("n1", chapterIndex = 0, anchorOrdinal = 0, number = 1)
        registry.register("n2", chapterIndex = 0, anchorOrdinal = 1, number = 2)
        registry.register("n3", chapterIndex = 1, anchorOrdinal = 0, number = 1)
        registry.register("n1", chapterIndex = 0, anchorOrdinal = 0, number = 1) // 重复投递

        val jump = NoteJump(
            noteAreaIndex = mapOf("n1" to NoteAnchor(1, 0)),
            bodyAnchorIndex = mapOf("n2" to BodyAnchor(1, 3)),
        )

        val builder = NoteRefStatsBuilder()
        builder.record(NoteMarkStyle.CIRCLED, NoteNumbering.format(1, NoteMarkStyle.CIRCLED))
        builder.record(NoteMarkStyle.CIRCLED, NoteNumbering.format(21, NoteMarkStyle.CIRCLED))
        builder.record(NoteMarkStyle.SQUARE_BRACKET, NoteNumbering.format(3, NoteMarkStyle.SQUARE_BRACKET))

        jump.jumpToNote("n1")
        jump.jumpBack("n2")
        val stats = builder.build(registry, jump)

        assertEquals(3, stats.noteCount)
        assertEquals(1, stats.duplicatedCount)
        assertEquals(1, stats.fallbackCount)
        assertEquals(2, stats.jumpSuccessCount)
        assertEquals(2, stats.perFormat[NoteMarkStyle.CIRCLED])
        assertEquals(1, stats.perFormat[NoteMarkStyle.SQUARE_BRACKET])
        assertNull(stats.perFormat[NoteMarkStyle.ASTERISK])
    }

    // 附：页内重置进入新页从 1 开始
    @Test
    fun `附 页内重置进入新页从 1 开始`() {
        val numberer = NoteNumberer(NumberingMode.RESET_PAGE)

        assertEquals(1, numberer.next(chapterIndex = 0, pageOrdinal = 0))
        assertEquals(2, numberer.next(chapterIndex = 0, pageOrdinal = 0))
        assertEquals(1, numberer.next(chapterIndex = 0, pageOrdinal = 1))
    }

    // 附：全角括号中文数字成串
    @Test
    fun `附 全角括号中文数字十与二十一`() {
        assertEquals("（十）", NoteNumbering.format(10, NoteMarkStyle.FULLWIDTH_PAREN).mark)
        assertEquals("（二十一）", NoteNumbering.format(21, NoteMarkStyle.FULLWIDTH_PAREN).mark)
    }

    // 附：非法号不抛并标 fallback
    @Test
    fun `附 非法号成串不抛且标 fallback`() {
        val bad = NoteNumbering.format(0, NoteMarkStyle.CIRCLED)

        assertEquals("", bad.mark)
        assertTrue(bad.fallback)
    }
}

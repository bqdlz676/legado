package io.legado.app.core.notes.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 笔记模型单测：区间合法性、归一化、同区间比对、墨色索引、种类固定序、
 * 批注空白口径、时刻与摘录透传。纯 JVM 夹具，只用 org.junit，不读资产、不联网。
 * 每条用例标注「改坏哪条生产规则会让它红」。
 */
class NoteModelTest {

    /** 夹具：一条合法笔记；时刻默认 0，便于用例单独覆盖。 */
    private fun entry(
        kind: NoteKind = NoteKind.MARK,
        chapter: Int = 0,
        start: Int = 0,
        end: Int = 2,
        excerpt: String = "原文",
        note: String? = null,
        createdAt: Long = 0L,
    ) = NoteEntry(kind, NoteSpan(chapter, start, end, excerpt), note, createdAt)

    /** ① end ≤ start 判非法：相等为空区间，颠倒为反向区间，都不算有效片段。 */
    @Test
    fun `invalid when end less than or equal start`() {
        val empty = NoteSpan(0, 5, 5)
        val reversed = NoteSpan(0, 5, 3)
        val valid = NoteSpan(0, 3, 5)

        assertTrue(empty.invalid)
        assertTrue(reversed.invalid)
        assertFalse(valid.invalid)
        assertEquals(0, empty.length)
        assertEquals(-2, reversed.length)
        assertEquals(2, valid.length)
    }

    /** ② 负章序、负起点同样判非法；合法章序与起点不受影响。 */
    @Test
    fun `negative chapter or start is invalid`() {
        assertTrue(NoteSpan(-1, 0, 2).invalid)
        assertTrue(NoteSpan(0, -3, -1).invalid)
        assertFalse(NoteSpan(0, 0, 1).invalid)
    }

    /** ③ within(章长)：端点落在 [0, 章长] 内为真；终点超界、起点为负为假。 */
    @Test
    fun `within chapter length checks half open bounds`() {
        assertTrue(NoteSpan(0, 0, 4).within(4))
        assertTrue(NoteSpan(1, 2, 3).within(5))
        assertFalse(NoteSpan(0, 0, 6).within(5))
        assertFalse(NoteSpan(0, -1, 2).within(5))
    }

    /** ④ 反向拖选归一到 lo/hi，比较与合并一律以归一化端为准。 */
    @Test
    fun `reversed span normalizes lo and hi`() {
        val span = NoteSpan(0, 7, 4)
        assertEquals(4, span.lo)
        assertEquals(7, span.hi)
        // 归一化只服务比较；length 按裸区间算，反向得负数，不替入参翻正。
        assertEquals(-3, span.length)
        assertEquals(3, span.hi - span.lo)
    }

    /** ⑤ 同区间比对：反向拖选同一段判同；跨章、跨区间判不同。 */
    @Test
    fun `same range matches by normalized ends`() {
        val a = NoteSpan(0, 3, 5)
        val b = NoteSpan(0, 5, 3)
        val otherChapter = NoteSpan(1, 3, 5)
        val otherRange = NoteSpan(0, 3, 6)

        assertTrue(a.sameRangeAs(b))
        assertFalse(a.sameRangeAs(otherChapter))
        assertFalse(a.sameRangeAs(otherRange))
    }

    /** ⑥ 墨色索引：0..3 合法，越界与负值非法；of 钳回合法档。 */
    @Test
    fun `note color index valid in palette range`() {
        assertTrue(NoteColor(0).isValid)
        assertTrue(NoteColor(3).isValid)
        assertFalse(NoteColor(4).isValid)
        assertFalse(NoteColor(-1).isValid)
        assertEquals(0, NoteColor.of(-2).index)
        assertEquals(3, NoteColor.of(9).index)
    }

    /** ⑦ 四类固定次序：ORDERED 恰好四项，声明序即 MARK/THOUGHT/QUESTION/RESEARCH。 */
    @Test
    fun `note kind ordered holds four fixed kinds`() {
        assertEquals(4, NoteKind.ORDERED.size)
        assertEquals(
            listOf(NoteKind.MARK, NoteKind.THOUGHT, NoteKind.QUESTION, NoteKind.RESEARCH),
            NoteKind.ORDERED,
        )
    }

    /** ⑧ 批注空白口径：null 与纯空白都算无批注；非空白才算带批注。 */
    @Test
    fun `blank note treated as absent`() {
        assertFalse(entry(note = null).hasNote)
        assertFalse(entry(note = "   ").hasNote)
        assertTrue(entry(note = "  存疑 ").hasNote)
    }

    /** ⑨ trimmedNote：空白回 null，其余去首尾空白后留存。 */
    @Test
    fun `trimmed note drops surrounding blank`() {
        assertNull(entry(note = null).trimmedNote)
        assertNull(entry(note = " \t ").trimmedNote)
        assertEquals("存疑", entry(note = " 存疑 ").trimmedNote)
    }

    /** ⑩ 合法性委托区间：区间合法则条目合法；非法区间条目一并判废。 */
    @Test
    fun `entry valid delegates to span`() {
        assertTrue(entry(start = 0, end = 2).valid)
        assertFalse(entry(start = 5, end = 5).valid)
        assertFalse(entry(chapter = -1, start = 0, end = 2).valid)
    }

    /** ⑪ 时刻与摘录原样透传，本层不改写；种类随条目落位。 */
    @Test
    fun `kind excerpt and createdAt pass through`() {
        val e = entry(
            kind = NoteKind.RESEARCH,
            excerpt = "关关雎鸠",
            createdAt = 123456L,
        )
        assertEquals(NoteKind.RESEARCH, e.kind)
        assertEquals("关关雎鸠", e.span.excerpt)
        assertEquals(123456L, e.createdAt)
        assertEquals(0, e.span.chapterIndex)
    }
}

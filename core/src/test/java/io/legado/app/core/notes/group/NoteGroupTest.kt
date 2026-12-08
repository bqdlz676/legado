package io.legado.app.core.notes.group

import io.legado.app.core.notes.model.NoteEntry
import io.legado.app.core.notes.model.NoteKind
import io.legado.app.core.notes.model.NoteSpan
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 归类层单测：按章汇总与章内升序、非法件剔除、空组不出、四类分桶空桶省略、
 * 总数 / 分类计数 / 最长批注快照、差异三类（新增 / 删除 / 改批注）。
 * 纯 JVM 夹具，只用 org.junit。
 */
class NoteGroupTest {

    /** 夹具：一条笔记；excerpt 作身份键的一部分，逐条给不同片段便于对账。 */
    private fun entry(
        kind: NoteKind = NoteKind.MARK,
        chapter: Int = 0,
        start: Int = 0,
        end: Int = 2,
        excerpt: String = "文",
        note: String? = null,
        createdAt: Long = 0L,
    ) = NoteEntry(kind, NoteSpan(chapter, start, end, excerpt), note, createdAt)

    /** ① 按章汇总：章序升序，组索引与入参章节一致。 */
    @Test
    fun `groups ordered by chapter ascending`() {
        val groups = NoteGroup.byChapter(
            listOf(
                entry(chapter = 2, excerpt = "丙"),
                entry(chapter = 0, excerpt = "甲"),
                entry(chapter = 1, excerpt = "乙"),
            )
        )
        assertEquals(listOf(0, 1, 2), groups.map { it.chapterIndex })
        assertEquals(1, groups[0].entryCount)
    }

    /** ② 组内按起点升序；同起点再按终点、时刻兜底，不回退入参次序。 */
    @Test
    fun `entries within group sorted by position`() {
        // 半开区间 [start, end) 须 end>start 才合法；逐条给合法结束下标，避免 start>end 被判非法剔除。
        val groups = NoteGroup.byChapter(
            listOf(
                entry(chapter = 0, start = 8, end = 9, excerpt = "远"),
                entry(chapter = 0, start = 2, end = 3, excerpt = "近"),
                entry(chapter = 0, start = 5, end = 6, excerpt = "中"),
            )
        )
        assertEquals(listOf(2, 5, 8), groups[0].entries.map { it.span.charStart })
    }

    /** ③ 非法区间条目剔除，不进任何组；合法件照常入账。 */
    @Test
    fun `invalid entries are excluded from groups`() {
        val groups = NoteGroup.byChapter(
            listOf(
                entry(start = 4, end = 4, excerpt = "空"),
                entry(chapter = -1, start = 0, end = 2, excerpt = "负章"),
                entry(start = 0, end = 2, excerpt = "正件"),
            )
        )
        assertEquals(1, groups.size)
        assertEquals(1, groups[0].entryCount)
        assertEquals("正件", groups[0].entries[0].span.excerpt)
    }

    /** ④ 空输入产出空汇总，不造空组、不抛空指针。 */
    @Test
    fun `empty input yields empty groups`() {
        val groups = NoteGroup.byChapter(emptyList())
        assertTrue(groups.isEmpty())
    }

    /** ⑤ 只有非法件的章不产出空组；组列表里查不到该章。 */
    @Test
    fun `chapter with only invalid entries emits no empty group`() {
        val groups = NoteGroup.byChapter(
            listOf(
                entry(chapter = 3, start = 9, end = 1, excerpt = "反"),
                entry(chapter = 0, start = 0, end = 2, excerpt = "正"),
            )
        )
        assertEquals(listOf(0), groups.map { it.chapterIndex })
    }

    /** ⑥ 四类分桶：空桶省略，非空桶按固定种类次序输出。 */
    @Test
    fun `kind split omits empty buckets`() {
        val buckets = GroupByKind.split(
            listOf(
                entry(kind = NoteKind.THOUGHT, excerpt = "想"),
                entry(kind = NoteKind.MARK, excerpt = "圈"),
                entry(kind = NoteKind.THOUGHT, excerpt = "再想"),
            )
        )
        assertEquals(listOf(NoteKind.MARK, NoteKind.THOUGHT), buckets.map { it.kind })
        assertEquals(1, buckets[0].entryCount)
        assertEquals(2, buckets[1].entryCount)
    }

    /** ⑦ 分桶计数按 kind 精确归桶；非法件不占任何桶。 */
    @Test
    fun `bucket counts match kind`() {
        val buckets = GroupByKind.split(
            listOf(
                entry(kind = NoteKind.QUESTION, excerpt = "问"),
                entry(kind = NoteKind.RESEARCH, excerpt = "考"),
                entry(kind = NoteKind.QUESTION, start = 5, end = 4, excerpt = "坏"),
            )
        )
        assertEquals(2, buckets.size)
        assertEquals(NoteKind.QUESTION, buckets[0].kind)
        assertEquals(NoteKind.RESEARCH, buckets[1].kind)
        assertEquals(1, buckets[0].entryCount)
    }

    /** ⑧ 汇总总数只计有效件；非法件不计入 total。 */
    @Test
    fun `stats total counts valid entries only`() {
        val stats = GroupStats.summarize(
            listOf(
                entry(excerpt = "一"),
                entry(excerpt = "二"),
                entry(start = 3, end = 3, excerpt = "废"),
            )
        )
        assertEquals(2, stats.total)
    }

    /** ⑨ 各类计数：四类键全量在场，空类计 0。 */
    @Test
    fun `stats by kind covers all four with zeros`() {
        val stats = GroupStats.summarize(
            listOf(
                entry(kind = NoteKind.QUESTION, excerpt = "问"),
                entry(kind = NoteKind.QUESTION, excerpt = "再问"),
                entry(kind = NoteKind.RESEARCH, excerpt = "考"),
            )
        )
        assertEquals(0, stats.byKind.getValue(NoteKind.MARK))
        assertEquals(0, stats.byKind.getValue(NoteKind.THOUGHT))
        assertEquals(2, stats.byKind.getValue(NoteKind.QUESTION))
        assertEquals(1, stats.byKind.getValue(NoteKind.RESEARCH))
    }

    /** ⑩ 最长批注快照取批注最长者，字段回传；全无批注时快照为 null。 */
    @Test
    fun `longest note snapshot picks longest annotation`() {
        val stats = GroupStats.summarize(
            listOf(
                entry(excerpt = "短", note = "注"),
                entry(excerpt = "长段", note = "这是一条更长的批注"),
                entry(excerpt = "无注"),
            )
        )
        assertEquals("这是一条更长的批注", stats.longestNote?.note)
        assertEquals("长段", stats.longestNote?.excerpt)

        val none = GroupStats.summarize(listOf(entry(excerpt = "圈")))
        assertNull(none.longestNote)
    }

    /** ⑪ 差异：新表多出的条目进 added，旧表不出现。 */
    @Test
    fun `diff reports added entries`() {
        val old = listOf(entry(excerpt = "旧"))
        val fresh = listOf(entry(excerpt = "旧"), entry(excerpt = "新"))
        val diff = GroupDiff.diff(old, fresh)
        assertEquals(1, diff.added.size)
        assertEquals("新", diff.added[0].span.excerpt)
        assertTrue(diff.removed.isEmpty())
        assertTrue(diff.changed.isEmpty())
    }

    /** ⑫ 差异：旧表有、新表无的条目进 removed。 */
    @Test
    fun `diff reports removed entries`() {
        val old = listOf(entry(excerpt = "留"), entry(excerpt = "走"))
        val fresh = listOf(entry(excerpt = "留"))
        val diff = GroupDiff.diff(old, fresh)
        assertEquals(1, diff.removed.size)
        assertEquals("走", diff.removed[0].span.excerpt)
    }

    /** ⑬ 差异：身份一致而批注不同进 changed，旧 / 新批注分账留存。 */
    @Test
    fun `diff reports changed annotation with old and new`() {
        val old = listOf(entry(excerpt = "段", note = "初注"))
        val fresh = listOf(entry(excerpt = "段", note = "补注"))
        val diff = GroupDiff.diff(old, fresh)
        assertEquals(1, diff.changed.size)
        assertEquals("初注", diff.changed[0].oldNote)
        assertEquals("补注", diff.changed[0].newNote)
        assertTrue(diff.added.isEmpty())
        assertTrue(diff.removed.isEmpty())
    }

    /** ⑭ 两表一致时差异全空；同一身份批注去空白后相同不算改。 */
    @Test
    fun `identical tables yield empty diff`() {
        val one = listOf(entry(excerpt = "段", note = "  注  "))
        val two = listOf(entry(excerpt = "段", note = "注"))
        val diff = GroupDiff.diff(one, two)
        assertTrue(diff.isEmpty)
        assertTrue(diff.changed.isEmpty())
    }

    /** ⑮ 非法件两表都不入账：旧表非法件不记 removed，新表非法件不记 added。 */
    @Test
    fun `invalid entries do not participate in diff`() {
        val old = listOf(entry(start = 5, end = 1, excerpt = "废旧"))
        val fresh = listOf(entry(start = 7, end = 2, excerpt = "废新"))
        val diff = GroupDiff.diff(old, fresh)
        assertTrue(diff.isEmpty)
    }
}

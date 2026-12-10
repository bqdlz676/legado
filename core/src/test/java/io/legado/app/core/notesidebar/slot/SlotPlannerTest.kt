package io.legado.app.core.notesidebar.slot

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [SlotPlanner] 侧栏槽位分配单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：同章并枚 / 跨章不并、脏项剔除留痕、重复 id 保留首现、
 * 超容量降级计数槽、计数与清单恒等、同输入两次调用逐字一致。
 * 每条用例标注「改坏哪条生产规则会让它红」。
 */
class SlotPlannerTest {

    /** 夹具快捷构造候选项；章 / 页 / 落点 / id 可覆写。 */
    private fun note(
        chapter: Int = 0,
        page: Int = 0,
        offset: Int = 0,
        noteId: String = "n",
        kind: String = "k",
        placedAtMs: Long = 0L,
    ): SideNote = SideNote(chapter, page, offset, noteId, kind, placedAtMs)

    /** 夹具快捷发起分配，容量与合并开关可覆写。 */
    private fun plan(
        notes: List<SideNote>,
        maxSlots: Int = SlotPlanner.DEFAULT_MAX_SLOTS,
        mergeSameChapter: Boolean = SlotPlanner.DEFAULT_MERGE_SAME_CHAPTER,
    ) = SlotPlanner.plan(notes, maxSlots, mergeSameChapter)

    @Test
    fun `空表出空槽位且计数归零`() {
        // 红点：空表走进分组分支产出幽灵槽，或 inputCount 残留脏值。
        val outcome = plan(emptyList())
        assertEquals(0, outcome.slots.size)
        assertEquals(0, outcome.report.inputCount)
        assertEquals(0, outcome.report.allocatedSlots)
    }

    @Test
    fun `单注记落单枚正常槽且身份透传`() {
        // 红点：单注记被错并成空槽，或首落点 / 身份丢失。
        val outcome = plan(listOf(note(offset = 7, noteId = "a")))
        assertEquals(1, outcome.slots.size)
        assertEquals(1, outcome.slots.first().count)
        assertEquals(false, outcome.slots.first().downgraded)
        assertEquals(7, outcome.slots.first().firstOffset)
    }

    @Test
    fun `同章两注记合并为一枚槽计数为二`() {
        // 红点：同章注记各出一枚槽，或 mergedNotes 未计被收纳条数。
        val outcome = plan(listOf(note(chapter = 0, offset = 1, noteId = "a"), note(chapter = 0, offset = 5, noteId = "b")))
        assertEquals(1, outcome.slots.size)
        assertEquals(2, outcome.slots.first().count)
        assertEquals(1, outcome.report.mergedNotes)
    }

    @Test
    fun `跨章注记各出一枚槽不跨章合并`() {
        // 红点：章序不同的注记被并到同一枚，违反「跨章绝不并枚」口径。
        val outcome = plan(listOf(note(chapter = 0, noteId = "a"), note(chapter = 1, noteId = "b")))
        assertEquals(2, outcome.slots.size)
        assertEquals(0, outcome.slots[0].chapterIndex)
        assertEquals(1, outcome.slots[1].chapterIndex)
    }

    @Test
    fun `关闭同章合并时每条注记独占一枚候选槽`() {
        // 红点：合并开关关闭后仍按章并枚，开关未生效。
        val outcome = plan(listOf(note(chapter = 0, noteId = "a"), note(chapter = 0, noteId = "b")), mergeSameChapter = false)
        assertEquals(2, outcome.slots.size)
        assertEquals(0, outcome.report.mergedNotes)
    }

    @Test
    fun `脏章序注记剔除留痕`() {
        // 红点：chapterIndex<0 被当合法注记分配，invalidDropped 未计数。
        val outcome = plan(listOf(note(chapter = -1, noteId = "bad")))
        assertEquals(0, outcome.slots.size)
        assertEquals(1, outcome.report.invalidDropped)
    }

    @Test
    fun `负落点注记剔除留痕`() {
        // 红点：lineOffset<0 原样进分配，脏落点未拦。
        val outcome = plan(listOf(note(offset = -3, noteId = "bad")))
        assertEquals(0, outcome.slots.size)
        assertEquals(1, outcome.report.invalidDropped)
    }

    @Test
    fun `空注记 id 剔除留痕`() {
        // 红点：blank noteId 落进槽位，身份空缺不可回显。
        val outcome = plan(listOf(note(noteId = "   ")))
        assertEquals(0, outcome.slots.size)
        assertEquals(1, outcome.report.invalidDropped)
    }

    @Test
    fun `重复注记 id 保留首现后段判重剔除`() {
        // 红点：重复 id 双占槽位，或首现被后段覆盖。
        val outcome = plan(listOf(note(offset = 1, noteId = "dup"), note(offset = 4, noteId = "dup")))
        assertEquals(1, outcome.slots.size)
        assertEquals(1, outcome.slots.first().count)
        assertEquals(1, outcome.report.invalidDropped)
    }

    @Test
    fun `超出容量时溢出注记并入末位降级计数槽`() {
        // 红点：超容量注记被静默丢弃，或降级槽未标 downgraded、计数对不上。
        val outcome = plan(
            listOf(note(chapter = 0, noteId = "a"), note(chapter = 1, noteId = "b"), note(chapter = 2, noteId = "c")),
            maxSlots = 1,
        )
        assertEquals(2, outcome.slots.size)
        assertEquals(false, outcome.slots.first().downgraded)
        val downgraded = outcome.slots.last()
        assertEquals(true, downgraded.downgraded)
        assertEquals(2, downgraded.count)
        assertEquals(2, outcome.report.downgradedCount)
    }

    @Test
    fun `槽位计数与清单长度恒等`() {
        // 红点：分配过程丢身份，count 与 noteIds 长度对不上。
        val outcome = plan(listOf(note(noteId = "a"), note(chapter = 0, noteId = "b"), note(chapter = 1, noteId = "c")), maxSlots = 1)
        assertTrue(outcome.slots.all { it.countMatches })
    }

    @Test
    fun `同输入两次调用槽位与留痕逐字一致`() {
        // 红点：分配含顺序不确定遍历，两次输出不等。
        val input = listOf(note(chapter = 1, noteId = "b"), note(chapter = 0, noteId = "a"), note(chapter = 0, noteId = "c"))
        val first = plan(input)
        val second = plan(input)
        assertEquals(first.slots, second.slots)
        assertEquals(first.report.traces, second.report.traces)
    }
}

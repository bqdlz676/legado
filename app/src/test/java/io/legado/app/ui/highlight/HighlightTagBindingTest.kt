package io.legado.app.ui.highlight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 高亮标签与笔记绑定状态机单测（纯 JVM，零平台依赖）。
 *
 * 覆盖：单高亮单标签 / 单高亮多标签 / 多高亮各自绑定 / 重复绑定幂等 / 去空白比对 /
 * 解绑留空进入已解绑 / 解绑后仍有标签 / 跨高亮复用标冲突并带清单 / 空白标签拒绝 /
 * 超上限拒绝 / 纯笔记合法 / 标签笔记皆空拒绝 / 字典序稳定 / 大列表抽样 / 整体幂等重放 /
 * 冲突后原标签继续可用，以及笔记共存、摘笔记收口、冲突快照不动、事件分发等边界分支；
 * 断言落到具体计数、标签集、高亮 id 序与拒绝原因。
 */
class HighlightTagBindingTest {

    // ---------- 主路径：绑定 ----------

    @Test
    fun `single highlight with single tag reaches Bound`() {
        val state = HighlightTagBinding.bind(emptyList(), "h1", "重点", null)

        assertTrue(state is HighlightTagBindState.Bound)
        val bound = state as HighlightTagBindState.Bound
        assertEquals(1, bound.entries.size)
        assertEquals("h1", bound.entries[0].highlightId)
        assertEquals(setOf("重点"), bound.entries[0].tags)
        assertEquals(null, bound.entries[0].noteId)
    }

    @Test
    fun `single highlight keeps multiple distinct tags`() {
        val first = HighlightTagBinding.bind(emptyList(), "h1", "人物", null)
        val second = HighlightTagBinding.bind(
            (first as HighlightTagBindState.Bound).entries, "h1", "出处", null
        )

        assertTrue(second is HighlightTagBindState.Bound)
        val bound = second as HighlightTagBindState.Bound
        assertEquals(1, bound.entries.size)
        assertEquals(setOf("人物", "出处"), bound.entries[0].tags)
    }

    @Test
    fun `multiple highlights bind their own tags independently`() {
        val step1 = HighlightTagBinding.bind(emptyList(), "h1", "人物", null)
        val step2 = HighlightTagBinding.bind(
            (step1 as HighlightTagBindState.Bound).entries, "h2", "伏笔", null
        )

        assertTrue(step2 is HighlightTagBindState.Bound)
        val bound = step2 as HighlightTagBindState.Bound
        assertEquals(2, bound.entries.size)
        assertEquals(setOf("人物"), bound.entries[0].tags)
        assertEquals(setOf("伏笔"), bound.entries[1].tags)
    }

    @Test
    fun `repeat binding the same tag is idempotent and does not duplicate`() {
        val first = HighlightTagBinding.bind(emptyList(), "h1", "重点", null)
        val second = HighlightTagBinding.bind(
            (first as HighlightTagBindState.Bound).entries, "h1", "重点", null
        )

        assertTrue(second is HighlightTagBindState.Bound)
        val bound = second as HighlightTagBindState.Bound
        assertEquals(1, bound.entries.size)
        assertEquals(1, bound.entries[0].tags.size)
        assertEquals(setOf("重点"), bound.entries[0].tags)
    }

    @Test
    fun `tag names are compared after trimming whitespace`() {
        val first = HighlightTagBinding.bind(emptyList(), "h1", "  重点  ", null)
        val boundFirst = first as HighlightTagBindState.Bound
        assertEquals(setOf("重点"), boundFirst.entries[0].tags)

        val second = HighlightTagBinding.bind(boundFirst.entries, "h1", "重点", null)

        val bound = second as HighlightTagBindState.Bound
        assertEquals(1, bound.entries[0].tags.size)
        assertEquals(setOf("重点"), bound.entries[0].tags)
    }

    @Test
    fun `note and tag coexist on the same highlight`() {
        val state = HighlightTagBinding.bind(emptyList(), "h1", "人物", "note-7")

        assertTrue(state is HighlightTagBindState.Bound)
        val bound = state as HighlightTagBindState.Bound
        assertEquals(setOf("人物"), bound.entries[0].tags)
        assertEquals("note-7", bound.entries[0].noteId)
    }

    // ---------- 解绑与收口 ----------

    @Test
    fun `unbinding the last tag moves highlight to Unbound`() {
        val seeded = listOf(record("h1", "重点"))
        val state = HighlightTagBinding.unbindTag(seeded, "h1", "重点")

        assertTrue(state is HighlightTagBindState.Unbound)
        val unbound = state as HighlightTagBindState.Unbound
        assertEquals(listOf("h1"), unbound.emptyHighlightIds)
        assertTrue(unbound.entries.isEmpty())
    }

    @Test
    fun `unbinding one tag leaves the remaining tag in Bound`() {
        val seeded = listOf(record("h1", "人物", "出处"))
        val state = HighlightTagBinding.unbindTag(seeded, "h1", "人物")

        assertTrue(state is HighlightTagBindState.Bound)
        val bound = state as HighlightTagBindState.Bound
        assertEquals(1, bound.entries.size)
        assertEquals(setOf("出处"), bound.entries[0].tags)
    }

    @Test
    fun `unbinding a tag that is absent is an idempotent no-op`() {
        val seeded = listOf(record("h1", "人物"))
        val state = HighlightTagBinding.unbindTag(seeded, "h1", "不存在")

        assertTrue(state is HighlightTagBindState.Bound)
        assertEquals(seeded, (state as HighlightTagBindState.Bound).entries)
    }

    @Test
    fun `detaching note on a tag-only record keeps Bound`() {
        val seeded = listOf(record("h1", "人物", noteId = "note-3"))
        val state = HighlightTagBinding.detachNote(seeded, "h1")

        assertTrue(state is HighlightTagBindState.Bound)
        val bound = state as HighlightTagBindState.Bound
        assertEquals(setOf("人物"), bound.entries[0].tags)
        assertEquals(null, bound.entries[0].noteId)
    }

    @Test
    fun `detaching note on a note-only record moves to Unbound`() {
        val seeded = listOf(HighlightTagBindRecord("h1", emptySet(), "note-3"))
        val state = HighlightTagBinding.detachNote(seeded, "h1")

        assertTrue(state is HighlightTagBindState.Unbound)
        assertEquals(listOf("h1"), (state as HighlightTagBindState.Unbound).emptyHighlightIds)
    }

    // ---------- 跨高亮复用冲突 ----------

    @Test
    fun `reused tag across highlights yields Conflict with holder list`() {
        val seeded = listOf(record("h1", "重点"))
        val state = HighlightTagBinding.bind(seeded, "h2", "重点", null)

        assertTrue(state is HighlightTagBindState.Conflict)
        val conflict = state as HighlightTagBindState.Conflict
        assertEquals(1, conflict.reused.size)
        assertEquals("重点", conflict.reused[0].tag)
        assertEquals(listOf("h1", "h2"), conflict.reused[0].highlightIds)
    }

    @Test
    fun `conflict leaves the pre-existing snapshot unchanged`() {
        val seeded = listOf(record("h1", "重点"))
        val state = HighlightTagBinding.bind(seeded, "h2", "重点", null)

        val conflict = state as HighlightTagBindState.Conflict
        assertEquals(seeded, conflict.entries)
    }

    @Test
    fun `after conflict the original tag stays usable on its highlight`() {
        val seeded = listOf(record("h1", "重点"))
        val conflict = HighlightTagBinding.bind(seeded, "h2", "重点", null)
            as HighlightTagBindState.Conflict

        val original = conflict.entries.first { it.highlightId == "h1" }
        assertEquals(setOf("重点"), original.tags)

        val again = HighlightTagBinding.bind(conflict.entries, "h3", "重点", null)
        assertTrue(again is HighlightTagBindState.Conflict)
        assertEquals(
            listOf("h1", "h3"),
            (again as HighlightTagBindState.Conflict).reused[0].highlightIds
        )
    }

    // ---------- 拒绝边界 ----------

    @Test
    fun `blank tag name is rejected`() {
        val state = HighlightTagBinding.addTag(emptyList(), "h1", "   ")

        assertTrue(state is HighlightTagBindState.Rejected)
        val rejected = state as HighlightTagBindState.Rejected
        assertEquals(TagBindRejectReason.BLANK_TAG, rejected.reason)
    }

    @Test
    fun `tags over the per-highlight limit are rejected`() {
        val seeded = listOf(
            record("h1", *(1..HighlightTagBinding.MAX_TAGS_PER_HIGHLIGHT)
                .map { "标签$it" }.toTypedArray())
        )

        val state = HighlightTagBinding.bind(seeded, "h1", "超额标签", null)

        assertTrue(state is HighlightTagBindState.Rejected)
        val rejected = state as HighlightTagBindState.Rejected
        assertEquals(TagBindRejectReason.TAG_LIMIT_EXCEEDED, rejected.reason)
        assertTrue(rejected.message.contains(HighlightTagBinding.MAX_TAGS_PER_HIGHLIGHT.toString()))
    }

    @Test
    fun `tags at the per-highlight limit are still legal`() {
        val seeded = listOf(
            record("h1", *(1 until HighlightTagBinding.MAX_TAGS_PER_HIGHLIGHT)
                .map { "标签$it" }.toTypedArray())
        )

        val state = HighlightTagBinding.bind(seeded, "h1", "封顶标签", null)

        assertTrue(state is HighlightTagBindState.Bound)
        assertEquals(
            HighlightTagBinding.MAX_TAGS_PER_HIGHLIGHT,
            (state as HighlightTagBindState.Bound).entries[0].tags.size
        )
    }

    @Test
    fun `note-only binding without any tag is legal`() {
        val state = HighlightTagBinding.bind(emptyList(), "h1", "", "note-9")

        assertTrue(state is HighlightTagBindState.Bound)
        val bound = state as HighlightTagBindState.Bound
        assertTrue(bound.entries[0].tags.isEmpty())
        assertEquals("note-9", bound.entries[0].noteId)
    }

    @Test
    fun `note and tag both blank are rejected as empty shell`() {
        val state = HighlightTagBinding.bind(emptyList(), "h1", "  ", null)

        assertTrue(state is HighlightTagBindState.Rejected)
        val rejected = state as HighlightTagBindState.Rejected
        assertEquals(TagBindRejectReason.EMPTY_SHELL, rejected.reason)
    }

    @Test
    fun `blank note id on attach is rejected as empty shell`() {
        val state = HighlightTagBinding.attachNote(emptyList(), "h1", "   ")

        assertTrue(state is HighlightTagBindState.Rejected)
        assertEquals(
            TagBindRejectReason.EMPTY_SHELL,
            (state as HighlightTagBindState.Rejected).reason
        )
    }

    // ---------- 确定性与幂等 ----------

    @Test
    fun `output entries are sorted by highlight id lexicographically`() {
        var state: HighlightTagBindState = HighlightTagBinding.empty()
        listOf("h-c", "h-a", "h-b").forEach { id ->
            val bound = state as HighlightTagBindState.Bound
            state = HighlightTagBinding.bind(bound.entries, id, "标签-$id", null)
        }

        val bound = state as HighlightTagBindState.Bound
        assertEquals(listOf("h-a", "h-b", "h-c"), bound.entries.map { it.highlightId })
    }

    @Test
    fun `large list snapshot stays stable and sample ids are present`() {
        val seeded = (0 until 30).map { index ->
            record("h%02d".format(index), "t$index")
        }

        val state = HighlightTagBinding.bind(seeded, "h29", "追加", null)

        val bound = state as HighlightTagBindState.Bound
        assertEquals(30, bound.entries.size)
        assertEquals("h00", bound.entries.first().highlightId)
        assertEquals("h29", bound.entries.last().highlightId)
        assertTrue(bound.entries.map { it.highlightId } == bound.entries.map { it.highlightId }.sorted())
        assertEquals(setOf("t29", "追加"), bound.entries.last().tags)
    }

    @Test
    fun `replaying the same event sequence twice yields identical result`() {
        fun runOnce(): HighlightTagBindState.Bound {
            var state: HighlightTagBindState = HighlightTagBinding.empty()
            val bound0 = state as HighlightTagBindState.Bound
            state = HighlightTagBinding.bind(bound0.entries, "h1", "人物", "note-1")
            val bound1 = state as HighlightTagBindState.Bound
            state = HighlightTagBinding.bind(bound1.entries, "h1", "出处", null)
            val bound2 = state as HighlightTagBindState.Bound
            state = HighlightTagBinding.unbindTag(bound2.entries, "h1", "出处")
            return state as HighlightTagBindState.Bound
        }

        assertEquals(runOnce().entries, runOnce().entries)
    }

    @Test
    fun `apply dispatcher routes bind and unbind events`() {
        val bindEvent = HighlightTagBindEvent.BindTag("h1", "人物", null)
        val afterBind = HighlightTagBinding.apply(emptyList(), bindEvent)
        assertTrue(afterBind is HighlightTagBindState.Bound)

        val unbindEvent = HighlightTagBindEvent.UnbindTag("h1", "人物")
        val afterUnbind = HighlightTagBinding.apply(
            (afterBind as HighlightTagBindState.Bound).entries, unbindEvent
        )
        assertTrue(afterUnbind is HighlightTagBindState.Unbound)
        assertEquals(listOf("h1"), (afterUnbind as HighlightTagBindState.Unbound).emptyHighlightIds)
    }

    @Test
    fun `attach note replaces the previous note on the record`() {
        val seeded = listOf(record("h1", "人物", noteId = "note-1"))
        val state = HighlightTagBinding.attachNote(seeded, "h1", "note-2")

        assertTrue(state is HighlightTagBindState.Bound)
        val bound = state as HighlightTagBindState.Bound
        assertEquals("note-2", bound.entries[0].noteId)
        assertEquals(setOf("人物"), bound.entries[0].tags)
    }

    private fun record(id: String, vararg tags: String, noteId: String? = null) =
        HighlightTagBindRecord(id, tags.toSet(), noteId)
}

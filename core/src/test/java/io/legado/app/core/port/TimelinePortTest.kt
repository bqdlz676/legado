package io.legado.app.core.port

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [TimelinePort] 契约语义单测（FU-206，纯 JVM，零 Android / ui 依赖）。
 *
 * 本测试钉端口 KDoc 契约与 [FakeTimelinePort] 的快照 / 迁移语义；生产桥接实现见
 * app 侧 `TimelinePortAdapter`，不在本件覆盖。每条断言可失败：不断言恒真、不只断非空。
 *
 * 断言分组：① 正常 5；② 边界 5；③ 单位与参数顺序 5。
 */
class TimelinePortTest {

    private fun entry(id: String, title: String, year: Int?) = TimelineEntry(id, title, year)

    private fun port(
        entries: List<TimelineEntry> = listOf(
            entry("e1", "前 720 年", -720),
            entry("e2", "贞观元年", 627),
        ),
        selected: String? = null,
        scale: Float = 1f,
    ) = FakeTimelinePort(TimelineHostState(entries = entries, selected = selected, scale = scale))

    // ============================== ① 正常 ==============================

    @Test
    fun `snapshot replays entries selected scale`() {
        val subject = port(entries = listOf(entry("a", "起义", 1921)), selected = "a", scale = 1.5f)
        val state = subject.snapshot()
        assertEquals(1, state.entries.size)
        assertEquals("a", state.selected)
        assertEquals(1.5f, state.scale, 1e-9f)
    }

    @Test
    fun `replace entries swaps whole list`() {
        val subject = port()
        val next = listOf(entry("x", "新城", 1949))
        subject.dispatch(TimelineAction.ReplaceEntries(next))
        assertEquals(1, subject.snapshot().entries.size)
        assertEquals("x", subject.snapshot().entries[0].id)
    }

    @Test
    fun `select entry sets selected id`() {
        val subject = port()
        subject.dispatch(TimelineAction.SelectEntry("e2"))
        assertEquals("e2", subject.snapshot().selected)
    }

    @Test
    fun `apply scale sets target scale`() {
        val subject = port(scale = 1f)
        subject.dispatch(TimelineAction.ApplyScale(2f))
        assertEquals(2f, subject.snapshot().scale, 1e-9f)
    }

    @Test
    fun `port is swappable through interface type`() {
        val subject: TimelinePort = port()
        assertEquals(2, subject.snapshot().entries.size)
    }

    // ============================== ② 边界 ==============================

    @Test
    fun `empty entries list snapshot`() {
        val subject = port(entries = emptyList())
        assertTrue(subject.snapshot().entries.isEmpty())
        assertNull(subject.snapshot().selected)
    }

    @Test
    fun `select null clears selection`() {
        val subject = port(selected = "e1")
        subject.dispatch(TimelineAction.SelectEntry(null))
        assertNull(subject.snapshot().selected)
    }

    @Test
    fun `selected id not in entries is still recorded`() {
        // 端口不替调用方校验归属；查无对应条目的透出归适配层判失败态。
        val subject = port()
        subject.dispatch(TimelineAction.SelectEntry("missing"))
        assertEquals("missing", subject.snapshot().selected)
    }

    @Test
    fun `recorded actions list is a read-only copy`() {
        val subject = port()
        subject.dispatch(TimelineAction.SelectEntry("e1"))
        val snapshot = subject.recordedActions()
        subject.dispatch(TimelineAction.ApplyScale(1.25f))
        assertEquals(1, snapshot.size)
        assertEquals(2, subject.recordedActions().size)
    }

    @Test
    fun `replace entries does not alter scale`() {
        val subject = port(scale = 1.75f)
        subject.dispatch(TimelineAction.ReplaceEntries(listOf(entry("z", "末年", null))))
        assertEquals(1.75f, subject.snapshot().scale, 1e-9f)
    }

    // ============================== ③ 单位 / 参数顺序 ==============================

    @Test
    fun `entry constructor order is id title year`() {
        val e = entry("id-9", "标题", 1818)
        assertEquals("id-9", e.id)
        assertEquals("标题", e.title)
        assertEquals(1818, e.year)
    }

    @Test
    fun `host state constructor order is entries selected scale`() {
        val state = TimelineHostState(
            entries = listOf(entry("k", "文案", 333)),
            selected = "k",
            scale = 0.5f,
        )
        assertEquals(1, state.entries.size)
        assertEquals("k", state.selected)
        assertEquals(0.5f, state.scale, 1e-9f)
    }

    @Test
    fun `entry unknown year reads back null`() {
        val e = entry("n", "无年条目", null)
        assertNull(e.year)
    }

    @Test
    fun `replace entries action carries target list`() {
        val next = listOf(entry("p", "人物", -551))
        val action = TimelineAction.ReplaceEntries(next)
        assertEquals(1, action.entries.size)
        assertEquals(-551, action.entries[0].year)
    }

    @Test
    fun `set snapshot replaces whole state`() {
        val subject = port()
        val next = TimelineHostState(entries = emptyList(), selected = null, scale = 3f)
        subject.setSnapshot(next)
        assertTrue(subject.snapshot().entries.isEmpty())
        assertFalse(subject.snapshot().scale == 1f)
    }
}

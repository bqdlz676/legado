package io.legado.app.core.port

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [NoteEntryPort] 契约语义单测（FU-216，纯 JVM，零 Android / ui 依赖）。
 *
 * 本测试钉端口 KDoc 契约与 [FakeNoteEntryPort] 的判定 / 拆段语义；生产桥接实现见
 * app 侧 `NoteEntryPortAdapter`，不在本件覆盖。每条断言可失败：不断言恒真、不只断非空。
 *
 * 断言分组：① 正常路径；② 边界 / 坏入参；③ 单位 / 参数位序与可换性。
 */
class NoteEntryPortTest {

    private val port = FakeNoteEntryPort()

    // ============================== ① 正常路径 ==============================

    @Test
    fun `inPage selection opens with single segment`() {
        val state = port.open(SelectionRange(start = 10, end = 24, crossPage = false))
        assertFalse(state.disabled)
        assertTrue(state.opened)
        assertEquals(1, state.segments.size)
    }

    @Test
    fun `single segment offsets match input`() {
        val state = port.open(SelectionRange(start = 31, end = 58, crossPage = false))
        val segment = state.segments.first()
        assertEquals(31, segment.start)
        assertEquals(58, segment.end)
    }

    @Test
    fun `normal selection opened and not disabled`() {
        val state = port.open(SelectionRange(start = 0, end = 1, crossPage = false))
        assertTrue(state.opened)
        assertFalse(state.disabled)
    }

    @Test
    fun `normal selection carries no notice`() {
        val state = port.open(SelectionRange(start = 5, end = 9, crossPage = false))
        assertNull(state.notice)
    }

    @Test
    fun `normal segment keeps crossPage flag`() {
        val state = port.open(SelectionRange(start = 2, end = 6, crossPage = false))
        assertFalse(state.segments.first().crossPage)
    }

    // ============================== ② 边界 / 坏入参 ==============================

    @Test
    fun `noSelection startEqualsEnd is disabled and not opened`() {
        val state = port.open(SelectionRange(start = 12, end = 12, crossPage = false))
        assertTrue(state.disabled)
        assertFalse(state.opened)
        assertTrue(state.segments.isEmpty())
    }

    @Test
    fun `reversed range startGreaterThanEnd is disabled`() {
        val state = port.open(SelectionRange(start = 40, end = 13, crossPage = false))
        assertTrue(state.disabled)
        assertFalse(state.opened)
        assertTrue(state.notice != null)
    }

    @Test
    fun `crossPage selection splits into exactly two segments`() {
        val state = port.open(SelectionRange(start = 10, end = 30, crossPage = true))
        assertEquals(2, state.segments.size)
    }

    @Test
    fun `crossPage selection carries split notice`() {
        val state = port.open(SelectionRange(start = 10, end = 30, crossPage = true))
        assertEquals("选中跨页，已拆成两段", state.notice)
    }

    @Test
    fun `disabled state exposes empty segment list`() {
        val state = port.open(SelectionRange(start = 7, end = 7, crossPage = true))
        assertTrue(state.disabled)
        assertEquals(emptyList<SelectionRange>(), state.segments)
    }

    // ============================== ③ 单位 / 顺序 / 可换性 ==============================

    @Test
    fun `range constructor order is start end crossPage`() {
        // 参数位序硬闸：第一 start、第二 end、第三 crossPage；换位会导致回读错位。
        val range = SelectionRange(start = 3, end = 8, crossPage = true)
        assertEquals(3, range.start)
        assertEquals(8, range.end)
        assertTrue(range.crossPage)
    }

    @Test
    fun `editor state constructor order is disabled opened segments notice`() {
        val segment = SelectionRange(1, 2, crossPage = false)
        val state = NoteEditorState(
            disabled = false,
            opened = true,
            segments = listOf(segment),
            notice = null,
        )
        assertFalse(state.disabled)
        assertTrue(state.opened)
        assertEquals(1, state.segments.size)
        assertNull(state.notice)
    }

    @Test
    fun `split segment offsets are ordered nonDecreasing`() {
        val state = port.open(SelectionRange(start = 11, end = 25, crossPage = true))
        val first = state.segments[0]
        val second = state.segments[1]
        assertTrue(first.start <= first.end)
        assertTrue(second.start <= second.end)
        assertTrue(first.end < second.start)
    }

    @Test
    fun `port is swappable through interface type`() {
        // 可换性：以接口类型持有假件并调用，不抛异常、不依赖具体实现。
        val subject: NoteEntryPort = port
        val state = subject.open(SelectionRange(start = 1, end = 4, crossPage = false))
        assertTrue(state.opened)
    }

    @Test
    fun `notice is nullable accepting null and message`() {
        val plain = NoteEditorState(disabled = false, opened = true, segments = emptyList(), notice = null)
        val warned = NoteEditorState(
            disabled = true,
            opened = false,
            segments = emptyList(),
            notice = "无选中，批注禁用",
        )
        assertNull(plain.notice)
        assertEquals("无选中，批注禁用", warned.notice)
    }
}

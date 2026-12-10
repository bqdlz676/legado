package io.legado.app.core.host.toccurrent

import io.legado.app.core.host.toccurrent.ChapterRef
import io.legado.app.core.host.toccurrent.CurrentEvent
import io.legado.app.core.host.toccurrent.CurrentMark
import io.legado.app.core.host.toccurrent.CurrentStage
import io.legado.app.core.host.toccurrent.TocCurrentHost
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 当前章定位状态机单测：逐条对照派单 §3 判据，断言均为具体值——改坏行为即变红。
 */
class TocCurrentHostTest {

    private fun host() = TocCurrentHost()

    private fun sample(): List<ChapterRef> = listOf(
        ChapterRef("c0", 0, "第一章"),
        ChapterRef("c1", 1, "第二章"),
        ChapterRef("c2", 2, "第三章"),
    )

    @Test
    fun `set chapters settles ready with no active selection`() {
        val h = host()
        h.dispatch(CurrentEvent.SetChapters(sample()))
        assertEquals(CurrentStage.Ready, h.stage)
        assertNull(h.state.currentId)
        assertNull(h.state.scrollTarget)
        assertEquals(0, h.state.volumeIndex)
    }

    @Test
    fun `read position resolves chapter id and full list index`() {
        val h = host()
        h.dispatch(CurrentEvent.SetChapters(sample()))
        h.dispatch(CurrentEvent.ReadPosition(1, 0.5))
        assertEquals("c1", h.state.currentId)
        assertEquals(1, h.state.scrollTarget)
    }

    @Test
    fun `negative index clamps to first chapter and marks clamped`() {
        val h = host()
        h.dispatch(CurrentEvent.SetChapters(sample()))
        h.dispatch(CurrentEvent.ReadPosition(-3, 0.2))
        assertEquals("c0", h.state.currentId)
        assertEquals(0, h.state.scrollTarget)
        assertEquals(CurrentMark.CLAMPED, h.lastMark)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `over range index clamps to last chapter`() {
        val h = host()
        h.dispatch(CurrentEvent.SetChapters(sample()))
        h.dispatch(CurrentEvent.ReadPosition(99, 0.8))
        assertEquals("c2", h.state.currentId)
        assertEquals(2, h.state.scrollTarget)
        assertEquals(CurrentMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `offset ratio outside zero one clamps both sides`() {
        val h = host()
        h.dispatch(CurrentEvent.SetChapters(sample()))
        h.dispatch(CurrentEvent.ReadPosition(0, -0.2))
        assertEquals(CurrentMark.CLAMPED, h.lastMark)
        h.dispatch(CurrentEvent.ReadPosition(0, 1.7))
        assertEquals(CurrentMark.CLAMPED, h.lastMark)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `duplicate id keeps first occurrence and counts deduped`() {
        val h = host()
        val raw = listOf(
            ChapterRef("dup", 0, "旧版标题"),
            ChapterRef("c1", 1, "第二章"),
            ChapterRef("dup", 2, "新版标题"),
        )
        h.dispatch(CurrentEvent.SetChapters(raw))
        assertEquals(CurrentStage.Degraded, h.stage)
        assertEquals(1, h.stats.dedupedCount)
        assertNull(h.state.scrollTarget)
    }

    @Test
    fun `volume index computed from caller boundaries`() {
        val h = host()
        val chapters = (0 until 6).map { ChapterRef("c$it", it, "第${it + 1}章") }
        h.dispatch(CurrentEvent.SetChapters(chapters, volumeBoundaries = listOf(2, 4)))
        h.dispatch(CurrentEvent.ReadPosition(0, 0.1))
        assertEquals(0, h.state.volumeIndex)
        h.dispatch(CurrentEvent.ReadPosition(3, 0.1))
        assertEquals(1, h.state.volumeIndex)
        h.dispatch(CurrentEvent.ReadPosition(5, 0.1))
        assertEquals(2, h.state.volumeIndex)
    }

    @Test
    fun `missing boundaries keeps whole book one volume`() {
        val h = host()
        h.dispatch(CurrentEvent.SetChapters(sample()))
        h.dispatch(CurrentEvent.ReadPosition(2, 0.9))
        assertEquals(0, h.state.volumeIndex)
    }

    @Test
    fun `select existing id anchors current and scroll target`() {
        val h = host()
        h.dispatch(CurrentEvent.SetChapters(sample()))
        h.dispatch(CurrentEvent.Select("c2"))
        assertEquals("c2", h.state.currentId)
        assertEquals(2, h.state.scrollTarget)
    }

    @Test
    fun `select unknown id does nothing and marks invalid`() {
        val h = host()
        h.dispatch(CurrentEvent.SetChapters(sample()))
        h.dispatch(CurrentEvent.Select("ghost"))
        assertEquals(CurrentMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
        assertNull(h.state.currentId)
        assertNull(h.state.scrollTarget)
    }

    @Test
    fun `empty chapters settles empty`() {
        val h = host()
        h.dispatch(CurrentEvent.SetChapters(emptyList()))
        assertEquals(CurrentStage.Empty, h.stage)
        assertNull(h.state.currentId)
    }

    @Test
    fun `data missing settles failed with reason`() {
        val h = host()
        h.dispatch(CurrentEvent.DataMissing("chapters offline"))
        assertEquals(CurrentStage.Failed, h.stage)
        assertEquals("chapters offline", h.reason)
        assertEquals(CurrentMark.INVALID, h.lastMark)
    }

    @Test
    fun `dedup keeps first slot and later occurrence resolves to first`() {
        val h = host()
        val raw = listOf(
            ChapterRef("dup", 0, "旧版标题"),
            ChapterRef("dup", 1, "新版标题"),
        )
        h.dispatch(CurrentEvent.SetChapters(raw))
        h.dispatch(CurrentEvent.Select("dup"))
        assertEquals("dup", h.state.currentId)
        assertEquals(0, h.state.scrollTarget)
        assertEquals(CurrentMark.PLAIN, h.lastMark)
    }

    // 主路径：偏移比 0.0 等号为非负下限，不触发钳制，常规 PLAIN 落账。
    @Test
    fun `ratio zero equal lower bound not clamped`() {
        val h = host()
        h.dispatch(CurrentEvent.SetChapters(sample()))
        h.dispatch(CurrentEvent.ReadPosition(1, 0.0))
        assertEquals(CurrentMark.PLAIN, h.lastMark)
        assertEquals(0, h.stats.clampedCount)
    }

    // 边界：偏移比 1.0 等号为上限，不触发钳制，常规 PLAIN 落账。
    @Test
    fun `ratio one equal upper bound not clamped`() {
        val h = host()
        h.dispatch(CurrentEvent.SetChapters(sample()))
        h.dispatch(CurrentEvent.ReadPosition(1, 1.0))
        assertEquals(CurrentMark.PLAIN, h.lastMark)
        assertEquals(0, h.stats.clampedCount)
    }
}

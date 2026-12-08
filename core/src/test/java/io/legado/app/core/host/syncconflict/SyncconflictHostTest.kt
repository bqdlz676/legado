package io.legado.app.core.host.syncconflict

import io.legado.app.core.host.syncconflict.ConflictEntry
import io.legado.app.core.host.syncconflict.ConflictEvent
import io.legado.app.core.host.syncconflict.ConflictMark
import io.legado.app.core.host.syncconflict.ConflictStage
import io.legado.app.core.host.syncconflict.SideValue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 冲突判定纯 JVM 单测：断言均为具体值——改坏行为即变红。 */
class SyncconflictHostTest {

    private fun host() = SyncconflictHost()

    private fun judge(
        h: SyncconflictHost,
        local: List<ConflictEntry> = emptyList(),
        remote: List<ConflictEntry> = emptyList(),
        baseline: List<ConflictEntry> = emptyList(),
        nowMs: Long = 1000L,
    ) {
        h.dispatch(ConflictEvent.Judge(local, remote, baseline, nowMs))
    }

    @Test
    fun `initial state empty with zero counts`() {
        val h = host()
        assertEquals(0, h.state.conflictCount)
        assertEquals(0, h.state.cleanCount)
        assertEquals(ConflictStage.Empty, h.stage)
    }

    @Test
    fun `both changed different times judged conflict`() {
        val h = host()
        judge(
            h,
            local = listOf(ConflictEntry("a", 120L, "l")),
            remote = listOf(ConflictEntry("a", 110L, "r")),
            baseline = listOf(ConflictEntry("a", 100L, "b")),
        )
        assertEquals(1, h.state.conflictCount)
        assertEquals("local", h.state.records.getValue("a").winner)
        assertEquals("conflict", h.state.records.getValue("a").status)
        assertEquals(ConflictMark.CONFLICT, h.lastMark)
    }

    @Test
    fun `conflict winner remote when remote later`() {
        val h = host()
        judge(
            h,
            local = listOf(ConflictEntry("a", 110L, "l")),
            remote = listOf(ConflictEntry("a", 160L, "r")),
            baseline = listOf(ConflictEntry("a", 100L, "b")),
        )
        assertEquals("remote", h.state.records.getValue("a").winner)
    }

    @Test
    fun `local only changed keeps local fresh`() {
        val h = host()
        judge(
            h,
            local = listOf(ConflictEntry("a", 120L, "l")),
            remote = listOf(ConflictEntry("a", 100L, "b")),
            baseline = listOf(ConflictEntry("a", 100L, "b")),
        )
        assertEquals(1, h.state.localWon)
        assertEquals(0, h.state.conflictCount)
        assertEquals("local-fresh", h.state.records.getValue("a").status)
    }

    @Test
    fun `remote only changed keeps remote fresh`() {
        val h = host()
        judge(
            h,
            local = listOf(ConflictEntry("a", 100L, "b")),
            remote = listOf(ConflictEntry("a", 130L, "r")),
            baseline = listOf(ConflictEntry("a", 100L, "b")),
        )
        assertEquals(1, h.state.remoteWon)
        assertEquals("remote-fresh", h.state.records.getValue("a").status)
    }

    @Test
    fun `unchanged baseline retained as clean`() {
        val h = host()
        judge(
            h,
            local = listOf(ConflictEntry("a", 100L, "b")),
            remote = listOf(ConflictEntry("a", 100L, "b")),
            baseline = listOf(ConflictEntry("a", 100L, "b")),
        )
        assertEquals(1, h.state.cleanCount)
        assertEquals("baseline", h.state.records.getValue("a").winner)
    }

    @Test
    fun `both changed same time not conflict and keeps local`() {
        val h = host()
        judge(
            h,
            local = listOf(ConflictEntry("a", 120L, "l")),
            remote = listOf(ConflictEntry("a", 120L, "r")),
            baseline = listOf(ConflictEntry("a", 100L, "b")),
        )
        assertEquals(0, h.state.conflictCount)
        assertEquals(1, h.state.localWon)
    }

    @Test
    fun `missing baseline local only marks absent`() {
        val h = host()
        judge(h, local = listOf(ConflictEntry("a", 90L, "l")))
        assertEquals(1, h.state.localWon)
        assertTrue(h.state.records.getValue("a").baseline is SideValue.Absent)
    }

    @Test
    fun `blank key dropped and degrades`() {
        val h = host()
        judge(
            h,
            local = listOf(ConflictEntry(" ", 100L, "x"), ConflictEntry("a", 100L, "l")),
        )
        assertEquals(1, h.stats.invalidCount)
        assertEquals(1, h.state.records.size)
        assertEquals(ConflictStage.Degraded, h.stage)
    }

    @Test
    fun `negative nowMs fails`() {
        val h = host()
        judge(h, local = listOf(ConflictEntry("a", 100L, "l")), nowMs = -1L)
        assertEquals(1, h.stats.invalidCount)
        assertEquals(ConflictMark.INVALID, h.lastMark)
        assertEquals(ConflictStage.Failed, h.stage)
    }

    @Test
    fun `reset restores defaults and empty stage`() {
        val h = host()
        judge(
            h,
            local = listOf(ConflictEntry("a", 120L, "l")),
            remote = listOf(ConflictEntry("a", 110L, "r")),
            baseline = listOf(ConflictEntry("a", 100L, "b")),
        )
        h.dispatch(ConflictEvent.Reset)
        assertEquals(0, h.state.conflictCount)
        assertTrue(h.state.records.isEmpty())
        assertEquals(ConflictStage.Empty, h.stage)
    }

    // 主路径：条目修改时刻 0L 等号非负下限，合法入排，本地新增记 local-fresh。
    @Test
    fun `zero modified time accepted lower bound`() {
        val h = host()
        judge(h, local = listOf(ConflictEntry("a", 0L, "l")))
        assertEquals(1, h.state.localWon)
        assertTrue(h.state.records.containsKey("a"))
    }

    // 边界：判定 nowMs 为 0L 等号非负下限，合法不判非法，落本地新增。
    @Test
    fun `zero nowMs accepted lower bound`() {
        val h = host()
        judge(h, local = listOf(ConflictEntry("a", 100L, "l")), nowMs = 0L)
        assertEquals(ConflictStage.Ready, h.stage)
        assertEquals(1, h.state.localWon)
    }
}

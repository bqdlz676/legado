package io.legado.app.core.host.exportblank

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 空态判定单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 * 框架仅用 org.junit 4，未引入内置测试断言库。
 */
class ExportblankHostTest {

    private fun host() = ExportblankHost()

    private fun assess(
        h: ExportblankHost,
        marks: Int,
        range: Int,
        dups: Int,
        total: Int,
    ) = h.dispatch(BlankEvent.Assess(markCount = marks, rangeCount = range, duplicateCount = dups, totalCount = total))

    @Test
    fun `zero total lands in no marks blank`() {
        val h = host()
        val r = assess(h, marks = 0, range = 0, dups = 0, total = 0)
        assertEquals(BlankKind.NO_MARKS, r.advice.kind)
        assertEquals("blank.mark.none", r.advice.copyKey)
        assertEquals("先在正文中长按划出第一条批注。", r.advice.suggestion)
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals(BlankVerdict.NO_MARK, h.lastMark)
    }

    @Test
    fun `marks exist but range empty lands in range blank`() {
        val h = host()
        val r = assess(h, marks = 5, range = 0, dups = 0, total = 5)
        assertEquals(BlankKind.RANGE_EMPTY, r.advice.kind)
        assertEquals("blank.range.empty", r.advice.copyKey)
        assertEquals("调整章节区间或重新勾选要导出的划线。", r.advice.suggestion)
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals(BlankVerdict.RANGE, h.lastMark)
    }

    @Test
    fun `all entries duplicated lands in all duplicates blank`() {
        val h = host()
        val r = assess(h, marks = 4, range = 4, dups = 4, total = 4)
        assertEquals(BlankKind.ALL_DUPLICATES, r.advice.kind)
        assertEquals("blank.duplicate.all", r.advice.copyKey)
        assertEquals("去除重复划线后再导出，或仅保留首条批注。", r.advice.suggestion)
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals(BlankVerdict.DUP, h.lastMark)
    }

    @Test
    fun `consistent counts land in ready state`() {
        val h = host()
        val r = assess(h, marks = 6, range = 5, dups = 1, total = 6)
        assertEquals(BlankKind.NONE, r.advice.kind)
        assertEquals("blank.ready", r.advice.copyKey)
        assertEquals("内容齐备，可执行导出。", r.advice.suggestion)
        assertEquals(BlankStage.Ready, h.stage)
        assertEquals(BlankVerdict.READY, h.lastMark)
    }

    @Test
    fun `negative mark count is degraded invalid`() {
        val h = host()
        assess(h, marks = -1, range = 0, dups = 0, total = 0)
        assertEquals(BlankStage.Degraded, h.stage)
        assertEquals(BlankVerdict.INVALID, h.lastMark)
        assertEquals("blank.invalid", h.report.advice.copyKey)
    }

    @Test
    fun `negative range count is degraded invalid`() {
        val h = host()
        assess(h, marks = 3, range = -2, dups = 0, total = 3)
        assertEquals(BlankStage.Degraded, h.stage)
        assertEquals("计数异常，请刷新后重试。", h.report.advice.suggestion)
    }

    @Test
    fun `negative duplicate count is degraded invalid`() {
        val h = host()
        assess(h, marks = 3, range = 3, dups = -1, total = 3)
        assertEquals(BlankStage.Degraded, h.stage)
    }

    @Test
    fun `negative total count is degraded invalid`() {
        val h = host()
        assess(h, marks = 3, range = 3, dups = 0, total = -5)
        assertEquals(BlankStage.Degraded, h.stage)
    }

    @Test
    fun `data missing lands in failed stage with reason`() {
        val h = host()
        h.dispatch(BlankEvent.DataMissing("批注库不可读"))
        assertEquals(BlankStage.Failed, h.stage)
        assertEquals("批注库不可读", h.reason)
    }

    @Test
    fun `reset clears report back to empty`() {
        val h = host()
        assess(h, marks = 0, range = 0, dups = 0, total = 0)
        h.dispatch(BlankEvent.Reset)
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals("", h.report.advice.copyKey)
        assertEquals(0, h.report.markCount)
    }

    @Test
    fun `stats counters bump independently and snapshot stays immutable`() {
        var s = ExportblankStats.Empty
        s = s.bumpEvent(3).bumpNoMarks(1).bumpRangeEmpty(1).bumpAllDuplicates(1).bumpReady(2)
        val snap = s.snapshot()
        assertEquals(3, snap.eventTotal)
        assertEquals(1, snap.noMarks)
        assertEquals(1, snap.rangeEmpty)
        assertEquals(1, snap.allDuplicates)
        assertEquals(2, snap.readyCount)
        s = s.bumpReady(3)
        assertEquals(2, snap.readyCount)
        assertEquals(5, s.snapshot().readyCount)
    }

    @Test
    fun `no marks counter recorded after assess`() {
        val h = host()
        assess(h, marks = 0, range = 0, dups = 0, total = 0)
        assertEquals(1, h.stats.snapshot().noMarks)
    }

    @Test
    fun `range empty counter recorded after assess`() {
        val h = host()
        assess(h, marks = 5, range = 0, dups = 0, total = 5)
        assertEquals(1, h.stats.snapshot().rangeEmpty)
    }

    @Test
    fun `all duplicates counter recorded after assess`() {
        val h = host()
        assess(h, marks = 4, range = 4, dups = 4, total = 4)
        assertEquals(1, h.stats.snapshot().allDuplicates)
    }

    @Test
    fun `ready counter recorded after assess`() {
        val h = host()
        assess(h, marks = 6, range = 5, dups = 1, total = 6)
        assertEquals(1, h.stats.snapshot().readyCount)
    }

    @Test
    fun `空原因回落占位且复位保留累计统计`() {
        val h = host()
        h.dispatch(BlankEvent.DataMissing(""))
        assertEquals("source-missing", h.reason)
        assess(h, marks = 6, range = 5, dups = 1, total = 6)
        h.dispatch(BlankEvent.Reset)
        // eventTotal 计收到的每条事件：DataMissing + Assess + Reset 共 3 条；Reset 不清累计统计
        assertEquals(3, h.stats.snapshot().eventTotal)
        assertEquals(1, h.stats.snapshot().readyCount)
        assertEquals(BlankStage.Empty, h.stage)
    }

    @Test
    fun `统计合并逐字段相加且零元不变`() {
        val a = ExportblankStats.Empty.bumpNoMarks(1).bumpReady(2)
        val b = ExportblankStats.Empty.bumpRangeEmpty(1).bumpReady(1)
        val merged = a.merge(b)
        assertEquals(1, merged.noMarks)
        assertEquals(1, merged.rangeEmpty)
        assertEquals(3, merged.readyCount)
        assertEquals(ExportblankStats.Empty, ExportblankStats.Empty.merge(ExportblankStats.Empty))
    }
}

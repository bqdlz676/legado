package io.legado.app.core.host.statblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** statblank 统计空态纯 JVM 单测；纯函数入参，断言均为具体值。 */
class StatblankHostTest {

    private fun day(day: Int, minutes: Int) = BlankDay(dayIndex = day, minutes = minutes)

    private fun evaluate(days: List<BlankDay>): StatblankHost {
        val host = StatblankHost()
        host.accept(BlankEvent.Evaluate(days))
        return host
    }

    @Test
    fun `empty source yields no record view`() {
        val host = evaluate(emptyList())
        val result = host.accept(BlankEvent.Evaluate(emptyList()))
        assertEquals(BlankMark.EmptySource, result.mark)
        assertEquals(BlankStage.Empty, host.stage())
        assertEquals(BlankKind.NoRecord, result.view.kind)
        assertEquals("stat.blank.no_record", result.view.textKey)
        assertEquals("stat.blank.suggest.open_book", result.view.suggestionKey)
    }

    @Test
    fun `single zero minute day is less than one day`() {
        val host = evaluate(listOf(day(0, 0)))
        val view = host.view()
        assertEquals(BlankKind.LessThanOneDay, view.kind)
        assertEquals("stat.blank.less_than_one_day", view.textKey)
        assertEquals("stat.blank.suggest.keep_reading", view.suggestionKey)
        assertEquals(BlankStage.Ready, host.stage())
    }

    @Test
    fun `single positive minute day is less than one day`() {
        val host = evaluate(listOf(day(3, 25)))
        assertEquals(BlankKind.LessThanOneDay, host.view().kind)
        assertEquals(BlankStage.Ready, host.stage())
    }

    @Test
    fun `all negative records yield corrupted view`() {
        val host = evaluate(listOf(day(0, -5), day(1, -2)))
        val result = host.accept(BlankEvent.Evaluate(listOf(day(0, -5), day(1, -2))))
        assertEquals(BlankMark.Invalid, result.mark)
        assertEquals(BlankStage.Failed, host.stage())
        assertEquals(BlankKind.Corrupted, result.view.kind)
        assertEquals("stat.blank.corrupted", result.view.textKey)
        assertEquals("stat.blank.suggest.reindex", result.view.suggestionKey)
    }

    @Test
    fun `duplicate day index counts as corrupt`() {
        val host = evaluate(listOf(day(2, 10), day(2, 20)))
        val result = host.accept(BlankEvent.Evaluate(listOf(day(2, 10), day(2, 20))))
        assertEquals(BlankMark.Degraded, result.mark)
        assertEquals(BlankStage.Degraded, host.stage())
        assertEquals(BlankKind.LessThanOneDay, result.view.kind)
    }

    @Test
    fun `mixed corrupt and valid records degrade`() {
        val host = evaluate(listOf(day(0, 10), day(1, -3)))
        val result = host.accept(BlankEvent.Evaluate(listOf(day(0, 10), day(1, -3))))
        assertEquals(BlankMark.Degraded, result.mark)
        assertEquals(BlankStage.Degraded, host.stage())
        assertTrue(result.view.detail.isNotEmpty())
    }

    @Test
    fun `all duplicates fail as corrupted`() {
        val host = evaluate(listOf(day(4, 5), day(4, 6), day(4, 7)))
        assertEquals(BlankMark.Degraded, host.accept(BlankEvent.Evaluate(listOf(day(4, 5), day(4, 6), day(4, 7)))).mark)
        assertEquals(BlankStage.Degraded, host.stage())
    }

    @Test
    fun `reset returns to baseline no record view`() {
        val host = evaluate(listOf(day(0, -1)))
        host.accept(BlankEvent.Reset)
        assertEquals(BlankKind.NoRecord, host.view().kind)
        assertEquals(BlankStage.Empty, host.stage())
    }

    @Test
    fun `detail string is non null`() {
        val host = evaluate(listOf(day(1, 8), day(2, -4)))
        assertTrue(host.view().detail.isNotEmpty())
    }

    @Test
    fun `stats bucket counts blank kinds`() {
        val host = evaluate(listOf(day(0, 0)))
        host.accept(BlankEvent.Evaluate(emptyList()))
        host.accept(BlankEvent.Evaluate(listOf(day(1, -1))))
        val s = host.stats().snapshot()
        assertEquals(1, s["lessThanDay"])
        assertEquals(1, s["noRecord"])
        assertEquals(1, s["corrupted"])
    }

    @Test
    fun `two zero minute days are still less than one day`() {
        val host = evaluate(listOf(day(0, 0), day(1, 0)))
        assertEquals(BlankKind.LessThanOneDay, host.view().kind)
        assertEquals(BlankStage.Ready, host.stage())
    }

    @Test
    fun `corrupted keys match fixed contract`() {
        val host = evaluate(listOf(day(0, -1)))
        assertEquals("stat.blank.corrupted", host.view().textKey)
        assertEquals("stat.blank.suggest.reindex", host.view().suggestionKey)
    }

    @Test
    fun `view snapshot stays immutable after re evaluate`() {
        val host = evaluate(listOf(day(0, 0)))
        val snap = host.view()
        host.accept(BlankEvent.Evaluate(listOf(day(1, -1))))
        assertEquals(BlankKind.LessThanOneDay, snap.kind)
        assertEquals(BlankKind.Corrupted, host.view().kind)
    }

    @Test
    fun `clean valid record marks ready`() {
        val host = evaluate(listOf(day(5, 12)))
        assertEquals(BlankMark.Ok, host.accept(BlankEvent.Evaluate(listOf(day(5, 12)))).mark)
        assertEquals(BlankStage.Ready, host.stage())
    }

    // 主路径：仅一条记录压在条数下限等号，零分钟合法，归不足一天，落 Ready。
    @Test
    fun `single record at count lower bound less than one day`() {
        val host = evaluate(listOf(day(7, 0)))
        assertEquals(BlankKind.LessThanOneDay, host.view().kind)
        assertEquals(BlankStage.Ready, host.stage())
    }

    // 边界：两日正数记录越过「仅一天」阈值，归无记录口径，落 Ready。
    @Test
    fun `two positive days cross single day threshold`() {
        val host = evaluate(listOf(day(0, 10), day(1, 20)))
        assertEquals(BlankKind.NoRecord, host.view().kind)
        assertEquals(BlankMark.Ok, host.accept(BlankEvent.Evaluate(listOf(day(0, 10), day(1, 20)))).mark)
        assertEquals(BlankStage.Ready, host.stage())
    }
}

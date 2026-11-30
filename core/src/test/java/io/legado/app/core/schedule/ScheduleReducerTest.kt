package io.legado.app.core.schedule

import io.legado.app.core.schedule.ScheduleContract.CompletionRecord
import io.legado.app.core.schedule.ScheduleContract.ScheduleState
import io.legado.app.core.schedule.ScheduleContract.ScheduleUnit
import io.legado.app.core.schedule.ScheduleContract.ScheduleRule
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * D20 排班迁移器单测（纯 JVM）。
 *
 * 断言回源 `ScheduleReducer.kt` 各动作 KDoc 语义：upsert / 幂等更新删除 / 连带清记录 /
 * 同日回执去重覆盖 / 未知单元不入库 / 整体回流替换；不锁内部私有函数与临时集合顺序。
 */
class ScheduleReducerTest {

    private val day = LocalDate.of(2026, 11, 30)

    private fun unit(id: String, start: LocalDate = day.minusDays(7)) = ScheduleUnit(
        id = id,
        title = "计划$id",
        startDate = start,
        endDate = null,
        rule = ScheduleRule.Daily,
    )

    private fun record(unitId: String, date: LocalDate = day, at: Long = 1_000L) =
        CompletionRecord(unitId = unitId, date = date, completedAt = at)

    private fun state(units: List<ScheduleUnit>, records: List<CompletionRecord> = emptyList()) =
        ScheduleState(units = units, records = records)

    @Test
    fun `add unit appends new unit`() {
        val next = ScheduleReducer.reduce(state(listOf(unit("a"))), ScheduleContract.ScheduleAction.AddUnit(unit("b")))
        assertEquals(listOf("a", "b"), next.units.map { it.id })
    }

    @Test
    fun `add unit with same id upsert replaces old unit`() {
        val replaced = unit("a").copy(title = "改后标题")
        val next = ScheduleReducer.reduce(state(listOf(unit("a"))), ScheduleContract.ScheduleAction.AddUnit(replaced))
        assertEquals(1, next.units.size)
        assertEquals("改后标题", next.units.first().title)
    }

    @Test
    fun `update existing unit replaces it`() {
        val next = ScheduleReducer.reduce(
            state(listOf(unit("a"))),
            ScheduleContract.ScheduleAction.UpdateUnit(unit("a").copy(title = "更新标题")),
        )
        assertEquals("更新标题", next.units.first().title)
    }

    @Test
    fun `update unknown unit leaves state unchanged`() {
        val before = state(listOf(unit("a")))
        val next = ScheduleReducer.reduce(before, ScheduleContract.ScheduleAction.UpdateUnit(unit("b")))
        assertEquals(before, next)
    }

    @Test
    fun `remove unit deletes unit and its completion records`() {
        val before = state(
            units = listOf(unit("a"), unit("b")),
            records = listOf(record("a"), record("b")),
        )
        val next = ScheduleReducer.reduce(before, ScheduleContract.ScheduleAction.RemoveUnit("a"))
        assertEquals(listOf("b"), next.units.map { it.id })
        assertEquals(listOf("b"), next.records.map { it.unitId })
    }

    @Test
    fun `remove unknown unit leaves state unchanged`() {
        val before = state(listOf(unit("a")), listOf(record("a")))
        val next = ScheduleReducer.reduce(before, ScheduleContract.ScheduleAction.RemoveUnit("ghost"))
        assertEquals(before, next)
    }

    @Test
    fun `mark done stores record for known unit`() {
        val next = ScheduleReducer.reduce(
            state(listOf(unit("a"))),
            ScheduleContract.ScheduleAction.MarkDone("a", day, 2_000L),
        )
        assertEquals(1, next.records.size)
        assertEquals(day, next.records.first().date)
        assertEquals(2_000L, next.records.first().completedAt)
    }

    @Test
    fun `mark done same unit same day overwrites without duplicate`() {
        val before = ScheduleReducer.reduce(
            state(listOf(unit("a"))),
            ScheduleContract.ScheduleAction.MarkDone("a", day, 1_000L),
        )
        val next = ScheduleReducer.reduce(
            before,
            ScheduleContract.ScheduleAction.MarkDone("a", day, 3_000L),
        )
        assertEquals(1, next.records.size)
        assertEquals(3_000L, next.records.first().completedAt)
    }

    @Test
    fun `mark done unknown unit record is not stored`() {
        val next = ScheduleReducer.reduce(
            state(listOf(unit("a"))),
            ScheduleContract.ScheduleAction.MarkDone("ghost", day, 1_000L),
        )
        assertTrue(next.records.isEmpty())
    }

    @Test
    fun `mark undone removes that day record`() {
        val before = state(
            units = listOf(unit("a")),
            records = listOf(record("a", day), record("a", day.minusDays(1))),
        )
        val next = ScheduleReducer.reduce(before, ScheduleContract.ScheduleAction.MarkUndone("a", day))
        assertEquals(listOf(day.minusDays(1)), next.records.map { it.date })
    }

    @Test
    fun `mark undone missing record is idempotent`() {
        val before = state(listOf(unit("a")), listOf(record("a", day)))
        val next = ScheduleReducer.reduce(before, ScheduleContract.ScheduleAction.MarkUndone("a", day.plusDays(1)))
        assertEquals(before, next)
    }

    @Test
    fun `refresh replaces units and records wholesale`() {
        val before = state(listOf(unit("a")), listOf(record("a")))
        val next = ScheduleReducer.reduce(
            before,
            ScheduleContract.ScheduleAction.Refresh(
                units = listOf(unit("c")),
                records = listOf(record("c", day, 5_000L)),
            ),
        )
        assertEquals(listOf("c"), next.units.map { it.id })
        assertEquals(listOf("c"), next.records.map { it.unitId })
        assertFalse(before === next)
    }
}

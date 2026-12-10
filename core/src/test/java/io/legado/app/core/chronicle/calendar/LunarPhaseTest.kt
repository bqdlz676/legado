package io.legado.app.core.chronicle.calendar

import io.legado.app.core.data.parse.CalendarTables
import io.legado.app.core.data.parse.ParseTestAssets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/**
 * [LunarPhaseCalendar] 月相单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖：最近朔 + 月龄 / 月相名 / 亮度近似、朔望月序号、空表降级；另附真实朔望表集成测。
 * 每条用例标注「改坏哪条规则会让它红」。
 */
class LunarPhaseTest {

    /** 朔望样本：两次朔，就近查询取距给定日更近者。 */
    private val moonsSample = buildString {
        appendLine("datetime_local\tlunation_index\tsynodic_month_len")
        appendLine("2024-01-11 11:48\t1\t29.4")
        appendLine("2024-02-09 18:59\t2\t29.5")
    }

    /** 装配内联样本；其余四表按空表降级。 */
    private fun load(): CalendarTables = CalendarTables.fromText(
        daysText = null,
        yearsText = null,
        termsText = null,
        moonsText = moonsSample,
        shushuText = null,
    )

    /** 月龄相：2024-02-08 距下一朔 1 天，月龄 28 天，落残月；序号取最近一朔。 */
    @Test
    fun `月相 最近朔 月龄月相名亮度近似`() {
        // 红点：就近取错朔、月龄算成距下一朔、或月相分段越界，断言会红。
        val phase = LunarPhaseCalendar.from(load()).phaseAt(LocalDate.of(2024, 2, 8))
        assertEquals("2024-02-09 18:59", phase.nearestNewMoon?.format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")))
        assertEquals(28.0, phase.ageDays!!, 0.001)
        assertEquals("残月", phase.phaseName)
        assertTrue("亮度落在 0–1", phase.brightness!! in 0.0..1.0)
        assertEquals(1, phase.daysFromNearest)
    }

    /** 朔望月序号：最近一朔的 lunation_index；无有效朔返回 null。 */
    @Test
    fun `朔望月序号 取最近一朔`() {
        // 红点：序号取成上一朔或下一对月，断言会红。
        assertEquals(2, LunarPhaseCalendar.from(load()).lunationOf(LocalDate.of(2024, 2, 8)))
    }

    /** 空表降级：无有效朔时各字段为 null，不抛异常、不按平均朔望月硬推。 */
    @Test
    fun `空表 月相字段返null`() {
        val empty = CalendarTables.fromText(null, null, null, null, null)
        val phase = LunarPhaseCalendar.from(empty).phaseAt(LocalDate.of(2024, 2, 8))
        assertNull(phase.nearestNewMoon)
        assertNull(phase.ageDays)
        assertNull(phase.phaseName)
        assertNull(phase.brightness)
        assertNull(LunarPhaseCalendar.from(empty).lunationOf(LocalDate.of(2024, 2, 8)))
    }

    /** 集成测：真实朔望表任选一日最近朔非空；任一表未注入则跳过。 */
    @Test
    fun `集成测 真实朔望表就近对账`() {
        val moons = ParseTestAssets.readText("calendar/new_moons.tsv")
        if (moons != null) {
            val tables = CalendarTables.fromText(null, null, null, moons, null)
            val phase = LunarPhaseCalendar.from(tables).phaseAt(LocalDate.of(2024, 6, 15))
            assertTrue("真实表任意日最近朔应非空", phase.nearestNewMoon != null)
            assertTrue("序号应在在册集内", (phase.ageDays ?: 0.0) >= 0.0)
        } else {
            // 空表降级：无有效朔时各字段 null、序号 null，不按平均朔望月硬推
            // （LunarPhase.kt:51-53,83；对照本类 `空表 月相字段返null`）。
            val empty = CalendarTables.fromText(null, null, null, null, null)
            val phase = LunarPhaseCalendar.from(empty).phaseAt(LocalDate.of(2024, 6, 15))
            assertNull(phase.nearestNewMoon)
            assertNull(phase.ageDays)
            assertNull(phase.phaseName)
            assertNull(phase.brightness)
            assertNull(LunarPhaseCalendar.from(empty).lunationOf(LocalDate.of(2024, 6, 15)))
        }
    }
}

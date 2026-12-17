package io.legado.app.ui.map.globe.astro.cosmo

import io.legado.app.help.chrono.Chronology
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.ZonedDateTime

/**
 * N-020 国学宇宙观层 · 干支纯函数单测（切片-27 冲突 6 换日 / 换月 / 年界锚点）。
 *
 * 口径（与 [GanzhiCosmo] KDoc 逐字对齐）：干支 / 月建 / 换日一律按北京时间 UTC+8 本地日历；
 * 年干支以立春为界，月干支以节气（立春换寅月）为界，日干支以子时 23:00 换日。
 * 单测锚点：1984 甲子、2026 丙午、立春换寅月、子时 23:00 换日。
 * 纯 JVM：只用 java.time + org.junit，不碰 Android / Compose。
 */
class GanzhiCosmoTest {

    private companion object {
        /** 历法换算固定偏移：北京时间 UTC+8（[CosmoParams.DEFAULT_ZONE_OFFSET_HOURS] 同源）。 */
        const val ZONE: Int = 8
    }

    /** 北京时间（UTC+8）本地钟点 → UTC 毫秒；输入为本地日历值，不直接拿 utcMillis 推干支。 */
    private fun beijingMillis(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long =
        ZonedDateTime.of(year, month, day, hour, minute, 0, 0, ZoneOffset.ofHours(ZONE))
            .toInstant()
            .toEpochMilli()

    @Test
    fun `立春之后 1984 年干支为甲子`() {
        // 锚点（切片-27 历法口径）：1984 甲子；取 3 月 1 日，已过立春年界，不撞交节时刻。
        val millis = beijingMillis(1984, 3, 1, 12, 0)
        assertEquals("甲子", GanzhiCosmo.yearGanzhi(millis, ZONE))
    }

    @Test
    fun `立春之后 2026 年干支为丙午`() {
        // 锚点：2026 丙午；取夏至日 12:00 本地，年柱早已进丙午。
        val millis = beijingMillis(2026, 6, 21, 12, 0)
        assertEquals("丙午", GanzhiCosmo.yearGanzhi(millis, ZONE))
    }

    @Test
    fun `立春为界 立春前仍属上一年干支`() {
        // 2026 立春交节在 02-04 04:02（北京）；02-01 本地仍在乙丑年界前，年柱回落 2025 干支。
        val beforeLichun = beijingMillis(2026, 2, 1, 12, 0)
        assertEquals(Chronology.yearGanzhi(2025), GanzhiCosmo.yearGanzhi(beforeLichun, ZONE))
        assertTrue(GanzhiCosmo.yearGanzhi(beforeLichun, ZONE) != "丙午")
    }

    @Test
    fun `立春换寅月 交节前仍丑月 交节后入寅月`() {
        // 2026-02-01 立春前：黄经未过 315°，月建丑；2026-02-10 立春后、惊蛰前，月建寅。
        val before = GanzhiCosmo.monthGanzhi(beijingMillis(2026, 2, 1, 12, 0), ZONE)
        val after = GanzhiCosmo.monthGanzhi(beijingMillis(2026, 2, 10, 12, 0), ZONE)

        assertTrue("立春前月支应为丑，实为 $before", before.endsWith("丑"))
        assertTrue("立春后月支应为寅，实为 $after", after.endsWith("寅"))
        // 丙午年五虎遁：丙辛寻庚起，寅月庚寅（月干由年干推，不重写公式，此处锁整串）。
        assertEquals("庚寅", after)
    }

    @Test
    fun `日干支子时 23 00 换日 22 59 仍属当日`() {
        // 锚点日 2026-06-15；上游 [Chronology.dayGanzhi] 按前推格里历定值，此处双路对账，不手写日柱。
        val day = LocalDate.of(2026, 6, 15)
        val expectedToday = Chronology.dayGanzhi(day)
        val expectedNext = Chronology.dayGanzhi(day.plusDays(1))

        val beforeZi = GanzhiCosmo.dayGanzhi(beijingMillis(2026, 6, 15, 22, 59), ZONE)
        val atZi = GanzhiCosmo.dayGanzhi(beijingMillis(2026, 6, 15, 23, 0), ZONE)

        assertEquals("22:59 仍属当日", expectedToday, beforeZi)
        assertEquals("23:00 入次日子时", expectedNext, atZi)
    }

    @Test
    fun `时干支 23 点归子时`() {
        // 23:00–01:00 为子时；23:30 本地时支落子，不按 23–1 段外的平五段误落亥。
        val hour = GanzhiCosmo.hourGanzhi(beijingMillis(2026, 6, 15, 23, 30), ZONE)
        assertTrue("23:30 时支应为子，实为 $hour", hour.endsWith("子"))
    }
}

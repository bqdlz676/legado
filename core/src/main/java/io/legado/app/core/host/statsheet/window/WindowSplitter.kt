package io.legado.app.core.host.statsheet.window

import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.temporal.TemporalAdjusters

/**
 * 窗口切分器：注入时区，把任意 epoch 毫秒归到对应口径的半开统计窗口。
 *
 * 为什么注入 [ZoneId]——日 / 周 / 月边界都按本地日历划，同一时刻在不同时区归属不同窗口；
 * 周一起算（ISO-8601 口径），与核验日历对齐：2026-11-30 周一、12-06 周日、12-07 周一，
 * 周窗取 12/7–12/13，终点 12/14 00:00 排他。
 *
 * 纯度：不读系统钟、不碰 IO、不引随机；边界全部由入参 [epochMs] 与注入时区推导，
 * 同一时刻反复切分结论恒定，离线可重放、测试可固定断言。
 */
class WindowSplitter(private val zoneId: ZoneId) {

    /**
     * 求包含 [epochMs] 的统计窗口。
     *
     * @param epochMs 事件时刻（epoch 毫秒，非负由调用方保证）。
     * @param type 窗口口径。
     * @return 半开窗口 `[startMs, endMs)`；终点为下一窗口起点。
     */
    fun containing(epochMs: Long, type: StatsWindow.Type): StatsWindow {
        val zdt = Instant.ofEpochMilli(epochMs).atZone(zoneId)
        return when (type) {
            StatsWindow.Type.DAY -> dayWindow(zdt)
            StatsWindow.Type.WEEK -> weekWindow(zdt)
            StatsWindow.Type.MONTH -> monthWindow(zdt)
        }
    }

    private fun dayWindow(zdt: ZonedDateTime): StatsWindow {
        val start = zdt.toLocalDate().atStartOfDay(zoneId)
        val end = start.plusDays(1)
        return StatsWindow(
            type = StatsWindow.Type.DAY,
            startMs = start.toInstant().toEpochMilli(),
            endMs = end.toInstant().toEpochMilli(),
        )
    }

    private fun weekWindow(zdt: ZonedDateTime): StatsWindow {
        // 回退到本周一 00:00；previousOrSame 保证命中周一时不挪到上一周。
        val monday = zdt.toLocalDate().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val start = monday.atStartOfDay(zoneId)
        val end = start.plusWeeks(1)
        return StatsWindow(
            type = StatsWindow.Type.WEEK,
            startMs = start.toInstant().toEpochMilli(),
            endMs = end.toInstant().toEpochMilli(),
        )
    }

    private fun monthWindow(zdt: ZonedDateTime): StatsWindow {
        val firstOfMonth = zdt.toLocalDate().withDayOfMonth(1)
        val start = firstOfMonth.atStartOfDay(zoneId)
        val end = start.plusMonths(1)
        return StatsWindow(
            type = StatsWindow.Type.MONTH,
            startMs = start.toInstant().toEpochMilli(),
            endMs = end.toInstant().toEpochMilli(),
        )
    }
}

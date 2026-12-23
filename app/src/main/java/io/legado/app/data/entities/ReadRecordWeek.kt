package io.legado.app.data.entities

import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId

/**
 * D20 ⑥ 阅读计时自然周（周一至周日）纯逻辑（问题清单.md:154 第六项 / 路线-D20 §3.6）。
 *
 * 职责：
 *  - [weekStartMillis]：取某时间戳所属自然周周一 00:00 锚点，写入 [ReadRecord.weekStart]；
 *  - [weekEndMillis] / [inWeek]：自然周半开区间 [周一 00:00, 下周一 00:00) 判定；
 *  - [minutesFloored] / [minutesOf]：前台计时切后台暂停后，按分钟向下取整落账，零头留待下次；
 *  - [activeDays]：本周活跃天数（按去重日期计数，供书架进度环 / 书详情「阅读统计」）；
 *  - [weeklyProgress]：周目标达成度，夹到 [0,1]，目标非正回落 0。
 *
 * 不变式（归位口径，B4-05）：
 *  - 本对象不触 Android / Room / DAO：聚合 SQL 仍在 [ReadRecordDao] 按 `week_start` 分组追加，
 *    本件只提供可离线 JVM 单测的纯函数；设置页 / 书架进度环消费接口先只出纯函数，不强接 UI；
 *  - 所有入参边界（负毫秒、非正目标）都回落安全默认，不抛异常、不产生 NaN；
 *  - 时区由调用方显式传入，默认系统时区；测试固定 UTC 口径，避免跨周边界抖动。
 */
object ReadRecordWeek {

    /** 一分钟的毫秒数。 */
    const val MILLIS_PER_MINUTE: Long = 60_000L

    /** 一天的毫秒数。 */
    const val MILLIS_PER_DAY: Long = 24L * 60L * MILLIS_PER_MINUTE

    /**
     * 自然周周一 00:00 锚点（epoch 毫秒）。
     * 口径：周一至周日；[epochMs] 非正按 0 处理（epoch 1970-01-01 周四，回落当周周一）。
     */
    fun weekStartMillis(epochMs: Long, zone: ZoneId = ZoneId.systemDefault()): Long {
        val date = Instant.ofEpochMilli(epochMs.coerceAtLeast(0L)).atZone(zone).toLocalDate()
        return date.with(DayOfWeek.MONDAY).atStartOfDay(zone).toInstant().toEpochMilli()
    }

    /**
     * 自然周结束边界（epoch 毫秒，半开区间）：给定周一 00:00 + 7 天 = 下周一 00:00。
     * [weekStartMs] 非正时按本周一锚点重算，不返回负值。
     */
    fun weekEndMillis(weekStartMs: Long, zone: ZoneId = ZoneId.systemDefault()): Long {
        val monday = Instant.ofEpochMilli(weekStartMs.coerceAtLeast(0L)).atZone(zone).toLocalDate()
        return monday.plusDays(7).atStartOfDay(zone).toInstant().toEpochMilli()
    }

    /** 时间戳是否落在 [weekStartMs, weekEndMillis) 半开自然周内；未归周（锚点 0）判否。 */
    fun inWeek(epochMs: Long, weekStartMs: Long, zone: ZoneId = ZoneId.systemDefault()): Boolean {
        if (weekStartMs <= 0L) return false
        val end = weekEndMillis(weekStartMs, zone)
        return epochMs >= weekStartMs && epochMs < end
    }

    /** 按分钟向下取整落账：不足 1 分钟不计，零头留待下次累计；负时长按 0 夹取。 */
    fun minutesFloored(elapsedMs: Long): Long =
        elapsedMs.coerceAtLeast(0L) / MILLIS_PER_MINUTE

    /** 一日 / 一段累计阅读分钟：ms 落账时长换算为分钟（同 [minutesFloored] 口径）。 */
    fun minutesOf(elapsedMs: Long): Long = minutesFloored(elapsedMs)

    /**
     * 本周活跃天数：按去重后的自然日期计数；入参为各次阅读的当天 epoch 毫秒集合。
     * 空集合回落 0；重复日期不计多次。
     */
    fun activeDays(dayTimestamps: Collection<Long>, zone: ZoneId = ZoneId.systemDefault()): Int =
        dayTimestamps
            .map { Instant.ofEpochMilli(it.coerceAtLeast(0L)).atZone(zone).toLocalDate() }
            .distinct()
            .size

    /**
     * 周目标达成度：已读分钟 / 目标分钟，夹到 [0,1]；目标分钟非正回落 0，已读分钟负值夹 0。
     * 纯函数：不读全局时钟，读数由调用侧聚合后传入。
     */
    fun weeklyProgress(weekMinutes: Long, goalMinutes: Long): Float {
        if (goalMinutes <= 0L) return 0f
        val ratio = weekMinutes.coerceAtLeast(0L).toFloat() / goalMinutes.toFloat()
        return ratio.coerceIn(0f, 1f)
    }
}

/**
 * 把当前记录归入 [nowMs] 所在自然周（D20 ⑥ 锚点回填）。
 * 只写本实体字段，不触 DAO / 数据库；落账通道仍走既有 `saveWithCover(book, elapsed)`。
 */
fun ReadRecord.assignWeekStart(nowMs: Long, zone: ZoneId = ZoneId.systemDefault()) {
    weekStart = ReadRecordWeek.weekStartMillis(nowMs, zone)
}

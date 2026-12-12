package io.legado.app.ui.map.globe.host

import io.legado.app.ui.map.globe.astro.cosmo.Jieqi
import java.time.Instant
import java.time.LocalDate
import java.time.Year
import java.time.ZoneOffset
import kotlin.math.roundToLong

/**
 * 节气锚角 → 推演时刻反算（host 域纯函数；切片-27 §4.1 动作序列 3）。
 *
 * 口径与 [Jieqi.solarLongitudeDeg] 同一低精度周年公式逆映射：
 * `dayOfYear = 81 + λ·365.25/360`；明示近似，时刻容差 ±1 天，不断言交节钟点（冲突 5）。
 * 以 [anchorUtcMillis] 所在公历年为基准年，高黄经节气进位到次年正月；
 * 日序钳在合法区间，非有限 / 极端锚点回退系统当前时刻，不抛异常、不编错日期。
 *
 * 适用条件：节气盘松手吸附后，宿主据此反算推演时刻注入双时钟；观察 ↔ 推演只换时钟源，不改几何。
 */
object CosmoClockResolver {

    /**
     * 反算节气锚角对应的 UTC 毫秒（当日 12:00 UTC，避开日界换日争议，冲突 6）。
     *
     * @param jieqi 吸附落点节气（取其黄经锚角）；
     * @param anchorUtcMillis 参照时刻（当前道相帧时刻；缺失时门面已回系统时钟）。
     * @return 反算时刻毫秒；锚点时刻非法时回退系统当前毫秒，不返半成品。
     */
    fun jieqiUtcMillis(jieqi: Jieqi.Jieqi, anchorUtcMillis: Long): Long {
        val anchor = if (anchorUtcMillis == Long.MIN_VALUE || anchorUtcMillis == Long.MAX_VALUE) {
            System.currentTimeMillis()
        } else {
            anchorUtcMillis
        }
        var targetYear = Instant.ofEpochMilli(anchor).atZone(ZoneOffset.UTC).year
        val lon = Jieqi.normalizeDeg(jieqi.solarLongitudeDeg)
        // 与 Jieqi.solarLongitudeDeg 同一周年步长 365.25 日；逆解日序。
        val dayOfYear = 81.0 + lon * 365.25 / 360.0
        // 高黄经节气（立春 / 雨水 / 惊蛰）本就落在次年年初；日序超年内天数时进位到下一年，
        // 不钳到年尾（钳位会把正月节气错画成除夕，往返黄经失真）。跨年一次即够（λ<360）。
        var dayIndex = dayOfYear.roundToLong()
        var daysInYear = if (Year.of(targetYear).isLeap) 366L else 365L
        while (dayIndex > daysInYear) {
            dayIndex -= daysInYear
            targetYear += 1
            daysInYear = if (Year.of(targetYear).isLeap) 366L else 365L
        }
        dayIndex = dayIndex.coerceIn(1L, daysInYear)
        val date = LocalDate.of(targetYear, 1, 1).plusDays(dayIndex - 1)
        return date.atTime(12, 0).toInstant(ZoneOffset.UTC).toEpochMilli()
    }
}

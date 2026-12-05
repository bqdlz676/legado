package io.legado.app.core.a2.cron2

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneOffset

/**
 * 定时表达式内核：五段 cron 解析、字段范围校验、下次触发时刻计算。
 *
 * 纯计算：不读系统时钟、不联网、不做 IO、不持线程、无可变全局；参照时刻一律由入参
 * afterEpoch 带入。时间口径：UTC 民用日历，一日 86400 秒，不计闰秒；本层只算触发
 * 时刻，真正的定时调度与回调归上层接线。
 */
object CronKernel2 {

    /** 推算视野：自参照日起向前推算的最大天数，超出即判暂无后续触发。 */
    const val HORIZON_DAYS: Long = 366L

    private const val SECONDS_PER_DAY: Long = 86400L

    /**
     * 解析五段表达式 `minute hour dom month dow`。
     *
     * - 空白切分后段数 ≠5：整式判 [CronMark2.INVALID]。
     * - 任一字段非法：整式判 [CronMark2.INVALID]。
     * - 含步长 / 端点兜底：回执记 [CronMark2.CLAMPED]；其余 PLAIN。
     */
    fun parse(raw: String): CronExpr2 {
        val tokens = raw.trim().split(Regex("\\s+"))
        if (tokens.size != 5) {
            return CronExpr2(emptySet(), emptySet(), emptySet(), emptySet(), emptySet(), CronMark2.INVALID, raw)
        }
        val minute = CronField2.parse(tokens[0], 0, 59)
        val hour = CronField2.parse(tokens[1], 0, 23)
        val dom = CronField2.parse(tokens[2], 1, 31)
        val month = CronField2.parse(tokens[3], 1, 12)
        val dow = CronField2.parse(tokens[4], 0, 6)
        val mark = worst(minute.mark, hour.mark, dom.mark, month.mark, dow.mark)
        return CronExpr2(
            minute = minute.values,
            hour = hour.values,
            dom = dom.values,
            month = month.values,
            dow = dow.values,
            mark = mark,
            raw = raw,
        )
    }

    /**
     * 推算严格晚于 [afterEpoch] 的下一触发时刻（秒级，触发秒固定为 0）。
     *
     * - 表达式本身 INVALID：回执 matched=false、时刻回 0、标 [CronMark2.INVALID]。
     * - 合法但 [horizonDays] 视野内无命中：回执 matched=false、时刻回 0、标 [CronMark2.ASSUMED]。
     * - 命中：回执 matched=true，时刻为当日最早的合法时分组合。
     *
     * 日匹配口径（标准 cron）：dom 与 dow 同时受限为 OR（任一命中即触发）；其一为通配
     * 时另一项必须命中；两者皆通配则每日命中。
     */
    fun next(expr: CronExpr2, afterEpoch: Long, horizonDays: Long = HORIZON_DAYS): CronFire2 {
        if (expr.mark == CronMark2.INVALID) return CronFire2(0, false, CronMark2.INVALID)
        val startDate = LocalDate.ofEpochDay(Math.floorDiv(afterEpoch, SECONDS_PER_DAY))
        for (offset in 0 until horizonDays) {
            val date = startDate.plusDays(offset)
            if (date.monthValue !in expr.month) continue
            if (!dayMatches(date, expr)) continue
            for (h in expr.hour) {
                for (m in expr.minute) {
                    val ts = LocalDateTime.of(date, LocalTime.of(h, m, 0)).toEpochSecond(ZoneOffset.UTC)
                    if (ts > afterEpoch) return CronFire2(ts, true, CronMark2.PLAIN)
                }
            }
        }
        return CronFire2(0, false, CronMark2.ASSUMED)
    }

    /** 日匹配：通配判断后按 OR / 单受限 / 双通配口径收口。 */
    private fun dayMatches(date: LocalDate, expr: CronExpr2): Boolean {
        val domMatch = expr.dom.contains(date.dayOfMonth)
        val dowMatch = expr.dow.contains(date.dayOfWeek.value % 7)
        val domWild = expr.dom.size == 31
        val dowWild = expr.dow.size == 7
        return when {
            domWild && dowWild -> true
            domWild -> dowMatch
            dowWild -> domMatch
            else -> domMatch || dowMatch
        }
    }

    /** 多段标记合并：非法 > 推定 > 钳制 > 正常。 */
    private fun worst(vararg marks: CronMark2): CronMark2 {
        val rank = mapOf(CronMark2.PLAIN to 0, CronMark2.CLAMPED to 1, CronMark2.ASSUMED to 2, CronMark2.INVALID to 3)
        return marks.maxByOrNull { rank[it] ?: 0 } ?: CronMark2.PLAIN
    }
}

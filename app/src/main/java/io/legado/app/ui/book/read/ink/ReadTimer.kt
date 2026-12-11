package io.legado.app.ui.book.read.ink

/**
 * 阅读计时（长计划 N-020）——纯算术，不持有存储、不读系统时间。
 *
 * 为什么把「时间」这件小事单独抽出来：计时最容易变成统计污染的源头。三个真实坑：
 *  1. **跨周不清零**：周一零点后本周时长仍在涨，周报永远偏大；
 *  2. **整夜挂机**：用户锁屏把手机压枕头下，第二天统计里多出 7 小时「阅读」；
 *  3. **回拨 / 时区跳变**：`delta < 0` 若直接累加，总时长会倒扣。
 *
 * 本件的三条口径（各自附反例）：
 *  - 跨周判定用「会话开始那天的周起始日」与会话结束那天的周起始日比对，不等即把本周清零再累加
 *    （反例：只按「结束时间 - 开始时间」累加，跨周会话会把上一周的时间算进本周）；
 *  - 单次会话增量上限 [MAX_SESSION_MS] = 4 小时，超出按 [IDLE_SESSION_MS] = 60 秒计
 *    （反例：不设上限时「锁屏挂机」直接进统计，用户看到自己一天读 9 小时会不信这个 App）；
 *  - 负增量按 0 处理，绝不倒扣（反例：系统时间回拨 / 手动改时区）。
 *
 * 周起始日默认周一（ISO），与 `ReadRecord.week_start` 的语义一致；
 * 该字段真值在 `model/ReadRecord`（域外，见计划阻塞段 B-1），本件只吃参数。
 */
object ReadTimer {

    const val MS_PER_DAY: Long = 86_400_000L

    /** 单次会话计入上限：4 小时。 */
    const val MAX_SESSION_MS: Long = 4L * 60 * 60 * 1000

    /** 超过上限时按「有效阅读」计 60 秒，而不是清零——用户确实读了一会儿。 */
    const val IDLE_SESSION_MS: Long = 60_000L

    /** 计时累加结果。[weekStartEpochDay] 供上层回写，避免每次重算。 */
    data class Accumulated(
        val totalMs: Long,
        val weekMs: Long,
        val weekStartEpochDay: Long,
    )

    /**
     * 把「1970-01-01 起的天数」向下取整到本周起始日（周一为第一天）。
     *
     * 为什么不用 Calendar：Calendar 带时区与 DST，纯算术用 epochDay 才不会在夏令时地区少算一小时。
     * 1970-01-01 是周四，故 `(epochDay + 3) % 7` 得到「距本周一的天数」。
     */
    fun weekStartEpochDay(epochDay: Long): Long {
        val sinceMonday = Math.floorMod(epochDay + 3L, 7L)
        return epochDay - sinceMonday
    }

    /**
     * 累加一次阅读会话。
     *
     * @param totalMs 历史总时长
     * @param weekMs 本周已累计时长
     * @param storedWeekStart 上一次落盘的周起始日（首次计时给 [Long.MIN_VALUE] 表示未知）
     * @param sessionMs 本次会话时长（可负，按 0 处理）
     * @param nowEpochDay 会话结束时的时间戳折成的 epochDay
     */
    fun accumulate(
        totalMs: Long,
        weekMs: Long,
        storedWeekStart: Long,
        sessionMs: Long,
        nowEpochDay: Long,
    ): Accumulated {
        val safeTotal = totalMs.coerceAtLeast(0L)
        val currentWeekStart = weekStartEpochDay(nowEpochDay)
        // 周变了（含首次计时 storedWeekStart 未知）→ 本周从 0 起算。
        val baseWeek = if (storedWeekStart == currentWeekStart) weekMs.coerceAtLeast(0L) else 0L
        val effective = effectiveSessionMs(sessionMs)
        return Accumulated(
            totalMs = safeTotal + effective,
            weekMs = baseWeek + effective,
            weekStartEpochDay = currentWeekStart,
        )
    }

    /** 会话时长归一：负值 0；超过 4 小时按 60 秒（判定为挂机）；其余原样。 */
    fun effectiveSessionMs(sessionMs: Long): Long = when {
        sessionMs <= 0L -> 0L
        sessionMs > MAX_SESSION_MS -> IDLE_SESSION_MS
        else -> sessionMs
    }

    /**
     * 时长为「1 小时 12 分」这类可读文本；不足 1 分钟显示「不足 1 分钟」而不是 0。
     * 为什么不说「0 分钟」：用户刚读了两分钟就显示 0，会以为计时坏了。
     */
    fun formatDuration(ms: Long): String {
        val safe = ms.coerceAtLeast(0L)
        if (safe < 60_000L) {
            return if (safe <= 0L) "还没开始" else "不足 1 分钟"
        }
        val minutes = safe / 60_000L
        val hours = minutes / 60L
        val restMinutes = minutes % 60L
        return when {
            hours <= 0L -> "${minutes} 分钟"
            restMinutes == 0L -> "${hours} 小时"
            else -> "${hours} 小时 ${restMinutes} 分"
        }
    }
}

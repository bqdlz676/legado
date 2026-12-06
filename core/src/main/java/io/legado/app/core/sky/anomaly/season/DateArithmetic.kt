package io.legado.app.core.sky.anomaly.season

/**
 * 纪元毫秒 → 年月日 纯算术换算（批号 W617 · 纯 JVM；禁 java.time、禁系统钟）。
 *
 * 〔口径冻结〕
 * - 时间一律由入参 `nowMs: Long`（毫秒 UTC）给定，本件不读 `System.currentTimeMillis`。
 * - 时区偏移由入参 `offsetSeconds: Int`（秒）给定：先把毫秒平移偏移量再切日，不引时区库。
 * - 非法毫秒（越出公历 1..9999 年区间 / 平移溢出）返回 [DateYmd.Invalid]，交上层落兜底文案，不崩溃。
 * - 历法为 proleptic Gregorian：闰年规则 整除 400，或整除 4 且不整除 100。
 */
data class DateYmd(
    val year: Int,
    val month: Int,
    val day: Int,
    val valid: Boolean,
) {
    companion object {
        /** 非法占位：年月日置零，valid 假；上层凭 valid 分支兜底。 */
        val Invalid: DateYmd = DateYmd(0, 0, 0, false)
    }
}

/** 毫秒 / 日界算术工具；纯函数，无可变全局状态。 */
object DateArithmetic {

    /** 一日毫秒数。 */
    const val DAY_MS: Long = 86_400_000L

    /** 公历 0001-01-01 00:00:00 UTC 起的毫秒下界（含）。 */
    const val MIN_EPOCH_MS: Long = -62_135_596_800_000L

    /** 公历 9999-12-31 23:59:59 UTC 止的毫秒上界（含）。 */
    const val MAX_EPOCH_MS: Long = 253_402_300_799_000L

    /** 偏移量合理上界：±28 日，超过视为偏移非法，避免平移溢出与异常时区口径。 */
    const val MAX_OFFSET_SECONDS: Int = 28 * 86_400

    /**
     * 纪元毫秒 + 偏移秒 → 年月日。
     *
     * @param nowMs 毫秒 UTC；越界返回 [DateYmd.Invalid]。
     * @param offsetSeconds 本地相对 UTC 偏移（秒）；越界返回 [DateYmd.Invalid]。
     */
    fun fromEpochMs(nowMs: Long, offsetSeconds: Int): DateYmd {
        if (nowMs < MIN_EPOCH_MS || nowMs > MAX_EPOCH_MS) return DateYmd.Invalid
        if (Math.abs(offsetSeconds) > MAX_OFFSET_SECONDS) return DateYmd.Invalid
        // 平移后再切日；乘法 Int × 1000L 提升为 Long，区间内不溢出。
        val shifted = nowMs + offsetSeconds * 1000L
        val dayEpoch = Math.floorDiv(shifted, DAY_MS)
        return civilFromDays(dayEpoch)
    }

    /** 年内日序（1..366）；非法日期返回 0，交上层兜底。 */
    fun dayOfYear(date: DateYmd): Int {
        if (!date.valid) return 0
        val monthDays = intArrayOf(0, 31, 28 + if (isLeapYear(date.year)) 1 else 0, 31, 30, 31, 30, 31, 31, 30, 31, 30, 31)
        var ordinal = date.day
        for (m in 1 until date.month) ordinal += monthDays[m]
        return ordinal
    }

    /** 闰年判定：整除 400，或整除 4 且不整除 100；年份 ≤0 视为平年。 */
    fun isLeapYear(year: Int): Boolean =
        year > 0 && (year % 400 == 0 || (year % 4 == 0 && year % 100 != 0))

    /**
     * 公历日序号 → 年月日（Hinnant civil-from-days 算法，纯整数运算）。
     * 日序号自 1970-01-01 起算；输入越界时由调用方闸门拦在此处之前。
     */
    private fun civilFromDays(z: Long): DateYmd {
        val shifted = z + 719468L
        val era = Math.floorDiv(shifted, 146097L)
        val doe = shifted - era * 146097L
        val yoe = Math.floorDiv(
            doe - Math.floorDiv(doe, 1460L) + Math.floorDiv(doe, 36524L) - Math.floorDiv(doe, 146096L),
            365L,
        )
        val year = (yoe + era * 400L).toInt()
        val doy = doe - (365L * yoe + Math.floorDiv(yoe, 4L) - Math.floorDiv(yoe, 100L))
        val mp = Math.floorDiv(5L * doy + 2L, 153L)
        val day = (doy - Math.floorDiv(153L * mp + 2L, 5L) + 1L).toInt()
        val month = (if (mp < 10L) mp + 3L else mp - 9L).toInt()
        val resolvedYear = if (month <= 2) year + 1 else year
        if (resolvedYear !in 1..9999) return DateYmd.Invalid
        return DateYmd(resolvedYear, month, day, true)
    }
}

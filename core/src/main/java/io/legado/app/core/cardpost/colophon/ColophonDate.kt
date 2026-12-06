package io.legado.app.core.cardpost.colophon

/**
 * 落款日期反解 · 纪元毫秒戳 + 偏移秒 → 公历年月日（纯 JVM，不依 `java.time`、不读系统钟）。
 *
 * 为什么自算：core 纯 JVM 禁平台时间 API；日期只由入参 [nowMs] 与 [offsetSeconds] 决定，
 * 同输入两次反解逐位一致。算法为 proleptic Gregorian 的 `days_from_civil` 逆运算
 * （整数算术，不做闰年表硬编码），负毫秒戳（1970 前）同样可解。
 */
object ColophonDate {

    /** 一秒毫秒数：偏移秒折毫秒用。 */
    const val MILLIS_PER_SECOND: Long = 1000L

    /** 一昼夜毫秒数：纪元日整除分母。 */
    const val MILLIS_PER_DAY: Long = 86_400_000L

    /** 偏移秒下界：UTC-12；超出视为非法配置，不猜默认时区兜底。 */
    const val OFFSET_SECONDS_MIN: Int = -43_200

    /** 偏移秒上界：UTC+14；同下界。 */
    const val OFFSET_SECONDS_MAX: Int = 50_400

    /**
     * 反解本地日历日。
     * @param nowMs 纪元毫秒戳（UTC 口径）；由上层注入，本件不调系统钟。
     * @param offsetSeconds 本地相对 UTC 的偏移秒（东正西负）。
     * @return 解码成功 / 偏移越界 两态互斥结果。
     */
    fun decode(nowMs: Long, offsetSeconds: Int): DateDecodeResult {
        // 偏移闸：越界时区无对应本地日；拒绝硬钳到 ±12h，避免日期被静默改错。
        if (offsetSeconds < OFFSET_SECONDS_MIN || offsetSeconds > OFFSET_SECONDS_MAX) {
            return DateDecodeResult.Invalid(
                "偏移秒 $offsetSeconds 越界（允许 $OFFSET_SECONDS_MIN ~ $OFFSET_SECONDS_MAX）；" +
                    "须上层回传合法时区偏移",
            )
        }
        // 先加偏移落到本地瞬间，再按日界取整；同一 UTC 瞬间在不同偏移下落不同本地日。
        val localMs = nowMs + offsetSeconds * MILLIS_PER_SECOND
        val epochDay = Math.floorDiv(localMs, MILLIS_PER_DAY)
        val (year, month, day) = civilFromEpochDay(epochDay)
        return DateDecodeResult.Decoded(ColophonDateParts(year, month, day))
    }

    /**
     * 纪元日 → 公历年月日（Hinnant `civil_from_days` 整数算法）。
     * 为什么用此算法：四则取整即可覆盖闰日与世纪闰规则，无需闰年表，负日序同样成立。
     */
    private fun civilFromEpochDay(day: Long): Triple<Int, Int, Int> {
        val shifted = day + 719_468
        val era = Math.floorDiv(shifted, 146_097)
        val dayOfEra = shifted - era * 146_097
        val yearOfEra = Math.floorDiv(
            dayOfEra -
                Math.floorDiv(dayOfEra, 1_460) +
                Math.floorDiv(Math.floorDiv(dayOfEra, 36_524), 4) -
                Math.floorDiv(Math.floorDiv(dayOfEra, 146_097), 4),
            365,
        )
        val year = yearOfEra + era * 400
        val dayOfYear = dayOfEra - (365 * yearOfEra + Math.floorDiv(yearOfEra, 4) -
            Math.floorDiv(yearOfEra, 100))
        val monthPrime = Math.floorDiv(5 * dayOfYear + 2, 153)
        val dayOfMonth = dayOfYear - Math.floorDiv(153 * monthPrime + 2, 5) + 1
        val month = monthPrime + if (monthPrime < 10) 3 else -9
        val adjustedYear = year + if (month <= 2) 1 else 0
        return Triple(adjustedYear.toInt(), month.toInt(), dayOfMonth.toInt())
    }
}

/** 反解出的公历年月日（不可变；月 / 日为自然序 1 起）。 */
data class ColophonDateParts(
    val year: Int,
    val month: Int,
    val day: Int,
)

/** 日期反解封闭结果：解码成功 / 偏移非法 两态互斥，禁 `null`。 */
sealed class DateDecodeResult {

    /**
     * 解码成功。
     * @param parts 公历年月日。
     */
    data class Decoded(
        val parts: ColophonDateParts,
    ) : DateDecodeResult()

    /**
     * 配置非法：偏移越界；上层须先补合法偏移再拼落款。
     */
    data class Invalid(
        val reason: String,
    ) : DateDecodeResult()
}

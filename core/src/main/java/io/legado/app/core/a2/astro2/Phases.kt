package io.legado.app.core.a2.astro2

/** 月相裁决结果：phase 0.0–1.0（0 新月、0.25 上弦、0.5 满月、0.75 下弦）；wrapped/assumed/invalid 痕迹外露。 */
data class MoonPhase(
    val phase: Double,
    val ageDays: Double,
    val label: String,
    val wrapped: Boolean,
    val assumed: Boolean,
    val invalid: Boolean,
)

/**
 * 朔望月相换算：以上一次新月为零点，按朔望月周期归一到 [0,1)。
 *
 * 为什么用平均朔望月而不是视黄经差：本件是列表 / 图示的对照口径，只表达「走到月相哪一段」，
 * 不做朔望时刻精确预报；周期取现代平均朔望月，异常偏差留给星历层复核。
 */
object MoonPhases {

    /** 平均朔望月长度（天）：会合周期均值，供月龄与相位归一。 */
    const val SYNODIC_DAYS: Double = 29.53059

    private fun labelFor(phase: Double): String = when {
        phase < 0.0625 || phase >= 0.9375 -> "新月"
        phase < 0.1875 -> "蛾眉月"
        phase < 0.3125 -> "上弦月"
        phase < 0.4375 -> "盈凸月"
        phase < 0.5625 -> "满月"
        phase < 0.6875 -> "亏凸月"
        phase < 0.8125 -> "下弦月"
        else -> "残月"
    }

    /**
     * 由距上一次新月的朔望日数 [elapsedDays] 求月相。
     * 负值或超一月先回绕到周期内并标 wrapped；非有限量标 invalid，不回 NaN 相位。
     */
    fun phaseOf(elapsedDays: Double): MoonPhase {
        if (elapsedDays.isNaN() || elapsedDays.isInfinite()) {
            return MoonPhase(
                phase = Double.NaN,
                ageDays = Double.NaN,
                label = "",
                wrapped = false,
                assumed = false,
                invalid = true,
            )
        }

        val wrapped = elapsedDays < 0.0 || elapsedDays >= SYNODIC_DAYS
        val age = ((elapsedDays % SYNODIC_DAYS) + SYNODIC_DAYS) % SYNODIC_DAYS
        val phase = age / SYNODIC_DAYS
        return MoonPhase(
            phase = phase,
            ageDays = age,
            label = labelFor(phase),
            wrapped = wrapped,
            assumed = false,
            invalid = false,
        )
    }
}

/** 真太阳时换算结果：apparentMinutes 归一 [0,1440)；longitudeCorrectionMin 东经为正 4 分/度；wrapped/assumed/invalid 痕迹外露。 */
data class SolarTimeResult(
    val apparentMinutes: Double,
    val longitudeCorrectionMin: Double,
    val equationOfTimeMin: Double,
    val wrapped: Boolean,
    val assumed: Boolean,
    val invalid: Boolean,
)

/**
 * 平太阳时 + 经度时差 + 均时差 → 真太阳时对照。
 *
 * 为什么均时差用经验近似而不是轨道根数展开：本件只给「钟表时与日影时差多少」的粗对照，
 * 不做日晷级修光；近似式在二分二至附近误差分钟量级，足够列表与图示口径。
 */
object SolarTimeConverter {

    /** 一日分钟数；日内回绕边界。 */
    private const val MINUTES_PER_DAY: Double = 1440.0

    /** 经度时差系数：每经度折合 4 分钟（24h/360°）。 */
    private const val MINUTES_PER_DEGREE: Double = 4.0

    /** 年日序号合法下界。 */
    private const val DAY_OF_YEAR_MIN: Int = 1

    /** 年日序号合法上界；平年 365，闰年 366 由调用方保证，本件按 365 兜底。 */
    private const val DAY_OF_YEAR_MAX: Int = 365

    /** 均时差近似式中的角度系数：把年日序号折成弧度。 */
    private const val B_SCALE: Double = 2.0 * Math.PI / 365.0

    private fun equationOfTime(dayOfYear: Int): Double {
        val b = B_SCALE * (dayOfYear - 81)
        return 9.87 * Math.sin(2 * b) - 7.53 * Math.cos(b) - 1.5 * Math.sin(b)
    }

    /**
     * 由平太阳时 [meanTimeMin]、地理经度 [longitudeDeg]、年日序号 [dayOfYear] 求真太阳时。
     * 经度东经为正；年日序号越界先截到 [1,365] 并标 assumed；时间非有限量标 invalid。
     */
    fun apparentSolarTime(
        meanTimeMin: Double,
        longitudeDeg: Double,
        dayOfYear: Int,
    ): SolarTimeResult {
        if (meanTimeMin.isNaN() || meanTimeMin.isInfinite()) {
            return SolarTimeResult(
                apparentMinutes = Double.NaN,
                longitudeCorrectionMin = Double.NaN,
                equationOfTimeMin = Double.NaN,
                wrapped = false,
                assumed = false,
                invalid = true,
            )
        }

        val dayAssumed = dayOfYear < DAY_OF_YEAR_MIN || dayOfYear > DAY_OF_YEAR_MAX
        val appliedDay = dayOfYear.coerceIn(DAY_OF_YEAR_MIN, DAY_OF_YEAR_MAX)
        val longitudeCorrection = longitudeDeg * MINUTES_PER_DEGREE
        val eot = equationOfTime(appliedDay)

        val raw = meanTimeMin + longitudeCorrection + eot
        val wrapped = raw < 0.0 || raw >= MINUTES_PER_DAY
        val apparent = ((raw % MINUTES_PER_DAY) + MINUTES_PER_DAY) % MINUTES_PER_DAY

        return SolarTimeResult(
            apparentMinutes = apparent,
            longitudeCorrectionMin = longitudeCorrection,
            equationOfTimeMin = eot,
            wrapped = wrapped,
            assumed = dayAssumed,
            invalid = false,
        )
    }
}

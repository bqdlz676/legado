package io.legado.app.core.sky.anomaly.season

/**
 * 节气 / 季节判定回执（批号 W617 · 纯 JVM；封闭 sealed 分支，禁 null 兜底）。
 */
sealed interface SeasonOutcome {

    /**
     * 解得：节气、季节、黄经、年份与日期文案齐备。
     *
     * @param term 节气名；表外兜底为「节气未考」，恒非空。
     * @param seasonLabel 四季单字名；表外兜底为「季候未考」，恒非空。
     * @param longitudeDeg 归一后的太阳黄经（度，∈ [0,360)）。
     * @param year 年份；日期非法缺考时为 0。
     * @param dateText 日期文案（yyyy-MM-dd）；缺年份时为「年份缺考」。
     * @param mark 数据来源标记：直接黄经 / 由日期推得 / 日期非法兜底。
     */
    data class Resolved(
        val term: String,
        val seasonLabel: String,
        val longitudeDeg: Double,
        val year: Int,
        val dateText: String,
        val mark: SeasonMark,
    ) : SeasonOutcome

    /** 纪元毫秒或偏移非法：缺年份可考，带回中文理由，不崩溃。 */
    data class InvalidEpoch(val reason: String) : SeasonOutcome

    /** 黄经非有限值（NaN / 无穷）：本层只收有限角度。 */
    data class InvalidLongitude(val reason: String) : SeasonOutcome
}

/** 回执数据来源标记：与判定口径正交，供上层区分直算与推定。 */
enum class SeasonMark {
    /** 黄经由入参直给，日期仅作附记。 */
    PLAIN,

    /** 黄经受日期年内日序近似推得，节气归属仅供参考。 */
    DATE_DERIVED,

    /** 日期非法缺考，结果只由可用的一侧数据兜底。 */
    INVALID,
}

/** 节气 / 季节解析入口；纯函数，不读时钟、不联网、不抛异常给上层。 */
object SeasonResolver {

    /** 春分锚定年内日序：3 月 20 日 ≈ 年内第 79 日（平年口径）。 */
    private const val SPRING_EQUINOX_DAY_OF_YEAR: Int = 79

    /** 年内日序折算黄经的年长口径（日）：近似回归年，固定常数保证可复现。 */
    private const val YEAR_DAYS: Double = 365.25

    /**
     * 解析入口。
     *
     * @param nowMs 纪元毫秒 UTC；非法越界落 [SeasonOutcome.InvalidEpoch]。
     * @param offsetSeconds 本地相对 UTC 偏移（秒）；越界落 [SeasonOutcome.InvalidEpoch]。
     * @param longitudeDeg 太阳黄经（度）；传 null 时由日期年内日序近似推得。
     */
    fun resolve(
        nowMs: Long,
        offsetSeconds: Int,
        longitudeDeg: Double? = null,
    ): SeasonOutcome {
        val date = DateArithmetic.fromEpochMs(nowMs, offsetSeconds)
        val providedLon = if (longitudeDeg == null) null else SeasonCalendar.normalize(longitudeDeg)
        if (longitudeDeg != null && providedLon == null) {
            return SeasonOutcome.InvalidLongitude("太阳黄经非有限值（NaN / 无穷），本层只收有限角度：$longitudeDeg")
        }

        val effectiveLon: Double
        when {
            providedLon != null -> effectiveLon = providedLon
            else -> {
                // 黄经受日期推得：日期先得合法日序，否则无一侧可算，落纪元非法分支。
                if (!date.valid) {
                    return SeasonOutcome.InvalidEpoch(
                        "纪元毫秒 $nowMs 或偏移 ${offsetSeconds}s 非法，缺年份可考，无法推定节气",
                    )
                }
                val doy = DateArithmetic.dayOfYear(date)
                effectiveLon = longitudeFromDayOfYear(doy)
            }
        }

        val term = SeasonCalendar.termAt(effectiveLon)?.name ?: "节气未考"
        val seasonLabel = SeasonCalendar.seasonAt(effectiveLon)?.label ?: "季候未考"
        val mark = when {
            !date.valid -> SeasonMark.INVALID
            providedLon == null -> SeasonMark.DATE_DERIVED
            else -> SeasonMark.PLAIN
        }
        val dateText = if (date.valid) formatDate(date.year, date.month, date.day) else "年份缺考"
        return SeasonOutcome.Resolved(
            term = term,
            seasonLabel = seasonLabel,
            longitudeDeg = effectiveLon,
            year = if (date.valid) date.year else 0,
            dateText = dateText,
            mark = mark,
        )
    }

    /** 年内日序 → 近似太阳黄经：春分锚 0°，沿回归年常数折算并折回 [0,360)。 */
    private fun longitudeFromDayOfYear(dayOfYear: Int): Double {
        val raw = (dayOfYear - SPRING_EQUINOX_DAY_OF_YEAR) * SeasonCalendar.FULL_CIRCLE_DEG / YEAR_DAYS
        val wrapped = raw % SeasonCalendar.FULL_CIRCLE_DEG
        return if (wrapped < 0.0) wrapped + SeasonCalendar.FULL_CIRCLE_DEG else wrapped
    }

    /** 手工补零成 yyyy-MM-dd；不引日期格式化库。 */
    private fun formatDate(year: Int, month: Int, day: Int): String {
        val y = if (year < 1000) year.toString().padStart(4, '0') else year.toString()
        return "$y-${pad2(month)}-${pad2(day)}"
    }

    private fun pad2(n: Int): String = if (n < 10) "0$n" else n.toString()
}

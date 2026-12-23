package io.legado.app.core.sky.anomaly.season

/**
 * 二十四节气与四季黄经表（批号 W617 · 纯 JVM 纯函数，不做历算、不读时钟）。
 *
 * 〔口径冻结〕
 * - 节气按太阳视黄经固定度数划分：每 15° 一节气，春分为 0°，沿黄经递增排列。
 * - 节气段左闭右开 [本节气经度, 下一节气经度)；跨 0° 的段由归一化角度折回处理。
 * - 四季以立春节气为界：春 [315,45) 跨圈、夏 [45,135)、秋 [135,225)、冬 [225,315)。
 * - 本表只给黄经定性归属；节气精确时刻历算归历法层另单，本件不推算交节时分。
 */

/** 四季类别（label 为单字季名，供上层直接展示）。 */
enum class SeasonKind(val label: String) {
    /** 春：立春到立夏前。 */
    SPRING("春"),

    /** 夏：立夏到立秋前。 */
    SUMMER("夏"),

    /** 秋：立秋到立冬前。 */
    AUTUMN("秋"),

    /** 冬：立冬到立春前。 */
    WINTER("冬"),
}

/**
 * 单个节气条目（不可变纯数据）。
 *
 * @param name 节气名（逐字，如「冬至」）。
 * @param longitudeDeg 交节太阳黄经（度，∈ [0,360)）。
 * @param season 所属四季。
 */
data class SolarTerm(
    val name: String,
    val longitudeDeg: Double,
    val season: SeasonKind,
)

/** 节气 / 季节判定规则与常量表单一来源；纯函数，阈值集中此处供单测逐例核对。 */
object SeasonCalendar {

    /** 整圈黄经（度）。 */
    const val FULL_CIRCLE_DEG: Double = 360.0

    /** 相邻节气角距：15°（360 / 24）。 */
    const val TERM_STEP_DEG: Double = 15.0

    /** 角度比较容差（度）：压界判定共用，吸收浮点噪声。 */
    const val EPS_DEG: Double = 1.0e-9

    /** 二十四节气表：按黄经递增排列，春分 0° 起。 */
    val TERMS: List<SolarTerm> = listOf(
        SolarTerm("春分", 0.0, SeasonKind.SPRING),
        SolarTerm("清明", 15.0, SeasonKind.SPRING),
        SolarTerm("谷雨", 30.0, SeasonKind.SPRING),
        SolarTerm("立夏", 45.0, SeasonKind.SUMMER),
        SolarTerm("小满", 60.0, SeasonKind.SUMMER),
        SolarTerm("芒种", 75.0, SeasonKind.SUMMER),
        SolarTerm("夏至", 90.0, SeasonKind.SUMMER),
        SolarTerm("小暑", 105.0, SeasonKind.SUMMER),
        SolarTerm("大暑", 120.0, SeasonKind.SUMMER),
        SolarTerm("立秋", 135.0, SeasonKind.AUTUMN),
        SolarTerm("处暑", 150.0, SeasonKind.AUTUMN),
        SolarTerm("白露", 165.0, SeasonKind.AUTUMN),
        SolarTerm("秋分", 180.0, SeasonKind.AUTUMN),
        SolarTerm("寒露", 195.0, SeasonKind.AUTUMN),
        SolarTerm("霜降", 210.0, SeasonKind.AUTUMN),
        SolarTerm("立冬", 225.0, SeasonKind.WINTER),
        SolarTerm("小雪", 240.0, SeasonKind.WINTER),
        SolarTerm("大雪", 255.0, SeasonKind.WINTER),
        SolarTerm("冬至", 270.0, SeasonKind.WINTER),
        SolarTerm("小寒", 285.0, SeasonKind.WINTER),
        SolarTerm("大寒", 300.0, SeasonKind.WINTER),
        SolarTerm("立春", 315.0, SeasonKind.SPRING),
        SolarTerm("雨水", 330.0, SeasonKind.SPRING),
        SolarTerm("惊蛰", 345.0, SeasonKind.SPRING),
    )

    /**
     * 按黄经判定节气；角度先归一到 [0,360)。
     *
     * @param longitudeDeg 太阳黄经（度；允许越界，内部回绕）。
     * @return 命中节气；表空或角度非有限值时返回 null，交上层落兜底分支。
     */
    fun termAt(longitudeDeg: Double): SolarTerm? {
        if (!longitudeDeg.isFinite()) return null
        val lon = normalize(longitudeDeg) ?: return null
        // 末段（惊蛰 345° → 春分 0° 跨圈）单独收口：lon ∈ [345,360) 归惊蛰。
        TERMS.forEachIndexed { index, term ->
            val nextLon = TERMS[(index + 1) % TERMS.size].longitudeDeg
            val wraps = nextLon <= term.longitudeDeg
            if (covers(term.longitudeDeg, nextLon, lon, wraps)) return term
        }
        return null
    }

    /**
     * 按黄经判定四季；角度先归一到 [0,360)。
     *
     * @param longitudeDeg 太阳黄经（度；允许越界，内部回绕）。
     * @return 命中季节；角度非有限值时返回 null。
     */
    fun seasonAt(longitudeDeg: Double): SeasonKind? {
        if (!longitudeDeg.isFinite()) return null
        val lon = normalize(longitudeDeg) ?: return null
        return when {
            // 春跨圈：[315,360) ∪ [0,45)。
            lon >= 315.0 - EPS_DEG || lon < 45.0 - EPS_DEG -> SeasonKind.SPRING
            lon < 135.0 - EPS_DEG -> SeasonKind.SUMMER
            lon < 225.0 - EPS_DEG -> SeasonKind.AUTUMN
            else -> SeasonKind.WINTER
        }
    }

    /** 黄经归一到 [0,360)；NaN / 无穷返回 null。 */
    fun normalize(longitudeDeg: Double): Double? {
        if (!longitudeDeg.isFinite()) return null
        val wrapped = longitudeDeg % FULL_CIRCLE_DEG
        return if (wrapped < 0.0) wrapped + FULL_CIRCLE_DEG else wrapped
    }

    /** 单段是否覆盖：不跨圈段 [start, end)；跨圈段 [start,360) ∪ [0,end)。 */
    private fun covers(startDeg: Double, endDeg: Double, lon: Double, wraps: Boolean): Boolean {
        if (!wraps) return lon >= startDeg - EPS_DEG && lon < endDeg - EPS_DEG
        return lon >= startDeg - EPS_DEG || lon < endDeg - EPS_DEG
    }
}

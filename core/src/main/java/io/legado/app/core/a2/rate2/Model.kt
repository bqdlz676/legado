package io.legado.app.core.a2.rate2

/**
 * rate2 三态标记（包内自声明，不跨包引用）。
 *
 * 为什么比率内核必须显式标态：除零、负基、非正基数三类情形在普通公式里要么崩、
 * 要么给出符号颠倒的假增长；类型化三态强迫上层按态分支，不把假比率当正式口径。
 */
enum class Mark2 {
    /** 正常可比：基数为正，比率与增长率可解释。 */
    PLAIN,

    /** 负基兜底推定态：基数为负，代数比值照算，但符号不可解释为增长 / 收缩。 */
    ASSUMED,

    /** 越界钳制态：比例归一的负项夹回 0，不计入分母。 */
    CLAMPED,

    /** 非法输入态：基数为零除零、期数非正、合计非正无法归一；回执占位不进正式口径。 */
    INVALID,
}

/** 比率体例：环比 / 同比 / 复合增长 / 占比归一。 */
enum class RateKind2 {
    PERIOD_OVER_PERIOD,
    YEAR_ON_YEAR,
    COMPOUND_GROWTH,
    PROPORTION,
}

/**
 * 单条比率 / 增长回执。
 *
 * @param kind 比率体例
 * @param base 基数（环比上期 / 同比上年 / 序列首期）
 * @param current 当期值（复合增长为末期值）
 * @param ratio 当期 / 基数的代数比；除零与非法占位为 [Double.NaN]
 * @param growth 增长率 = ratio − 1；CAGR 为复合年均增长率；非法占位 NaN
 * @param mark 三态标记
 * @param note 人话留痕：兜底 / 钳制 / 非法原因，供上层复核
 */
data class Rate2Result(
    val kind: RateKind2,
    val base: Double,
    val current: Double,
    val ratio: Double,
    val growth: Double,
    val mark: Mark2,
    val note: String,
)

/**
 * 占比归一回执。
 *
 * @param parts 原始分项（负项已在回执中钳 0 后的口径见 [normalized]）
 * @param normalized 归一后分量，和为 1；非法为空列表
 * @param total 钳负项后的合计；非法为 0
 * @param mark 三态标记
 */
data class Proportion2(
    val parts: List<Double>,
    val normalized: List<Double>,
    val total: Double,
    val mark: Mark2,
)

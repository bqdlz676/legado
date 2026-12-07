package io.legado.app.core.host.brickteastep

// 互市层级（step）：按交易额切五阶（零市 / 小市 / 常市 / 大市 / 官市），纯判定不接 UI。
// 适用条件：交易额以两为注记口径；跨币种折算在上层完成，本包只收单一口径数值。

/** 回执状态位：PLAIN 落阶合法；CLAMPED 超幅夹入官市；INVALID 非法入参；EMPTY 留空基线。 */
enum class StepMark { PLAIN, CLAMPED, INVALID, EMPTY }

/** 五阶互市层级：由低到高排序，序值即层级深浅，便于横向比较批次等次。 */
enum class MarketStep { ZERO, SMALL, NORMAL, GRAND, OFFICIAL }

/** 错误码：与状态位正交，码值公布后不重排，便于上层按码分流。 */
object StepCode {
    const val OK: Int = 0
    const val NOT_FINITE: Int = 1
    const val NEGATIVE: Int = 2
    const val OVER_LIMIT: Int = 3
}

/** 层级档位：下界（不含）到上界（含）的闭开区间描述；边界归属在宿主件写死。 */
data class StepBand(
    val step: MarketStep,
    val lower: Double,
    val upper: Double,
    val label: String,
)

/** 判定回执：落阶结果、原额、所属档位与状态留痕；非法分支阶位回 ZERO，不抛异常。 */
data class StepVerdict(
    val step: MarketStep,
    val amount: Double,
    val band: StepBand,
    val mark: StepMark,
    val code: Int,
    val note: String,
)

/** 层级规格说明：四道边界值落进数据对象，供注记与测试逐字对账。 */
data class StepSpec(
    val smallMax: Double,
    val normalMax: Double,
    val grandMax: Double,
    val maxAmount: Double,
)

/** 层级对比结论：两批交易额落阶后的高低方向，供并列陈列固定次序。 */
enum class StepCompareDir { LOWER, SAME, HIGHER }

/** 边界行：一道边界的名称、数值与归属口径，供注记逐字核对临界额归属。 */
data class BoundaryRow(
    val name: String,
    val value: Double,
    val attribution: String,
)

/** 层级台账行：某一阶位的批数与占比，占比为该阶批数 / 落阶总批数。 */
data class TierRecord(
    val step: MarketStep,
    val count: Int,
    val share: Double,
)

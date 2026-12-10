package io.legado.app.core.host.passcheckblank

// 六种兜底（blank）：空茶砖、零砖数、负驮马、参数全 NaN、极巨、极微各返回确定对象。
// 适用条件：兜底口径下禁止 null、禁止抛异常；任何边界输入都收口为同构回执。

/** 兜底种类：六种固定情形，与错误码一一对应，便于上层按种类分流；PLAIN 为正常批次哨兵。 */
enum class BlankKind { EMPTY_BRICK, ZERO_COUNT, NEGATIVE_HORSE, ALL_NAN, OVER_LIMIT, UNDER_LIMIT, PLAIN }

/** 回执状态位：EMPTY 空态；INVALID 非法入参；CLAMPED 极巨极微收口；PLAIN 正常核算。 */
enum class BlankMark { EMPTY, INVALID, CLAMPED, PLAIN }

/** 错误码：六种兜底各一码，另留 OK 给正常核算分支；码值公布后不重排。 */
object BlankCode {
    const val OK: Int = 0
    const val EMPTY_BRICK: Int = 1
    const val ZERO_COUNT: Int = 2
    const val NEGATIVE_HORSE: Int = 3
    const val ALL_NAN: Int = 4
    const val OVER_LIMIT: Int = 5
    const val UNDER_LIMIT: Int = 6
}

/** 兜底入参：砖重、砖数、驮马数均取 Double，以便承接 NaN 与极巨极微口径。 */
data class BlankInput(
    val brickWeight: Double,
    val brickCount: Double,
    val horseCount: Double,
)

/** 兜底回执：种类、三项数值与状态留痕；兜底分支数值回 0，结构恒为非空。 */
data class BlankResult(
    val kind: BlankKind,
    val tea: Double,
    val ratio: Double,
    val equivalent: Double,
    val mark: BlankMark,
    val code: Int,
    val note: String,
)

/** 兜底规格：下限、上限与折马基准落进数据对象，供注记与测试逐字对账。 */
data class BlankSpec(
    val minPositive: Double,
    val maxWeight: Double,
    val maxCount: Double,
    val maxHorses: Double,
    val teaPerHorse: Double,
)

/** 兜底台账行：某一种类的出现次数与占比，供上层看边界输入分布。 */
data class BlankKindRow(
    val kind: BlankKind,
    val count: Int,
    val share: Double,
)

/** 兜底汇总：总轮次、兜底 / 正常分桶与兜底占比，供上层一眼判断边界输入压力。 */
data class FallbackSummary(
    val total: Int,
    val fallback: Int,
    val plain: Int,
    val fallbackRate: Double,
)

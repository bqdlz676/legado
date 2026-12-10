package io.legado.app.core.host.relaystep

/**
 * 传递阶模型：把驿传紧迫度切成五阶，对应宋驿递铺常制。
 * 阶序由慢到快：步递 → 马递 → 急脚 → 金字牌 → 飞骑。
 */

/**
 * 五阶枚举。rank 越小越慢；upperBound 为该阶闭区间上界。
 * 等值归属口径写死：恰好压在上界的件归入本阶（低阶），不跨入下一阶。
 */
enum class RelayTier(
    val rank: Int,
    val displayName: String,
    val upperBound: Double,
    val mountRequirement: String,
    val standardHours: Double
) {
    BUBU(1, "步递", 20.0, "步行", 24.0),
    MADI(2, "马递", 50.0, "驿马", 12.0),
    JIJIAO(3, "急脚", 80.0, "急足", 6.0),
    JINZIPAI(4, "金字牌", 100.0, "御前急递", 3.0),
    FEIQI(5, "飞骑", Double.POSITIVE_INFINITY, "轻骑", 1.5)
}

/**
 * 阶区间描述：lowerOpen 为下界（开），upperClosed 为上界（闭）。
 * 落阶判定口径：区间内值归本阶，压上界不跨入下一阶。
 */
data class TierBand(
    val tier: RelayTier,
    val lowerBound: Double,
    val upperBound: Double,
    val label: String
)

/**
 * 落阶错误码；越界回码不抛异常。
 * 校验顺序：先单号非空，再里程与时限的有限性和方向，最后紧迫度复算。
 */
enum class StepErrorCode(
    val description: String
) {
    OK("落阶通过"),
    EMPTY_ROUTE("单号为空"),
    NEGATIVE_MILES("里程为负"),
    NON_FINITE_MILES("里程非有限值"),
    NON_POSITIVE_DEADLINE("时限非正"),
    NON_FINITE_DEADLINE("时限非有限值"),
    NON_FINITE_URGENCY("紧迫度折算失败")
}

/** 落阶输入边界常量：时限下限（小时）与里程上限（里），超出交业务层复核。 */
object StepLimits {
    const val MIN_DEADLINE_HOURS = 0.0
    const val MAX_MILES = 100000.0
}

/**
 * 一件待递公文：routeId 为回源单号，miles 为里程（里），deadlineHours 为限定时限（小时）。
 * 紧迫度由里程与时限在 Host 内相除得到，模型层不做计算，只承载输入。
 */
data class StepRequest(
    val routeId: String,
    val miles: Double,
    val deadlineHours: Double
)

/**
 * 落阶结果。tier 与 rank 在任何情况下都有确定取值：
 * 非法输入回退到最慢的步递作为兜底阶，boundaryNote 写明原因，便于上层甄别。
 */
data class StepResult(
    val code: StepErrorCode,
    val tier: RelayTier,
    val rank: Int,
    val urgency: Double,
    val boundaryNote: String
) {
    val isOk: Boolean
        get() = code == StepErrorCode.OK
}

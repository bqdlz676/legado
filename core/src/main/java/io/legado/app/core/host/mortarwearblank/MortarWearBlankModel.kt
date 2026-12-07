package io.legado.app.core.host.mortarwearblank

// 本包口径：六种兜底——空碓身、零轮半径、负碓头重、参数全 NaN、极巨、极微。
// 每种入参都返回确定对象，禁止 null，禁止抛异常。

/** 轮半径下限（米），与形制包同口径，本包自带一份以免包间互相 import。 */
const val MORTAR_WEAR_RADIUS_MIN = 0.05

/** 轮半径上限（米）。 */
const val MORTAR_WEAR_RADIUS_MAX = 5.0

/** 碓杆长下限（米）。 */
const val MORTAR_WEAR_LEVER_MIN = 0.1

/** 碓杆长上限（米）。 */
const val MORTAR_WEAR_LEVER_MAX = 8.0

/** 碓头重下限（千克）。 */
const val MORTAR_WEAR_WEIGHT_MIN = 0.5

/** 碓头重上限（千克）。 */
const val MORTAR_WEAR_WEIGHT_MAX = 500.0

/** 兜底默认轮半径（米）：无有效参数时落此值，保证下游几何可算。 */
const val MORTAR_WEAR_DEFAULT_RADIUS = 1.0

/** 兜底默认碓杆长（米）。 */
const val MORTAR_WEAR_DEFAULT_LEVER = 3.0

/** 兜底默认碓头重（千克）。 */
const val MORTAR_WEAR_DEFAULT_WEIGHT = 20.0

/**
 * 兜底类别。
 * 顺序即判定优先级：全 NaN 先于空身识别，非法重值先于越界识别。
 */
enum class BlankKind(val label: String) {
    NORMAL("参数合格"),
    EMPTY_BODY("空碓身"),
    ZERO_RADIUS("零轮半径"),
    NEG_HEAD("负碓头重"),
    ALL_NAN("参数全 NaN"),
    HUGE("超上限极巨"),
    TINY("低于下限极微");

    /** 是否为兜底态：除 NORMAL 外都经过了一次值纠正。 */
    val isFallback: Boolean get() = this != NORMAL
}

/**
 * 兜底结果：三段值都已被纠正到确定区间，附命中类别与人读注记。
 * 为什么不用可空字段：兜底的意义就是任何分支都交出完整对象，可空会把兜底责任又推回上层。
 */
data class MortarWearBlankResult(
    val radius: Double,
    val lever: Double,
    val weight: Double,
    val kind: BlankKind,
    val note: String
) {
    /** 纠正后是否落回默认形制：空身与全 NaN 都会落到这一组值。 */
    val isDefaultValues: Boolean
        get() = radius == MORTAR_WEAR_DEFAULT_RADIUS &&
            lever == MORTAR_WEAR_DEFAULT_LEVER &&
            weight == MORTAR_WEAR_DEFAULT_WEIGHT
}

/**
 * 兜底审计条目：记录某一段被纠正前的取值、纠正后取值与原因。
 * 为什么留 before：上层复盘畸形入参时，需要知道原值错成什么样，不能只存纠正后的值。
 */
data class BlankAuditEntry(
    val field: String,
    val before: Double,
    val after: Double,
    val reason: String
)

/**
 * 默认形制托管：三段默认值集中在此，兜底纠正与空态占位共用同一份，
 * 避免默认值散落在多个分支里被改成不一致。
 */
object BlankDefaults {

    /** 默认轮半径（米）。 */
    fun radius(): Double = MORTAR_WEAR_DEFAULT_RADIUS

    /** 默认碓杆长（米）。 */
    fun lever(): Double = MORTAR_WEAR_DEFAULT_LEVER

    /** 默认碓头重（千克）。 */
    fun weight(): Double = MORTAR_WEAR_DEFAULT_WEIGHT

    /** 默认三段成组返回，顺序半径、杆长、重量。 */
    fun triple(): Triple<Double, Double, Double> = Triple(radius(), lever(), weight())
}

/** 宿主状态：已落定结果 / 空态。本包不设 Invalid 分支，非法入参由兜底结果承载。 */
sealed interface MortarWearBlankState {

    /** 已纠正并落定的确定结果。 */
    data class Resolved(val result: MortarWearBlankResult) : MortarWearBlankState

    /** 空态：连兜底入参都未给时占位，非 null。 */
    data object Empty : MortarWearBlankState
}

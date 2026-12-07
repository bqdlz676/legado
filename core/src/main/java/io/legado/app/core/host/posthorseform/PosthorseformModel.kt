package io.legado.app.core.host.posthorseform

// 马具形制包（posthorseform）：输入鞍桥高、驮载量、马肩高，
// 推算承压面积、负荷比与可续航里程。本包为纯 JVM 推算，不依赖平台状态；
// 越界与非法情形一律以错误码返回，不抛异常，除零处单独设防。

/**
 * 形制推算结果码。
 * 为什么把错误拆成多码而不是一个通用失败：调用方需要按成因分流——
 * 肩高为零是除零保护，肩高越界是量纲错误，驮载越界是装载错误，
 * 分开成码后上层无需再解析文案即可走不同兜底。
 */
enum class FormCode {
    /** 推算有效，三个输出量均为确定值。 */
    OK,

    /** 鞍桥高越界或非有限值：过低起不到防溜背作用，过高会顶伤马背。 */
    INVALID_CANTLE,

    /** 驮载量越界或非有限值：负驮载与超载均不参与推算。 */
    INVALID_LOAD,

    /** 马肩高越界或非有限值：肩高是面积与承重基数，基数非法则整条链不可算。 */
    INVALID_SHOULDER,

    /** 肩高恰为零：单独成码，便于把除零保护与普通越界区分开记录。 */
    ZERO_SHOULDER
}

/**
 * 形制输入规格。
 * 量纲约定：cantleHeightCm 与 shoulderHeightCm 单位厘米，loadKg 单位千克；
 * 调用方必须在入参前把不同量纲换算成这套口径，包内不再做单位猜测。
 */
data class FormSpec(
    val cantleHeightCm: Double,
    val loadKg: Double,
    val shoulderHeightCm: Double
)

/**
 * 形制推算状态。
 * bearingAreaCm2 为鞍下承压面积（平方厘米），loadRatio 为驮载与承重上限之比（无量纲），
 * rangeKm 为按负荷折减后的可续航里程（公里）；code 非 OK 时三个输出量归零。
 */
data class FormState(
    val bearingAreaCm2: Double,
    val loadRatio: Double,
    val rangeKm: Double,
    val code: FormCode,
    val message: String
)

/**
 * 负荷评估等级。
 * 按负荷比分段：轻载留有冗余马力，适载为常规使用区间，重载需控速，
 * 超载预警建议减载。阈值写死在枚举说明里，调整口径时连同 Host 判定一起改。
 */
enum class FormAssess(val label: String) {
    /** 轻载：负荷比低于三成。 */
    LIGHT("轻载"),

    /** 适载：负荷比三到六成。 */
    SUITABLE("适载"),

    /** 重载：负荷比六到八成五。 */
    HEAVY("重载"),

    /** 超载预警：负荷比八成五以上。 */
    OVERLOAD_WARN("超载预警")
}

/**
 * 推算明细：留存面积展开与里程折减的中间系数。
 * 为什么留明细：上层复盘一匹马为什么跑得近时，需要分清是肩高不足还是负荷过重，
 * 只给最终里程无法归因，所以把各段系数一并带出。
 */
data class FormBreakdown(
    val padWidthCm: Double,
    val padLengthCm: Double,
    val relief: Double,
    val shoulderFactor: Double,
    val penaltyFactor: Double,
    val pressureKgPerCm2: Double,
    val loadLimitKg: Double
)

/** 完整报告：推算状态、明细与评估等级打包，供一次评估整体留存。 */
data class FormReport(
    val state: FormState,
    val breakdown: FormBreakdown?,
    val assess: FormAssess
)

/** 适用用途分类：长途赶路、短途代步、驮载重物，三类对负荷与里程的要求不同。 */
enum class FormRole(val label: String) {
    /** 长途赶路：要求续航里程充足、负荷留有余量。 */
    LONG_HAUL("长途"),

    /** 短途代步：对续航要求低，能走即可。 */
    SHORT_HAUL("短途"),

    /** 驮载重物：允许重载，但需提示压强与负重上限。 */
    PACK_BEAST("驮载")
}

/** 用途适配结论：是否适配、理由文案随附，便于上层直接展示。 */
data class FitDecision(
    val role: FormRole,
    val suitable: Boolean,
    val reason: String
)

/** 量纲边界常量集中处：宿主校验与测试断言都从这里取边界，避免区间值散落多处。 */
object FormBounds {
    /** 鞍桥高下限（厘米）。 */
    const val CANTLE_LOWER_CM = 1.0

    /** 鞍桥高上限（厘米）。 */
    const val CANTLE_UPPER_CM = 50.0

    /** 驮载量下限（千克）。 */
    const val LOAD_LOWER_KG = 0.0

    /** 驮载量上限（千克）。 */
    const val LOAD_UPPER_KG = 600.0

    /** 肩高下限（厘米）。 */
    const val SHOULDER_LOWER_CM = 80.0

    /** 肩高上限（厘米）。 */
    const val SHOULDER_UPPER_CM = 200.0
}

/** 事件契约：事件只用于追溯一次推算的提交与复位，不携带平台副作用。 */
sealed class FormEvent {
    /** 一份规格被提交推算。 */
    data class SpecSubmitted(val spec: FormSpec) : FormEvent()

    /** 状态被复位到空。 */
    data object Reset : FormEvent()
}

/** 宿主可执行动作：提交一份规格，或复位。 */
sealed class FormHostAction {
    /** 提交规格交由宿主推算。 */
    data class Submit(val spec: FormSpec) : FormHostAction()

    /** 复位到空状态。 */
    data object Reset : FormHostAction()
}

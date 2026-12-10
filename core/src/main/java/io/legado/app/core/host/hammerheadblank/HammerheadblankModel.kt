package io.legado.app.core.host.hammerheadblank

/**
 * 六种病态输入场景：兜底口径逐条对应，不留空白态。
 * 为什么枚举固定六类：派单要求的边界情形是有限集合，枚举把每类兜底路径钉死，新增情形再扩枚举。
 */
enum class BlankScenario(val label: String) {
    /** 空坩埚：容积与风量皆为零，没有可熔料。 */
    EMPTY_CRUCIBLE("空坩埚"),

    /** 零风量：有料但不鼓风，炉温停在熔点。 */
    ZERO_AIRFLOW("零风量"),

    /** 负砧面：砧面尺寸为负，工装尺寸非法。 */
    NEGATIVE_ANVIL("负砧面"),

    /** 参数全 NaN：三项入参都不是数字。 */
    ALL_NAN("参数全 NaN"),

    /** 极巨：三项入参大到超出炉膛合理量程。 */
    HUGE("极巨"),

    /** 极微：三项入参小到接近浮点下溢。 */
    TINY("极微")
}

/**
 * 兜底错误码：按坏参与越界类型分档，回执字段永不为 null。
 */
enum class BlankErrorCode {
    /** 净化后落入正常量程，无回退。 */
    OK,

    /** 容积为负，已托零。 */
    VOLUME_NEGATIVE,

    /** 容积为 NaN，已托零。 */
    VOLUME_NAN,

    /** 风量为负，已托零。 */
    AIRFLOW_NEGATIVE,

    /** 风量为 NaN，已托零。 */
    AIRFLOW_NAN,

    /** 砧面为负，已托零。 */
    ANVIL_NEGATIVE,

    /** 砧面为 NaN，已托零。 */
    ANVIL_NAN,

    /** 数值超量程，已封顶到极大合理值。 */
    CLAMPED_HUGE,

    /** 数值过小，已托底到极小合理值。 */
    FLOORED_TINY
}

/**
 * 病态输入案卷：场景标识与三项原始入参成对记录，便于回溯是哪一类边界触发的兜底。
 */
data class BlankCase(
    val scenario: BlankScenario,
    val volumeLiters: Double,
    val airflow: Double,
    val anvilArea: Double
)

/**
 * 兜底回执：净化后的入参与三项派生量、回退级别、错误码、中文说明一次带出。
 * 回退级别：0 正常；1 单参数回退（托零 / 封顶 / 托底）；2 全参数兜底（NaN 群）。
 */
data class BlankOutcome(
    /** 对应场景标识。 */
    val scenario: BlankScenario,

    /** 估得熔铜量，单位千克；任何路径下为有限值。 */
    val copperMassKg: Double,

    /** 估得炉温峰值，单位摄氏度；任何路径下为有限值。 */
    val peakTempC: Double,

    /** 单位锤击变形量，无量纲；任何路径下为有限值。 */
    val deformationPerBlow: Double,

    /** 净化后容积：NaN / 负 / 越界均已回退到确定值。 */
    val sanitizedVolume: Double,

    /** 净化后风量。 */
    val sanitizedAirflow: Double,

    /** 净化后砧面。 */
    val sanitizedAnvil: Double,

    /** 回退级别：0 正常，1 单参回退，2 全参兜底。 */
    val fallbackLevel: Int,

    /** 主错误码：取三项中级别最重的一档。 */
    val errorCode: BlankErrorCode,

    /** 中文说明：兜底口径与结果去向。 */
    val message: String
)

/**
 * 回退级别档位：与回执 [BlankOutcome.fallbackLevel] 的整数序号一一对应。
 * 为什么单列枚举：级别数字散在代码里容易写错档位，枚举把级别名、序号、中文说明绑在一起。
 */
enum class FallbackLevel(val rank: Int, val label: String) {
    /** 正常：三项入参均在量程内，无回退。 */
    NORMAL(0, "正常"),

    /** 单参回退：某一项托零 / 封顶 / 托底，其余可用。 */
    SINGLE(1, "单参回退"),

    /** 全参兜底：NaN 群触发，三项全部托零。 */
    FULL(2, "全参兜底")
}

/**
 * 兜底量程常数：封顶值、托底值与熔铸经验系数成组存放。
 * 为什么封顶取 1e9：再大的容积 / 风量在炉膛口径上都无意义，封顶后派生量仍可控可测。
 */
data class BlankConstants(
    val fillRate: Double,
    val copperDensityKgPerL: Double,
    val meltingPointC: Double,
    val airflowPerDegree: Double,
    val tempCapC: Double,
    val baseDeformation: Double,
    val anvilRefArea: Double,
    val hugeCap: Double,
    val tinyFloor: Double
) {
    companion object {
        /** 默认兜底口径：系数与熔铸包一致，量程单独给封顶托底。 */
        val DEFAULT: BlankConstants = BlankConstants(
            fillRate = 0.72,
            copperDensityKgPerL = 8.96,
            meltingPointC = 1083.0,
            airflowPerDegree = 0.45,
            tempCapC = 1350.0,
            baseDeformation = 0.020,
            anvilRefArea = 6.0,
            hugeCap = 1.0e9,
            tinyFloor = 1.0e-9
        )
    }
}

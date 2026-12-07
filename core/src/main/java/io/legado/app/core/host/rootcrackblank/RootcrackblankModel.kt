package io.legado.app.core.host.rootcrackblank

/**
 * 六种兜底场景。每种场景对应一个确定码，界面与日志按码记台账；
 * 兜底不是"放行脏数据"，而是把脏数据换成备案基准再继续走流程。
 */
enum class RootcrackblankScenario(
    val code: Int,
    val label: String,
    val recoveryHint: String
) {
    EMPTY_MATERIAL(3001, "空根材", "补录根径根长后重新定级"),
    ZERO_DIAMETER(3002, "零根径", "复核量径点，排除皮壳凹陷误判"),
    NEGATIVE_LENGTH(3003, "负根长", "核对量测方向，根长不得反向取值"),
    ALL_NAN(3004, "参数全NaN", "清理量测脏值，重新实勘录入"),
    OVERSIZE(3005, "极巨超上限", "拆分大料或登记超规格件单独复核"),
    UNDERSIZE(3006, "极微低于下限", "确认是否为须根边角料，不宜作主件")
}

/**
 * 兜底结果。所有字段给确定值，禁止 null；
 * degraded 标记这件是备案基准而不是实勘料，下游不能拿它当正式尺寸入账。
 */
data class RootcrackblankResult(
    val scenario: RootcrackblankScenario,
    val code: Int,
    val message: String,
    val safeDiameterMm: Double,
    val safeLengthMm: Double,
    val safeKnotCount: Int,
    val degraded: Boolean
)

/**
 * 兜底审计记录：原值与备案值并列保存，便于事后查"这件是被哪条规则换掉的"。
 * 原值原样留存，不做静默改写；备案值进入 safe 字段供流程使用。
 */
data class RootcrackblankAudit(
    val scenario: RootcrackblankScenario,
    val originalDiameterMm: Double,
    val originalLengthMm: Double,
    val safeDiameterMm: Double,
    val safeLengthMm: Double,
    val action: String
)

/** 量程与备案常量：上下限来自根雕常规用料档位，备案值取中间偏小的稳妥料。 */
object RootcrackblankConst {
    const val DIAMETER_MIN = 5.0
    const val DIAMETER_MAX = 500.0
    const val LENGTH_MIN = 10.0
    const val LENGTH_MAX = 2000.0

    /** 空态备案基准径长：无实勘时先用小件基准，避免一分料都排不出来。 */
    const val FALLBACK_DIAMETER = 12.0
    const val FALLBACK_LENGTH = 60.0
    const val FALLBACK_KNOT = 0

    /** 兜底政策版本：备案口径调整时升版本，旧台账可按版本回溯。 */
    const val POLICY_VERSION = "1.0.0"
}

/** 兜底政策说明：版本、场景数、量程区间，供空态页与台账核对口径。 */
data class RootcrackblankPolicy(
    val version: String,
    val scenarioCount: Int,
    val diameterRange: ClosedFloatingPointRange<Double>,
    val lengthRange: ClosedFloatingPointRange<Double>
)

/** 场景目录顺序：台账与空态页按此固定顺序排列，不随枚举哈希漂移。 */
object RootcrackblankCatalog {
    val ORDER: List<RootcrackblankScenario> = RootcrackblankScenario.values().toList()

    /** 每个场景都必须有可执行的修复提示，空提示视为兜底口径不完整。 */
    fun hintsComplete(): Boolean = ORDER.all { it.recoveryHint.isNotBlank() }
}

/** 量程夹取工具：低于下限压到下限，高于上限压到上限，NaN 走备案值。 */
internal object RootcrackblankClamp {

    fun diameter(value: Double): Double = when {
        value.isNaN() -> RootcrackblankConst.FALLBACK_DIAMETER
        value < RootcrackblankConst.DIAMETER_MIN -> RootcrackblankConst.DIAMETER_MIN
        value > RootcrackblankConst.DIAMETER_MAX -> RootcrackblankConst.DIAMETER_MAX
        else -> value
    }

    fun length(value: Double): Double = when {
        value.isNaN() -> RootcrackblankConst.FALLBACK_LENGTH
        value < RootcrackblankConst.LENGTH_MIN -> RootcrackblankConst.LENGTH_MIN
        value > RootcrackblankConst.LENGTH_MAX -> RootcrackblankConst.LENGTH_MAX
        else -> value
    }
}

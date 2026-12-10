package io.legado.app.core.host.ribbendstep

// 劈骨分阶注记：把扇骨当前厚度落到五道工序阶（削骨/打磨/烫钉/穿面/收边）。
// 适用条件：厚度单位毫米；分阶只作工序排程参考，不替代手摸下料的判断。

/** 工序阶总数：五阶对应折扇骨料从毛坯到收边的完整流程。 */
const val RIBB_STEP_COUNT = 5

/** 第一档边界（毫米）：削骨与打磨的分界，骨厚高于此值仍在削骨阶。 */
const val RIBB_BOUNDARY_1 = 3.2

/** 第二档边界（毫米）：打磨与烫钉的分界。 */
const val RIBB_BOUNDARY_2 = 2.2

/** 第三档边界（毫米）：烫钉与穿面的分界。 */
const val RIBB_BOUNDARY_3 = 1.4

/** 第四档边界（毫米）：穿面与收边的分界。 */
const val RIBB_BOUNDARY_4 = 0.8

/** 厚度合法下限（毫米）：骨厚必须为正，零与负料都不成立。 */
const val RIBB_MIN_THICK_MM = 0.0

/** 厚度合法上限（毫米）：超此值视作毛坯未开料，本分阶口径不承接。 */
const val RIBB_MAX_THICK_MM = 10.0

/** 错误码 0：厚度可落阶。 */
const val RIBB_OK = 0

/** 错误码 1：厚度为 NaN 或无穷大，无法比较落阶。 */
const val RIBB_ERR_NON_FINITE = 1

/** 错误码 2：厚度非正（零或负），骨料不存在。 */
const val RIBB_ERR_NON_POSITIVE = 2

/** 错误码 3：厚度超上限，属未开料毛坯。 */
const val RIBB_ERR_OVERSIZE = 3

/**
 * 工序阶定义：lowerBound 为厚侧分界、upperBound 为薄侧分界。
 * lowerOpen 为真表示下界不含（t > lower），upperInclusive 表示上界含（t ≤ upper）。
 * 等值归属写死：所有边界值归入薄侧一阶（高阶），理由见 [RibbendstepHost] 注释。
 */
data class RibbStageDef(
    val index: Int,
    val name: String,
    val lowerBound: Double,
    val upperBound: Double,
    val lowerOpen: Boolean,
    val upperInclusive: Boolean,
) {
    /** 阶口文案：分册登记时直读，不拼符号；上界开放时记作 ∞。 */
    val bandLabel: String
        get() {
            val upper = if (upperBound.isInfinite()) "∞" else "%.1f".format(upperBound)
            val lower = "%.1f".format(lowerBound)
            return if (lowerOpen) "($lower, $upper]" else "(0, $upper]"
        }
}

/** 五阶档位表：按厚到薄排列；削骨上界开放，收底下界即厚度合法下限。 */
val RIBB_STAGES: List<RibbStageDef> = listOf(
    RibbStageDef(1, "削骨", RIBB_BOUNDARY_1, Double.POSITIVE_INFINITY, lowerOpen = true, upperInclusive = false),
    RibbStageDef(2, "打磨", RIBB_BOUNDARY_2, RIBB_BOUNDARY_1, lowerOpen = true, upperInclusive = true),
    RibbStageDef(3, "烫钉", RIBB_BOUNDARY_3, RIBB_BOUNDARY_2, lowerOpen = true, upperInclusive = true),
    RibbStageDef(4, "穿面", RIBB_BOUNDARY_4, RIBB_BOUNDARY_3, lowerOpen = true, upperInclusive = true),
    RibbStageDef(5, "收边", RIBB_MIN_THICK_MM, RIBB_BOUNDARY_4, lowerOpen = false, upperInclusive = true),
)

/** 分阶输入：只带当前骨厚一项；工序进度由厚度反推。 */
data class RibbendstepInput(val thicknessMm: Double)

/**
 * 分阶结果：阶号、阶名、档口、是否正落在边界值上；
 * 非法时阶号回 0、阶名为空，并带错误码。
 */
data class RibbendstepResult(
    val stepIndex: Int,
    val stepName: String,
    val thicknessMm: Double,
    val bandLabel: String,
    val boundaryHit: Boolean,
    val errorCode: Int,
) {
    /** 成立判定：阶号非零且错误码为 0。 */
    val ok: Boolean
        get() = errorCode == RIBB_OK && stepIndex != 0
}

/** 错误码到中文释义对照：分册登记返修原因时直读。 */
fun ribbendstepReason(code: Int): String = when (code) {
    RIBB_OK -> "落阶成立"
    RIBB_ERR_NON_FINITE -> "厚度非有限数"
    RIBB_ERR_NON_POSITIVE -> "厚度非正"
    RIBB_ERR_OVERSIZE -> "厚度超上限"
    else -> "未知错误"
}

/** 削骨参考工时（分钟）：毛坯开料去量大，单列一档。 */
const val RIBB_MINUTES_CUT = 18

/** 打磨参考工时（分钟）：找平骨面，工时次之。 */
const val RIBB_MINUTES_SAND = 12

/** 烫钉参考工时（分钟）：钻孔烫钉，工序短但要求准。 */
const val RIBB_MINUTES_PIN = 8

/** 穿面参考工时（分钟）：糊面穿线，按件计。 */
const val RIBB_MINUTES_MOUNT = 10

/** 收边参考工时（分钟）：修边收口，末道工序。 */
const val RIBB_MINUTES_EDGE = 6

/** 工序工时视图：阶号、阶名、参考工时与档口一并落账。 */
data class StageWork(
    val index: Int,
    val name: String,
    val minutes: Int,
    val bandLabel: String,
) {
    /** 是否为首道工序：排程时判开工。 */
    val isFirst: Boolean
        get() = index == 1

    /** 是否为末道工序：排程时判收口。 */
    val isLast: Boolean
        get() = index == RIBB_STEP_COUNT
}

/** 阶号到参考工时的对照：按五阶顺序写死，不随厚度浮动。 */
fun ribbWorkMinutes(stepIndex: Int): Int = when (stepIndex) {
    1 -> RIBB_MINUTES_CUT
    2 -> RIBB_MINUTES_SAND
    3 -> RIBB_MINUTES_PIN
    4 -> RIBB_MINUTES_MOUNT
    5 -> RIBB_MINUTES_EDGE
    else -> 0
}


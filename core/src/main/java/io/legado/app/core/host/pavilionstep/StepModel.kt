package io.legado.app.core.host.pavilionstep

/**
 * 意境阶模型：把园景意境层次切成 障、透、漏、借、对 五阶。
 * 口径：层次分取值 0.0–100.0；边界左闭右开，最高阶上界闭。
 * 等值归属写死：边界值归入高阶——20 归透、40 归漏、60 归借、80 归对；0 归障；100 归对。
 */

/** 错误码：0 正常；2 取值非有限（NaN/Inf）；3 小于 0；4 大于 100。 */
object StepCode {
    const val OK = 0
    const val NON_FINITE = 2
    const val BELOW_ZERO = 3
    const val ABOVE_HUNDRED = 4
}

/**
 * 五阶枚举。low 为下界（含），high 为上界（不含，最高阶含上界）。
 * 顺序即意境递进顺序：障（遮挡藏景）→ 透（通透可见）→ 漏（漏景含蓄）→ 借（借景外景）→ 对（对景成框）。
 * weight 为递进权重，与阶序一致，供均值与走向统计使用。
 */
enum class StepRank(
    val code: Int,
    val label: String,
    val low: Double,
    val high: Double,
    val inclusiveHigh: Boolean,
    val weight: Int,
    val descriptor: String
) {
    ZHANG(1, "障", 0.0, 20.0, false, 1, "遮挡藏景，初见含蓄"),
    TOU(2, "透", 20.0, 40.0, false, 2, "通透可见，层次展开"),
    LOU(3, "漏", 40.0, 60.0, false, 3, "漏景含蓄，若隐若现"),
    JIE(4, "借", 60.0, 80.0, false, 4, "借景外景，延展空间"),
    DUI(5, "对", 80.0, 100.0, true, 5, "对景成框，收束画面");

    /** 阶名用于结果与界面展示，避免外部再做 code 到中文的映射。 */
    val rangeText: String
        get() = if (inclusiveHigh) "[$low, $high]" else "[$low, $high)"
}

/** 意境层次输入：score 层次分；note 备注口径，可选。 */
data class StepInput(
    val score: Double,
    val note: String = ""
)

/** 落阶结果：rank 为空仅当校验失败；失败时 errorCode 非 0，字段回落确定值。 */
data class StepResult(
    val rank: StepRank?,
    val code: Int,
    val label: String,
    val score: Double,
    val boundary: String,
    val errorCode: Int
) {
    /** 是否落阶成功：错误码为 0 且 rank 非空。 */
    val isOk: Boolean
        get() = errorCode == StepCode.OK && rank != null
}

/** 阶间走向：相邻两阶的递进方向，up 升阶、down 降阶、flat 同阶。 */
enum class StepMove {
    UP, DOWN, FLAT;

    /** 中文方向文案，供界面展示走向。 */
    val text: String
        get() = when (this) {
            UP -> "升阶"
            DOWN -> "降阶"
            FLAT -> "同阶"
        }
}

/** 相邻阶对照行：记录当前阶与递进方向上的下一阶，末阶下一阶为空。 */
data class StepAdjacency(
    val rank: StepRank,
    val next: StepRank?,
    val previous: StepRank?
)

/** 阶区间跨度：记录一阶的上下界与中点，供刻度轴与报告标注区间中心。 */
data class StepSpan(
    val rank: StepRank,
    val low: Double,
    val high: Double,
    val midpoint: Double
)

/** 阶边界常数：上下界对齐枚举，便于校验与测试逐点核对。 */
object StepConstants {
    const val MIN_SCORE = 0.0
    const val MAX_SCORE = 100.0
    val BOUNDARIES = listOf(0.0, 20.0, 40.0, 60.0, 80.0, 100.0)
}

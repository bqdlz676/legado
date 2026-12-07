package io.legado.app.core.host.evapstep

/**
 * 结晶阶段模块的数据模型。
 * 为什么按浓度切五阶：晒盐结晶是单向浓缩过程，浓度决定晶面状态与护池动作，
 * 用浓度落阶比用天数落阶更贴合实际——同样天数，晴雨不同浓度差很多。
 * 适用条件：海盐卤水含盐浓度 g/L；井矿盐母液组分不同，边界需另标定。
 */

// 四档浓度边界 g/L：初卤→浮晶 120；浮晶→半晶 200；半晶→满晶 280；满晶→起盐 320。
// 为什么取这四档：120 g/L 接近析出起点，200–280 是晶面铺开区间，
// 320 g/L 接近氯化钠饱和浓度，再高即进入起盐收池段。
const val BOUNDARY_C1 = 120.0
const val BOUNDARY_C2 = 200.0
const val BOUNDARY_C3 = 280.0
const val BOUNDARY_C4 = 320.0

// 错误码：0 成功；1 浓度为负；4 含 NaN/Inf。落阶本身不抛异常。
const val STEP_OK = 0
const val STEP_NEGATIVE = 1
const val STEP_NUMERIC = 4

/**
 * 结晶五阶。low 为下界（含），high 为上界（不含）；
 * 起盐阶上界记无穷，初卤阶下界记零。
 */
enum class CrystallStage(
    val code: Int,
    val label: String,
    val low: Double,
    val high: Double,
    val action: String
) {
    INITIAL(0, "初卤", 0.0, BOUNDARY_C1, "蓄卤调浓，观察晶面"),
    FLOAT(1, "浮晶", BOUNDARY_C1, BOUNDARY_C2, "捞除浮杂，看护析晶"),
    HALF(2, "半晶", BOUNDARY_C2, BOUNDARY_C3, "匀卤摊晶，补卤找平"),
    FULL(3, "满晶", BOUNDARY_C3, BOUNDARY_C4, "养晶压实，准备起盐"),
    SALTING(4, "起盐", BOUNDARY_C4, Double.POSITIVE_INFINITY, "排卤起盐，收池晒底");

    /** 区间文本注记：给界面与日志看，判读仍以 code 为准。 */
    fun rangeText(): String = if (high.isInfinite()) {
        "≥ $low"
    } else {
        "[$low, $high)"
    }
}

/** 单条浓度样本：id 用于批次回溯，浓度 g/L。 */
data class StepSample(
    val id: String,
    val concentration: Double
)

/**
 * 落阶结果：阶段、是否恰在边界、错误码与说明；
 * 非法浓度也返回确定对象，stage 回退初卤占位，调用方按错误码分流。
 */
data class StepClassifyResult(
    val sampleId: String,
    val concentration: Double,
    val stage: CrystallStage,
    val onBoundary: Boolean,
    val errorCode: Int,
    val message: String
)

/** 批次分布条目：某一阶的样本数与占比（0–1）。 */
data class StepDistributionRow(
    val stage: CrystallStage,
    val count: Int,
    val ratio: Double
)

/** 浓度变化趋势：相邻两次采样对比；UNKNOWN 用于非法样本对比。 */
enum class Trend(val label: String) {
    RISING("转浓"),
    FALLING("转淡"),
    STABLE("持平"),
    UNKNOWN("不可比")
}

/** 阶段行动建议条目：阶段、当下动作、下一阶标签；供巡池看板逐阶列出。 */
data class StageAdvice(
    val stage: CrystallStage,
    val action: String,
    val nextLabel: String
)

/** 阶段均值差距行：某阶样本距下一档边界的平均差值 g/L。 */
data class StageGapRow(
    val stage: CrystallStage,
    val avgGap: Double
)

// 趋势持平容差 g/L：相邻采样差值在 ±5 g/L 内记持平，避开化验波动误判转浓转淡。
const val TREND_TOLERANCE = 5.0

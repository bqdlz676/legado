package io.legado.app.core.host.smokepotstep

/**
 * 烽号五阶。
 * order 从 1 起编号，label 为史籍惯用写法；顺序即由低到高的举烽等级。
 */
enum class StepLevel(val order: Int, val label: String) {
    ONE(1, "一烽"),
    TWO(2, "二烽"),
    THREE(3, "三烽"),
    FOUR(4, "四烽"),
    FIVE(5, "五烽");

    companion object {
        /** 按 order 反查；查不到返回 null，由 Host 决定兜底口径。 */
        fun byOrder(order: Int): StepLevel? = values().firstOrNull { it.order == order }
    }
}

/**
 * 阶带定义：lower 闭、upper 开（五烽上界 100 为闭）。
 * note 记录该阶边界归属口径，落阶判定与统计都以此为准。
 */
data class StepBand(
    val level: StepLevel,
    val lower: Double,
    val upper: Double,
    val note: String
)

/**
 * 落阶结果。
 * valid=false 时 order=0、label="未定"，区间字段给 0.0 兜底，保证调用方拿不到 null。
 */
data class StepResult(
    val valid: Boolean,
    val order: Int,
    val label: String,
    val lower: Double,
    val upper: Double,
    val raw: Double,
    val reason: String
)

/**
 * 批量落阶汇总。
 * counts 按 1..5 编号；dominantOrder 为出现最多的阶，空批为 0。
 */
data class StepSummary(
    val total: Int,
    val validCount: Int,
    val invalidCount: Int,
    val counts: Map<Int, Int>,
    val percentages: Map<Int, Double>,
    val dominantOrder: Int,
    val bands: List<StepBand>
)

/**
 * 阶带边界点：记录界值与归属阶号。
 * 用于把左闭右开契约显式列出来，展示层与测试都按这张表核对归属。
 */
data class StepBoundary(
    val value: Double,
    val ownerOrder: Int,
    val ownerLabel: String
)

/**
 * 两次落阶的跃迁记录。
 * from/to 为阶号；escalated 为升阶，dropped 为降阶；同阶两者皆 false。
 */
data class StepTransition(
    val from: Int,
    val to: Int,
    val escalated: Boolean,
    val dropped: Boolean
)

/** 阶带宽度：上界减下界；五烽上界闭不影响宽度口径。 */
fun StepBand.width(): Double = upper - lower

/** 频度表条目：阶号、标签、条数、占比，供展示层逐档列出。 */
data class StepFreqEntry(
    val order: Int,
    val label: String,
    val count: Int,
    val ratio: Double
)

/** 无效原因常量：Host 落阶文案与测试断言共用同一套口径，禁止两边各写一句。 */
object StepReason {
    const val NAN = "信号值为 NaN，无法落阶"
    const val NEG = "信号值不能为负"
    const val OVER = "信号值超过 100"
}

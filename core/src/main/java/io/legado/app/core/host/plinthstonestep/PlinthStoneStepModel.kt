package io.legado.app.core.host.plinthstonestep

/**
 * 间数五阶枚举：一间 / 三间 / 五间 / 七间 / 九间。
 * 每阶写死归属区间 lower..upper；非标准间数（2、4、6、8）向下归并到相邻低阶，
 * 理由：偶数间为非标准形制，取少间一侧归属，形制从简，避免越级抬阶。
 */
enum class StepTier(
    val index: Int,          // 阶序号：1 为最低一间阶，5 为最高九间阶
    val tierName: String,    // 阶名，供注记展示
    val standardBays: Int,   // 该阶对应的标准间数
    val lower: Int,          // 归属区间下界（含）
    val upper: Int           // 归属区间上界（含）
) {
    ONE(1, "一间阶", 1, 1, 2),
    THREE(2, "三间阶", 3, 3, 4),
    FIVE(3, "五间阶", 5, 5, 6),
    SEVEN(4, "七间阶", 7, 7, 8),
    NINE(5, "九间阶", 9, 9, 9);

    /** 是否与另一阶相邻：阶序号相差 1 视为相邻，用于阶位跃迁统计。 */
    fun isAdjacentTo(other: StepTier): Boolean = kotlin.math.abs(index - other.index) == 1

    /** 是否为最高阶：九间阶为顶阶，无上一阶可升。 */
    val isTop: Boolean get() = this == NINE

    /** 是否为最低阶：一间阶为底阶，无下一阶可降。 */
    val isBottom: Boolean get() = this == ONE

    /** 归属区间文案：返回 "lower..upper"，供注记层直接拼接展示。 */
    fun rangeText(): String = "$lower..$upper"
}

/** 落阶结果模型：携带原始间数、所落阶位、是否标准间数与归属说明。 */
data class StepModel(
    val bays: Int,            // 原始开间数
    val tier: StepTier,       // 判定落入的阶位
    val standardBays: Int,    // 归并后的标准间数
    val isStandard: Boolean,  // 是否标准间数（1/3/5/7/9）
    val lower: Int,           // 本阶归属区间下界
    val upper: Int,           // 本阶归属区间上界
    val note: String          // 归属说明：标准直落或偶数向下归并
) {
    // 阶序号直取所落阶位，便于上层按序号排序而不必再穿透枚举。
    val tierIndex: Int get() = tier.index

    // 是否落在最高阶：顶阶样本在概览中可单独标记。
    val isTopTier: Boolean get() = tier.isTop
}

/** 阶边界台账：把某一阶的归属区间与标准间数快照下来，供边界对照展示。 */
data class StepBoundary(
    val tier: StepTier,
    val lower: Int,
    val upper: Int,
    val standardBays: Int
)

/** 批量落阶的原始入参：仅开间数一项，便于列表逐条送入。 */
data class StepInput(val bays: Int)

/** 分阶错误码：间数非正或超出九间最高阶时返回，不抛异常。 */
enum class StepErrorCode {
    INVALID_BAYS, // 开间数小于 1，视为空牌坊或非法输入
    OUT_OF_RANGE  // 开间数大于 9，超过传统牌坊最高等级
}

package io.legado.app.core.host.scrimshawweight

/**
 * 双权重排序模型。
 * 口径：雕件按刻面面积与工时双权重综合排序，输出 TopK 与逐条贡献分解，只做工艺优先级注记。
 */

/** 排序错误码：空批次、非法数值各自有确定状态，不抛异常。 */
enum class ScrimshawWeightCode(val code: Int, val label: String) {
    OK(0, "排序完成"),
    EMPTY_BATCH(1, "批次为空"),
    NOT_FINITE(2, "含非有限值"),
    NEGATIVE_VALUE(3, "面积或工时为负")
}

/**
 * 两套可切权重方案。
 * 权重和恒为 1：面积权重 + 工时权重 = 1，保证综合分落在归一化区间内。
 * BALANCED 均衡：面积与工时各半，适合常规排活；
 * FINE_PRIORITY 精细优先：工时占七成，优先照顾费工的细活。
 */
enum class ScrimshawScheme(val label: String, val areaWeight: Double, val hourWeight: Double) {
    BALANCED("均衡", 0.5, 0.5),
    FINE_PRIORITY("精细优先", 0.3, 0.7);

    /** 权重自检：两套权重之和应等于 1，供启动期与测试回查口径未被改坏。 */
    fun weightSum(): Double = areaWeight + hourWeight

    companion object {
        /** 方案目录：新增方案在此登记，Host 与 Stats 从此处枚举，不硬编码字符串。 */
        val CATALOG: List<ScrimshawScheme> = values().toList()
    }
}

/** 单件雕件输入：刻面面积（平方毫米）与工时（小时），id 用于台账回链。 */
data class ScrimshawWeightItem(
    val id: String,
    val area: Double,
    val hours: Double
)

/**
 * 单件排序结果。
 * areaShare / hourShare 为贡献分解：该件综合分里面积段、工时段各占多少，和为 1（满分时）。
 */
data class ScrimshawRank(
    val id: String,
    val score: Double,
    val areaShare: Double,
    val hourShare: Double,
    val rank: Int,
    val areaNorm: Double,
    val hourNorm: Double
) {
    /** 面积段贡献百分比 0..100，界面直接展示，不再自行乘一百。 */
    val areaPercent: Double get() = areaShare * 100.0

    /** 工时段贡献百分比 0..100。 */
    val hourPercent: Double get() = hourShare * 100.0

    /** 主导段：面积占比过半记面积驱动，否则工时驱动；平分按工时驱动兜底。 */
    val driver: String
        get() = if (areaShare >= hourShare) "面积" else "工时"
}

/** 整批排序结果：方案、全量名次与 TopK 切片一并落库，便于复核两种口径差异。 */
data class ScrimshawWeightResult(
    val status: ScrimshawWeightCode,
    val scheme: ScrimshawScheme,
    val ranks: List<ScrimshawRank>,
    val topK: List<ScrimshawRank>,
    val message: String
) {
    val isValid: Boolean get() = status == ScrimshawWeightCode.OK
}

/** 排序统计快照：平均分、榜首件、两类驱动件与贡献合计。 */
data class ScrimshawWeightSummary(
    val total: Int,
    val validCount: Int,
    val avgScore: Double,
    val topId: String,
    val areaShareTotal: Double,
    val hourShareTotal: Double,
    val areaDrivenCount: Int,
    val hourDrivenCount: Int
)

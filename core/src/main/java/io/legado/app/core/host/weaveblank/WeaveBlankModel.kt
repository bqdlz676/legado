package io.legado.app.core.host.weaveblank

/**
 * weaveblank 包：兜底六种残缺输入——空采样、单点、零密度、张力全 NaN、极密、极疏。
 * 每种输入都返回确定对象，字段不允许 null，渲染层拿到即可用，不会崩在空态上。
 */

/** 残缺类别；NORMAL 表示输入可正常使用，其余六类各对应一种兜底场景。 */
enum class BlankKind(val note: String) {
    EMPTY("空采样：没有任何经纬样本"),
    SINGLE("单点：仅有一根纱，无法构成交织"),
    ZERO_DENSITY("零密度：纱线根数为零"),
    TENSION_NAN("张力全 NaN：张力采样缺失"),
    TOO_DENSE("极密：密度超出可织范围"),
    TOO_SPARSE("极疏：密度低于可分辨下限"),
    NORMAL("采样正常")
}

/**
 * 兜底结果：kind 为判定类别；safeDensity / safeTension 为可直接使用的兜底值。
 * recovered 表示是否由残缺输入补回；message 为人类可读说明，恒非空。
 */
data class BlankOutcome(
    val kind: BlankKind,
    val safeDensity: Double,
    val safeTension: Double,
    val recovered: Boolean,
    val message: String
)

/** 批量统计：六类兜底各自计数与兜底占比，供空态监控使用。 */
data class BlankTally(
    val total: Int,
    val fallbackCount: Int,
    val normalCount: Int,
    val byKind: Map<BlankKind, Int>
)

/** 残缺等级：按影响渲染的程度分轻 / 中 / 重三档，重档需要整页走空态底纹。 */
enum class BlankSeverity(val weight: Int, val label: String) {
    NONE(0, "无碍"),
    LIGHT(1, "轻微"),
    MIDDLE(2, "中等"),
    HEAVY(3, "严重")
}

/** 兜底报告：一批样本的兜底占比、最重等级与是否需要整页空态，供渲染层一次性决策。 */
data class BlankReport(
    val total: Int,
    val fallbackRatio: Double,
    val worstSeverity: BlankSeverity,
    val pageFallback: Boolean
)

/** 兜底规则常量：阈值与中性值集中在此，调整空态口径只改这里。 */
object WeaveBlankRule {
    const val DENSE_MAX = 1.0e6
    const val SPARSE_MIN = 1.0e-3
    const val NEUTRAL_DENSITY = 0.5
    const val NEUTRAL_TENSION = 0.5
    const val PAGE_FALLBACK_RATIO = 0.5
}

/** 修复提示：类别、建议与是否可自愈打包，供空态面板一次性展示而不必回查 Host。 */
data class BlankHint(
    val kind: BlankKind,
    val hint: String,
    val recoverable: Boolean
)

package io.legado.app.core.host.filamentdrawweight

/**
 * 双权重排序输入模型：按出丝率与断头率两个指标对批次排序。
 *
 * 指标方向相反：出丝率越高越好，断头率越低越好。排序时断头率先做方向翻转
 * （归一化后取负权重项），不能把两个指标当成同向指标直接相加。
 *
 * @param batchId 批次编号，并列时作稳定次序的兜底键。
 * @param drawRate 出丝率，单位百分比，越大越好。
 * @param breakRate 断头率，单位百分比，越小越好。
 */
data class FilamentDrawEntry(
    val batchId: String,
    val drawRate: Double,
    val breakRate: Double
) {

    /** 是否含非数值；批次入口先按此拦截，避免归一化分母被 NaN 污染。 */
    fun hasNonFinite(): Boolean =
        drawRate.isNaN() || drawRate.isInfinite() ||
            breakRate.isNaN() || breakRate.isInfinite()

    /** 两个指标是否均为非负；负指标在工艺上无意义，按非法入参退回。 */
    fun metricsNonNegative(): Boolean = drawRate >= 0.0 && breakRate >= 0.0

    /** 指标是否都落在百分制常见上界内；超界只作提示，不阻断排序。 */
    fun metricsWithinPercent(): Boolean = drawRate <= 100.0 && breakRate <= 100.0

    /** 批次标注文案：出丝率与断头率拼成一行注记。 */
    fun describe(): String = "$batchId 出丝 ${drawRate}% / 断头 ${breakRate}%"
}

/**
 * 排序批次包装：条目列表与权重方案成对携带，避免入口两处入参错位。
 */
data class FilamentDrawBatch(
    val entries: List<FilamentDrawEntry>,
    val scheme: FilamentDrawScheme
) {

    /** 批次是否为空。 */
    fun isEmpty(): Boolean = entries.isEmpty()

    /** 批次条目数。 */
    fun size(): Int = entries.size

    /** 逐条校验问题清单：非数值、负指标分别记一条；空清单表示可进入排序。 */
    fun validationIssues(): List<String> {
        val issues = mutableListOf<String>()
        entries.forEach { entry ->
            if (entry.hasNonFinite()) issues.add("${entry.batchId} 含非数值指标")
            if (!entry.metricsNonNegative()) issues.add("${entry.batchId} 指标为负")
        }
        return issues
    }

    /** 全部条目指标是否都在百分制常见区间内；越界只作提示。 */
    fun allWithinPercent(): Boolean = entries.all { it.metricsWithinPercent() }

    /** 批次注记：方案名加条目数，供列表行展示。 */
    fun describe(): String = "${scheme.label} · ${entries.size} 批"
}

/**
 * 两套可切换的权重方案。
 *
 * @param label 方案名，供界面展示。
 * @param drawWeight 出丝段权重。
 * @param breakWeight 断头段权重；断头率以扣减项进入总分，权重越大越忌断头。
 */
enum class FilamentDrawScheme(
    val label: String,
    val drawWeight: Double,
    val breakWeight: Double
) {
    /** 均衡方案：两段各占一半，出丝与断头同等看待。 */
    BALANCED("均衡", 0.5, 0.5),

    /** 断头优先方案：断头段权重压过出丝段，优先剔除易断批次。 */
    BREAK_FIRST("断头优先", 0.3, 0.7);

    companion object {
        /** 按名称取方案，查不到回退均衡；不抛异常。 */
        fun fromLabel(label: String): FilamentDrawScheme =
            values().firstOrNull { it.label == label } ?: BALANCED

        /** 方案权重和是否归一；两套方案权重和均为 1.0。 */
        fun weightSum(scheme: FilamentDrawScheme): Double =
            scheme.drawWeight + scheme.breakWeight
    }
}

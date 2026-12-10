package io.legado.app.core.host.yieldspringweight

/**
 * 待排序蒲团候选：[resilience] 回弹系数（0~1，越大越弹），[ropeUsage] 耗绳量（非负，越小越省）。
 * 为什么两个量方向相反：回弹是收益项、耗绳是成本项，Host 内会把耗绳转成正向 ropeScore 再加权。
 */
data class YieldSpringWeightItem(
    val id: String,
    val resilience: Double,
    val ropeUsage: Double
)

/** 双权重方案：两套权重可切，权重之和恒为 1，保证综合分落在同一量纲可比。 */
enum class YieldSpringScheme(val resilienceWeight: Double, val usageWeight: Double, val label: String) {
    BALANCED(0.5, 0.5, "均衡"),
    RESILIENCE_FIRST(0.7, 0.3, "回弹优先");

    companion object {
        /** 按 key 取方案；未知 key 回退均衡，避免调用方拿到 null。 */
        fun fromKey(key: String): YieldSpringScheme {
            return if (key == RESILIENCE_FIRST.name) RESILIENCE_FIRST else BALANCED
        }
    }
}

/**
 * 单条排序结果：综合分与两段贡献分解同时给出。
 * [resilienceShare]/[ropeShare] 为两段在综合分中的占比，合计应≈1；综合分为 0 时两段占比记 0.0。
 */
data class YieldSpringRankEntry(
    val id: String,
    val score: Double,
    val resiliencePart: Double,
    val ropePart: Double,
    val resilienceShare: Double,
    val ropeShare: Double,
    val resilience: Double,
    val ropeUsage: Double,
    val ropeScore: Double
)

/** 排序报告：[entries] 已按综合分降序；[truncated] 标识是否因 TopK 截断。 */
data class YieldSpringWeightReport(
    val schemeKey: String,
    val schemeLabel: String,
    val totalItems: Int,
    val truncated: Boolean,
    val entries: List<YieldSpringRankEntry>
) {
    companion object {
        /** 空报告兜底：无候选时返回确定空对象，调用方不必判空。 */
        fun empty(scheme: YieldSpringScheme): YieldSpringWeightReport {
            return YieldSpringWeightReport(
                schemeKey = scheme.name,
                schemeLabel = scheme.label,
                totalItems = 0,
                truncated = false,
                entries = emptyList()
            )
        }
    }
}

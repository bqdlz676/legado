package io.legado.app.core.host.tunepitchweight

/**
 * 待排序笛品：音准精度分（0–100，越高越好）与制作工时（分钟，越低越好）。
 * 为什么两个方向相反的量放在同一数据类：排序要在同一 Composite 里权衡，
 * 分开传参容易漏掉方向归一化。
 */
data class TunepitchWeightItem(
    val id: String,
    val pitchScore: Double,
    val minutes: Double
)

/**
 * 两套双权重方案：
 * 均衡方案音准 / 工时各半；音准优先方案把七成权重压在音准上，工时只占三成。
 * 权重之和恒为 1，保证 Composite 落在 0–1 之间，便于跨方案对照。
 */
enum class TunepitchWeightScheme(
    val pitchWeight: Double,
    val hourWeight: Double,
    val label: String
) {
    BALANCED(0.5, 0.5, "均衡"),
    PRIORITY_PITCH(0.7, 0.3, "音准优先");

    companion object {
        /** 按名取方案；缺省回落到均衡，避免外部字符串写错导致空指针。 */
        fun byName(name: String?): TunepitchWeightScheme =
            entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: BALANCED
    }
}

/**
 * 排序后条目：Composite 总分、两段归一化得分与逐条贡献分解。
 * pitchShare / hourShare 是该条目内部两段占比（合计 1），
 * 用来解释一条笛品靠前是靠音准还是靠省工。
 */
data class TunepitchWeightRanked(
    val id: String,
    val rank: Int,
    val composite: Double,
    val pitchNorm: Double,
    val hourScore: Double,
    val pitchContribution: Double,
    val hourContribution: Double,
    val pitchShare: Double,
    val hourShare: Double,
    val schemeLabel: String
)

/**
 * 一批笛品的排序结果：带上所用方案、截断后的 TopK 长度与被清洗的异常条目数。
 * 空输入返回空列表结果，宿主不抛异常。
 */
data class TunepitchWeightRankResult(
    val scheme: TunepitchWeightScheme,
    val topK: Int,
    val cleanedCount: Int,
    val items: List<TunepitchWeightRanked>
)

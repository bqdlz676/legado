package io.legado.app.core.host.shedweight

/**
 * 双权重排序数据模型。
 * 为什么把条目、排名结果、权重方案拆成三个不可变类型：排序过程不回写原条目，
 * 贡献分解随排名快照一起固化，避免复用同一对象时权重切换串档；适用条件：纯数据，无平台依赖。
 */

/**
 * 蓑衣待评条目。
 * densityScore：遮雨密实度 0–100，越高越挡雨；grassCost：耗草量（束），越低越省草。
 */
data class WeightItem(
    val name: String,
    val densityScore: Double,
    val grassCost: Double
)

/**
 * 单条排名快照。
 * totalScore 为综合分；densityContrib/costContrib 为两段原始贡献，
 * densityShare/costShare 为两段占比，供逐条分解复核。
 */
data class RankedEntry(
    val name: String,
    val rank: Int,
    val totalScore: Double,
    val densityContrib: Double,
    val costContrib: Double,
    val densityShare: Double,
    val costShare: Double,
    val densityNorm: Double,
    val costNorm: Double
)

/**
 * 权重方案。
 * densityWeight：密实段权重；costWeight：省草段权重；两段权重之和约定为 1，
 * 方案可切但不允许两段此消彼长之外的混搭。
 */
enum class WeightScheme(
    val densityWeight: Double,
    val costWeight: Double,
    val label: String
) {
    // 均衡方案：密实与省草各占一半，默认选型口径
    BALANCED(0.5, 0.5, "均衡"),
    // 省草优先方案：省草段权重升到 0.7，密实段降到 0.3，草料紧张时启用
    GRASS_SAVING(0.3, 0.7, "省草优先")
}

/**
 * 排序结果快照。
 * entries 已按综合分降序；truncated 为 true 表示原条目数多于 TopK 截断数。
 */
data class RankResult(
    val scheme: WeightScheme,
    val entries: List<RankedEntry>,
    val totalItems: Int,
    val requestedTopK: Int,
    val truncated: Boolean
) {
    // 排名条目数：空表为 0，供 Stats 判分母
    val entryCount: Int get() = entries.size
}

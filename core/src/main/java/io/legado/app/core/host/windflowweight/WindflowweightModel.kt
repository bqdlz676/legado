package io.legado.app.core.host.windflowweight

// 两套权重方案：均衡看面积与工时各半；招风优先抬面积权重，扇面越大越靠前。
// 为什么权重写进枚举而不是散在比较器里：方案切换时权重口径集中一处，便于审计两套排序结果。
enum class WeightScheme(
    val areaWeight: Double,
    val laborWeight: Double,
    val label: String
) {
    BALANCED(0.5, 0.5, "均衡"),
    WIND_FIRST(0.7, 0.3, "招风优先");

    // 权重和自检：两套方案权重之和恒为 1，保证得分是份额的凸组合，落在 0–1 区间。
    fun weightSum(): Double {
        return areaWeight + laborWeight
    }
}

/**
 * 待排序扇品条目：面积 cm² 与工时 h 为原始量；id 用于排序并列时的确定性回退。
 */
data class FanEntry(
    val id: String,
    val area: Double,
    val labor: Double
) {

    // 条目自身合法性：id 非空、两项数值有限且非负；Host 筛非法条目复用同一口径。
    fun isUsable(): Boolean {
        if (id.isEmpty()) return false
        if (!area.isFinite() || !labor.isFinite()) return false
        return area >= 0.0 && labor >= 0.0
    }

    // 条目一行描述：供台账列表展示原始面积与工时。
    fun describe(): String {
        return "$id · 面积 $area cm² · 工时 $labor h"
    }
}

/**
 * 排序结果条目：含双份额分解与合成得分；rank 从 1 起。
 * 份额口径：面积段占比 = 条目面积 / 批量面积合计；工时段占比同理。
 */
data class RankEntry(
    val id: String,
    val score: Double,
    val areaShare: Double,
    val laborShare: Double,
    val rank: Int
) {

    // 面积段加权贡献：面积份额乘方案面积权重后的分量，供逐条分解对账。
    fun areaContribution(areaWeight: Double): Double {
        return areaWeight * areaShare
    }

    // 工时段加权贡献：工时份额乘方案工时权重后的分量，与面积分量相加即得分。
    fun laborContribution(laborWeight: Double): Double {
        return laborWeight * laborShare
    }

    // 排名一行描述：名次、id 与得分，保留两位小数。
    fun label(): String {
        val scoreText = String.format("%.4f", score)
        return "#$rank $id 得分 $scoreText"
    }
}

/**
 * 批量排序结果：方案标签、排序后的条目、被剔除的非法条目数与两段合计。
 * 空批量也回确定对象，份额合计落零。
 */
data class WindflowweightModel(
    val scheme: WeightScheme,
    val entries: List<RankEntry>,
    val invalidCount: Int,
    val totalArea: Double,
    val totalLabor: Double
) {

    // 有效条目数：排序结果长度。
    fun validCount(): Int {
        return entries.size
    }

    // 头名 id；空批量回落空串，不返回 null。
    fun topId(): String {
        return entries.firstOrNull()?.id ?: ""
    }

    // 头名得分；空批量回落零。
    fun topScore(): Double {
        return entries.firstOrNull()?.score ?: 0.0
    }

    // 是否有有效条目：供调用方决定是否渲染排名表，空批直接走空态。
    fun hasEntries(): Boolean {
        return entries.isNotEmpty()
    }

    // 取前 k 名：k 非法或超出长度回落全部；返回副本，不暴露内部队列引用。
    fun topList(k: Int): List<RankEntry> {
        if (k <= 0 || k >= entries.size) return entries.toList()
        return entries.take(k)
    }
}

package io.legado.app.core.host.yokeweight

/**
 * 排序结果注记：方案、请求 K、条目总数、TopK 名单与归一化基准。
 * maxLoad / maxMileage 保留是为了复算：换方案时不必重新扫表。
 */
data class YokeWeightStats(
    val scheme: WeightScheme,
    val requestedK: Int,
    val totalCount: Int,
    val top: List<RankedEntry>,
    val maxLoad: Double,
    val maxMileage: Double
) {

    /** 实际返回条数：不超过 K，也不超过表长。 */
    fun returnedCount(): Int {
        return top.size
    }

    /** 名单是否按总分降序：兜底自检，防止排序键写反。 */
    fun isDescending(): Boolean {
        for (i in 1 until top.size) {
            if (top[i].total > top[i - 1].total) return false
        }
        return true
    }

    /** 排名是否连续从 1 起编：缺号说明分片或截断逻辑有漏。 */
    fun ranksCompact(): Boolean {
        top.forEachIndexed { index, entry ->
            if (entry.rank != index + 1) return false
        }
        return true
    }

    /** 方案中文短名透传。 */
    fun schemeLabel(): String {
        return scheme.label
    }

    /** 上榜条目平均分：无上榜条目回退 0，不造除零。 */
    fun averageScore(): Double {
        if (top.isEmpty()) return 0.0
        return top.sumOf { it.total } / top.size
    }

    /** 头名与次名分差：仅一名上榜时分差记 0；用于判断名次是否胶着。 */
    fun leaderGap(): Double {
        if (top.size < 2) return 0.0
        return top[0].total - top[1].total
    }

    /** 名次是否胶着：头名次名分差小于 0.05 视为胶着，提示并列风险。 */
    fun isTightRace(): Boolean {
        return top.size >= 2 && leaderGap() < 0.05
    }

    /** 上榜名单编号清单：供上层直接渲染，不必再解 RankedEntry。 */
    fun idList(): List<String> {
        return top.map { it.id }
    }

    /** 方案权重文案：把配比拼成可读注记，口径与枚举一致。 */
    fun schemeWeightText(): String {
        return "载重 ${scheme.loadWeight}｜里程 ${scheme.mileageWeight}"
    }

    /** 快照：方案、请求 K、总数、上榜编号清单成 Map 透出，榜单本体不内嵌。 */
    fun snapshot(): Map<String, Any> {
        return mapOf(
            "scheme" to scheme.name,
            "requestedK" to requestedK,
            "totalCount" to totalCount,
            "topIds" to idList(),
            "maxLoad" to maxLoad,
            "maxMileage" to maxMileage
        )
    }

    companion object {
        /** 空态兜底注记：载重优先方案、空榜单、基准归零，缺数据时直接取用。 */
        val Empty = YokeWeightStats(
            scheme = WeightScheme.LOAD_FIRST,
            requestedK = 0,
            totalCount = 0,
            top = emptyList(),
            maxLoad = 0.0,
            maxMileage = 0.0
        )
    }
}

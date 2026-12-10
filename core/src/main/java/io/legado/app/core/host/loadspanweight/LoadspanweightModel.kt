package io.legado.app.core.host.loadspanweight

/**
 * 双权重案品排序模型（案作工艺注记，纯 JVM，不读系统钟、不做 IO）。
 *
 * 口径：候选案品按「承载跨距」与「耗材」双权重打分排序。跨距越大、能承的跨度越足，
 * 得分越高；耗材份数越低、越省料，得分越高。两套权重方案可切：
 * 均衡方案跨距与耗材各半；省材优先方案加大耗材权重，跨距权重让位。
 * 归一化在候选集合内做：跨距除以最大跨距，耗材取 1 减耗材占比；集合为空或最大值为零
 * 时归一化记零，不做除法，杜绝除零与 NaN 污染。
 *
 * 本包另出双方案位次对比：同一案品在两套权重下各列第几、名次前移还是后退，
 * 供选案时看出「偏重跨距」与「偏重省材」两种取向的分歧有多大。
 */

/** 权重方案：BALANCED 均衡（跨 0.5 / 材 0.5）；MATERIAL_FIRST 省材优先（跨 0.3 / 材 0.7）。 */
enum class WeightScheme(val spanWeight: Double, val materialWeight: Double, val label: String) {
    BALANCED(0.5, 0.5, "均衡"),
    MATERIAL_FIRST(0.3, 0.7, "省材优先"),
    ;

    companion object {
        /** 按名称取方案；未知名称回落到均衡方案，保证壳层传错也有确定口径。 */
        fun fromName(name: String?): WeightScheme = entries.firstOrNull { it.name == name } ?: BALANCED
    }
}

/** 排序归因：READY 已出榜；EMPTY_LIST 候选为空；INVALID_ITEM 入参非法未入账。 */
enum class WeightReason {
    READY,
    EMPTY_LIST,
    INVALID_ITEM,
}

/** 收口标记，与归因一一对应。 */
enum class WeightMark {
    READY,
    EMPTY_LIST,
    INVALID_ITEM,
}

/**
 * 候选案品（不可变）。
 *
 * @property id 案品标识，由壳层保证唯一；重复 id 由 Host 拒入；并列分时按 id 升序兜底。
 * @property spanMm 承载跨距（mm），越大越足。
 * @property materialUnit 耗材份数（相对单位），越大越费料。
 */
data class CaseItem(
    val id: String,
    val spanMm: Int,
    val materialUnit: Int,
)

/**
 * 单条排序条目（含贡献分解，全部字段非空）。
 *
 * @property id 案品标识。
 * @property rank 名次，从 1 起。
 * @property score 综合得分 = 跨距权重×跨距归一 + 耗材权重×耗材归一。
 * @property spanMm 原值跨距。
 * @property materialUnit 原值耗材份数。
 * @property spanNorm 跨距归一值 0–1。
 * @property materialNorm 耗材归一值 0–1（省料方向）。
 * @property spanShare 跨距段占比 = 跨距段得分 / 综合得分；得分为零记 0。
 * @property materialShare 耗材段占比 = 耗材段得分 / 综合得分；得分为零记 0。
 * @property dominance 贡献主导标注：跨距段明显占优记跨距主导，耗材段明显占优记省材主导，
 *  两段接近记均衡贡献；差值阈值取 0.15，避免占比小幅波动反复改标注。
 */
data class RankEntry(
    val id: String,
    val rank: Int,
    val score: Double,
    val spanMm: Int,
    val materialUnit: Int,
    val spanNorm: Double,
    val materialNorm: Double,
    val spanShare: Double,
    val materialShare: Double,
    val dominance: String,
)

/**
 * 双方案位次对比条目（全部字段非空）。
 *
 * @property id 案品标识。
 * @property rankBalanced 均衡方案名次，从 1 起；空集合记 0。
 * @property rankMaterial 省材优先方案名次，从 1 起；空集合记 0。
 * @property scoreBalanced 均衡方案得分。
 * @property scoreMaterial 省材优先方案得分。
 * @property rankDelta 名次差 = 均衡名次 - 省材名次；正数表示省材方案下更靠前，
 *  负数表示更靠后，零表示两方案同位次。
 */
data class SchemeShift(
    val id: String,
    val rankBalanced: Int,
    val rankMaterial: Int,
    val scoreBalanced: Double,
    val scoreMaterial: Double,
    val rankDelta: Int,
)

/**
 * 榜单汇总指标（全部字段非空）。
 *
 * @property entryCount 参与汇总的条目数。
 * @property topScore 榜首得分；空榜记 0。
 * @property runnerUpScore 次席得分；不足两条记 0。
 * @property scoreGap 榜首与次席分差；不足两条记 0，供看榜首优势是否拉开。
 * @property averageScore 全量候选平均得分；空榜记 0。
 */
data class RankSummary(
    val entryCount: Int,
    val topScore: Double,
    val runnerUpScore: Double,
    val scoreGap: Double,
    val averageScore: Double,
)

/**
 * 榜单结论（全部字段非空，禁 null 兜底）。
 *
 * @property reason 归因。
 * @property scheme 本次出榜所用权重方案。
 * @property requestedK 入参 TopK；≤0 表示全量。
 * @property total 入账候选总数。
 * @property entries 落榜条目，按得分降序、id 升序。
 * @property comparison 双方案位次对比，覆盖全部入账候选，与截榜 TopK 无关。
 * @property summary 全量得分汇总指标，不随 TopK 截榜缩水。
 */
data class RankingResult(
    val reason: WeightReason,
    val scheme: WeightScheme,
    val requestedK: Int,
    val total: Int,
    val entries: List<RankEntry>,
    val comparison: List<SchemeShift>,
    val summary: RankSummary,
)

/** 事件封闭集合：壳层发动作，排序规则收口在 [LoadspanweightHost]。 */
sealed interface WeightEvent {

    /** 入账候选；跨距或耗材为负、id 空白或重复都不入账，记非法。 */
    data class Add(
        val id: String,
        val spanMm: Int,
        val materialUnit: Int,
        val nowMs: Long,
    ) : WeightEvent

    /** 按方案出 TopK 榜；k ≤ 0 出全量。 */
    data class Rank(
        val k: Int,
        val scheme: WeightScheme,
        val nowMs: Long,
    ) : WeightEvent

    /** 复位：清空候选与榜单（累计统计不清零）。 */
    data object Reset : WeightEvent
}

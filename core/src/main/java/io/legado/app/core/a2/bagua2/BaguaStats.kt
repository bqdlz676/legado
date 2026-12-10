package io.legado.app.core.a2.bagua2

/**
 * 成卦画像只读快照。
 *
 * @param hexagramCount 成卦上报总次数
 * @param relatedCount 与对照卦成立错卦 / 综卦关系（related）次数
 * @param clampedCount 合成序号越界被钳制（clamped）次数
 * @param invalidCount 上下卦含非法编码（invalid）次数
 * @param trigramDistribution 八卦出现分布：卦序 0..7 → 出现次数（上下卦各计一次）
 */
data class BaguaStats(
    val hexagramCount: Long,
    val relatedCount: Long,
    val clampedCount: Long,
    val invalidCount: Long,
    val trigramDistribution: Map<Int, Int>,
) {

    companion object {
        /** 空基线：计数归零、分布空表，避免下游对 null 快照拆字段。 */
        val Empty: BaguaStats = BaguaStats(0, 0, 0, 0, emptyMap())
    }
}

/**
 * 成卦累加器：卦象结果与关系判定同条到达，就地递增后取快照冻结一帧。
 *
 * 为什么关系计数随卦象同条入账：related 是两卦对照的结论，单卦本身无从判定；
 * 拆开记录会让关系计数找不到对应卦象，对账时两边次数对不上。
 */
class BaguaStatsRecorder {

    private var hexagramCount = 0L
    private var relatedCount = 0L
    private var clampedCount = 0L
    private var invalidCount = 0L
    private val distribution = HashMap<Int, Int>()

    /** 上报一卦及其关系判定：累计计数与上下卦分布。 */
    fun record(hexagram: HexagramResult, relation: Relation) {
        hexagramCount++
        if (relation != Relation.NONE) relatedCount++
        if (hexagram.clamped) clampedCount++
        if (hexagram.invalid) invalidCount++
        distribution[hexagram.lower] = distribution.getOrDefault(hexagram.lower, 0) + 1
        distribution[hexagram.upper] = distribution.getOrDefault(hexagram.upper, 0) + 1
    }

    /** 取当前计数只读快照；未出现的卦序不补零，分布表只记实际出现的卦。 */
    fun snapshot(): BaguaStats = BaguaStats(
        hexagramCount = hexagramCount,
        relatedCount = relatedCount,
        clampedCount = clampedCount,
        invalidCount = invalidCount,
        trigramDistribution = distribution.toMap(),
    )
}

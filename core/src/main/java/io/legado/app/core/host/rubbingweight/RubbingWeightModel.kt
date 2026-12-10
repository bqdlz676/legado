package io.legado.app.core.host.rubbingweight

/**
 * 碑刻排序双权重（rubbingweight）口径：按可识字率与年代两个维度加权打分。
 *
 * 适用条件：同一批次内横向比较；年代分在批内做归一化，跨批次不可直接比总分。
 * 两套内置权重可切换：可读性优先、年代优先。
 */

/** 排序条目：legibility 为可识字率 [0,1]，year 为公元纪年（公元前取负）。 */
data class RubbingWeightEntry(
    val id: String,
    val name: String,
    val legibility: Double,
    val year: Int
) {
    /** 条目是否具备打分前提：编号非空；可读率由 Host 兜底，不在此拦截。 */
    val hasIdentity: Boolean get() = id.isNotBlank()
}

/**
 * 权重方案：两个分量权重，和为 1。
 *
 * 为什么权重和为 1：保证两套方案总分都落在 [0,1]，可跨方案比较分值尺度；
 * 若分量各自放大，TopK 次序虽不变，但贡献分解会失去统一口径。
 */
data class RubbingScheme(
    val key: String,
    val label: String,
    val wLegibility: Double,
    val wEra: Double
) {
    /** 分量取向：可读性权重更高记为可读性取向，反之年代取向。 */
    val orientation: String
        get() = if (wLegibility >= wEra) "可读性取向" else "年代取向"

    companion object {
        /** 可读性优先：重视现存文字价值，年代仅作辅助。 */
        val READABILITY_FIRST: RubbingScheme =
            RubbingScheme("readability", "可读性优先", 0.7, 0.3)

        /** 年代优先：重视文物年代价值，可读率仅作辅助。 */
        val ERA_FIRST: RubbingScheme =
            RubbingScheme("era", "年代优先", 0.3, 0.7)

        /** 内置方案表：切换时按 key 取，不允许在业务代码里临时改权重。 */
        val BUILT_IN: List<RubbingScheme> = listOf(READABILITY_FIRST, ERA_FIRST)
    }
}

/**
 * 排序结果条目：总分与两项贡献分解并列给出，便于复核分数从何而来。
 *
 * @param legPart 可读性贡献 = wLegibility × 可读率分
 * @param eraPart 年代贡献 = wEra × 年代归一化分
 * @param legShare 可读性贡献占总分比；总分零时取零
 * @param rank 名次，从 1 起；0 表示未入榜（空榜兜底）
 */
data class RubbingRanked(
    val id: String,
    val name: String,
    val rank: Int,
    val totalScore: Double,
    val legPart: Double,
    val eraPart: Double,
    val legShare: Double,
    val schemeKey: String,
    val note: String
) {
    companion object {
        /** 空榜兜底条目：全零、名次 0，保证上层取首条不出现 null。 */
        val EMPTY: RubbingRanked = RubbingRanked(
            id = "",
            name = "",
            rank = 0,
            totalScore = 0.0,
            legPart = 0.0,
            eraPart = 0.0,
            legShare = 0.0,
            schemeKey = "",
            note = "空榜兜底"
        )
    }
}

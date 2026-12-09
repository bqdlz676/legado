package io.legado.app.core.host.rudderweight

/**
 * 双权重排序主机：按推进力与稳度余量加权打分，输出 TopK 与逐条贡献分解。
 * 计算口径：同批内 min-max 归一化 → 按方案权重线性加权 → 总分降序；
 * 并列时按船 id 升序兜底，保证同一输入两次排序结果一致。
 */
class RudderWeightHost {

    /**
     * 主入口：对一批船打分并取前 K。
     * @param topK 保留条数；传入 0 或负数返回空表，大于船数则返回全量。
     */
    fun rank(
        boats: List<RudderWeightBoat>,
        scheme: RudderWeightScheme,
        topK: Int
    ): List<RudderWeightScore> {
        val ordered = fullRank(boats, scheme)
        val k = topK.coerceIn(0, ordered.size)
        if (k == 0) return emptyList()
        // 名次在截断后的 TopK 内从 1 起编号；未入选条目保持名次 0。
        return ordered.take(k).mapIndexed { index, score -> score.copy(rank = index + 1) }
    }

    /** 全量排名：不截断，名次覆盖整批；供需要完整位次的统计层使用。 */
    fun rankAll(boats: List<RudderWeightBoat>, scheme: RudderWeightScheme): List<RudderWeightScore> {
        return fullRank(boats, scheme).mapIndexed { index, score -> score.copy(rank = index + 1) }
    }

    /** 内部编排：清洗、归一化、加权、排序一条龙；空批返回空表。 */
    private fun fullRank(
        boats: List<RudderWeightBoat>,
        scheme: RudderWeightScheme
    ): List<RudderWeightScore> {
        if (boats.isEmpty()) return emptyList()
        val clean = boats.map { sanitize(it) }
        val thrustMin = clean.minOf { it.thrust }
        val thrustMax = clean.maxOf { it.thrust }
        val stabMin = clean.minOf { it.stability }
        val stabMax = clean.maxOf { it.stability }

        val scored = clean.map { boat ->
            val nThrust = normalize(boat.thrust, thrustMin, thrustMax)
            val nStab = normalize(boat.stability, stabMin, stabMax)
            val thrustPart = scheme.thrustWeight * nThrust
            val stabPart = scheme.stabilityWeight * nStab
            val total = thrustPart + stabPart
            // 总分接近零时两段占比都记零，避免 0/0 产生 NaN；正常情况下两段占比和为 1。
            val thrustShare = if (total <= 0.0) 0.0 else thrustPart / total
            val stabShare = if (total <= 0.0) 0.0 else stabPart / total
            RudderWeightScore(
                rank = 0,
                boat = boat,
                normalizedThrust = nThrust,
                normalizedStability = nStab,
                thrustSegmentShare = thrustShare,
                stabilitySegmentShare = stabShare,
                totalScore = total,
                scheme = scheme.code
            )
        }

        return scored.sortedWith(
            compareByDescending<RudderWeightScore> { it.totalScore }
                .thenBy { it.boat.id }
        )
    }

    /** 数值兜底：NaN 与负值都按 0 处理；负值视为缺测，不参与归一化拉伸。 */
    private fun sanitize(boat: RudderWeightBoat): RudderWeightBoat {
        val thrust = if (!boat.thrust.isFinite() || boat.thrust < 0.0) 0.0 else boat.thrust
        val stability = if (!boat.stability.isFinite() || boat.stability < 0.0) 0.0 else boat.stability
        return boat.copy(thrust = thrust, stability = stability)
    }

    /**
     * min-max 归一化到 [0,1]；整批同值时区间为零，统一回 0.5 中性分，
     * 避免除零，也不让同值船无端得零分。
     */
    private fun normalize(value: Double, min: Double, max: Double): Double {
        val span = max - min
        if (span <= 0.0) return 0.5
        return ((value - min) / span).coerceIn(0.0, 1.0)
    }

    /** 便捷入口：按 code 选方案，未知 code 由方案枚举回退均衡。 */
    fun rankByCode(
        boats: List<RudderWeightBoat>,
        schemeCode: String,
        topK: Int
    ): List<RudderWeightScore> {
        return rank(boats, RudderWeightScheme.fromCode(schemeCode), topK)
    }

    /** TopK 船 id 列表：供榜单层只取名次，不再重复解析得分对象。 */
    fun topIds(scores: List<RudderWeightScore>): List<String> {
        return scores.map { it.boat.id }
    }

    /**
     * 某船总分在整批中的百分位：0..1，越高越靠前；空批返回 0。
     * 百分位按「低于该船的条数 / 总条数」计，并列不额外拉开。
     */
    fun percentile(score: RudderWeightScore, all: List<RudderWeightScore>): Double {
        if (all.isEmpty()) return 0.0
        val below = all.count { it.totalScore < score.totalScore }
        return below.toDouble() / all.size
    }

    /** 高于平均分的条目数：供统计层判断头部是否拉开差距。 */
    fun countAboveAverage(scores: List<RudderWeightScore>): Int {
        if (scores.isEmpty()) return 0
        val avg = scores.sumOf { it.totalScore } / scores.size
        return scores.count { it.totalScore > avg }
    }

    /** 单条贡献注记：把两段占比译成一句说明，供卡片层落文案。 */
    fun explain(score: RudderWeightScore): String {
        val thrustPct = (score.thrustSegmentShare * 100).toInt()
        val stabPct = (score.stabilitySegmentShare * 100).toInt()
        return "推进段 $thrustPct%，稳度段 $stabPct%"
    }

    /** 方案标签直查：未知 code 回退均衡标签，展示层不出现空串。 */
    fun schemeLabel(code: String): String {
        return RudderWeightScheme.fromCode(code).label
    }

    /** 两条是否同分：总分相等即并列；并列时名次由 id 升序兜底。 */
    fun isTied(a: RudderWeightScore, b: RudderWeightScore): Boolean {
        return a.totalScore == b.totalScore
    }

    /** 前 N 名船 id：N 大于表长时取全表；N 非正返回空表。 */
    fun topNIds(scores: List<RudderWeightScore>, n: Int): List<String> {
        if (n <= 0) return emptyList()
        return scores.take(n).map { it.boat.id }
    }

    /** 推进主导条目数：推进占比过半的船有多少，反映本批名次是否吃推力。 */
    fun thrustHeavyCount(scores: List<RudderWeightScore>): Int {
        return scores.count { it.isThrustHeavy }
    }

    /** 两条得分差：前者减后者；供并列检测与名次差注记使用。 */
    fun scoreGap(a: RudderWeightScore, b: RudderWeightScore): Double {
        return a.totalScore - b.totalScore
    }

    /** 表内最低分：空表返回零。 */
    fun minScore(scores: List<RudderWeightScore>): Double {
        return scores.minOfOrNull { it.totalScore } ?: 0.0
    }

    /** 表内最高分：空表返回零；与榜首得分一致，单独暴露便于对照。 */
    fun maxScore(scores: List<RudderWeightScore>): Double {
        return scores.maxOfOrNull { it.totalScore } ?: 0.0
    }

    /** 表内所用方案 code：空表返回空串。 */
    fun schemeOf(scores: List<RudderWeightScore>): String {
        return scores.firstOrNull()?.scheme ?: ""
    }

    /** 推进维度均分：归一化推进分的平均，反映整批推力水平。 */
    fun averageNormalizedThrust(scores: List<RudderWeightScore>): Double {
        if (scores.isEmpty()) return 0.0
        return scores.sumOf { it.normalizedThrust } / scores.size
    }

    /** 稳度维度均分：归一化稳度分的平均，反映整批稳度水平。 */
    fun averageNormalizedStability(scores: List<RudderWeightScore>): Double {
        if (scores.isEmpty()) return 0.0
        return scores.sumOf { it.normalizedStability } / scores.size
    }
}

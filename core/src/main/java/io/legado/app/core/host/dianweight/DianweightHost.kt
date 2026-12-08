package io.legado.app.core.host.dianweight

/**
 * 单张纸样的排序记录：总分与双项贡献分解一并保留。
 * densityPart / absorbPart 为加权后的绝对贡献，densityShare / absorbShare 为占比，便于渲染层拆解纸性来源。
 */
data class ScoreRecord(
    val name: String,
    val score: Double,
    val densityPart: Double,
    val absorbPart: Double,
    val densityShare: Double,
    val absorbShare: Double,
    val rank: Int
)

/**
 * 双权重排序状态机：逐条校验 → 加权打分 → 按总分降序排名 → 截取 TopK。
 * 为什么排名在 Host 内而不是 Stats 内：Stats 只做只读汇总，排序是有方向的计算动作，职责分开。
 */
class DianweightHost {

    /**
     * 对一批纸样按指定方案排序，只收录合法条目。
     * 同分按名称升序兜底：保证任何输入下榜单顺序确定，不会随集合遍历顺序漂移。
     */
    fun rank(papers: List<PaperFiber>, scheme: WeightScheme): List<ScoreRecord> {
        val valid = papers.filter { FiberValidator.validate(it) == FiberIssue.OK }
        return valid
            .map { score(it, scheme) }
            .sortedWith(compareByDescending<ScoreRecord> { it.score }.thenBy { it.name })
            .mapIndexed { index, record -> record.copy(rank = index + 1) }
    }

    /**
     * 截取 TopK。
     * K 小于等于 0 返回空榜；K 超过合法总数返回全部合法条目，两种边界都给确定结果。
     */
    fun topK(papers: List<PaperFiber>, scheme: WeightScheme, k: Int): List<ScoreRecord> {
        if (k <= 0) return emptyList()
        return rank(papers, scheme).take(k)
    }

    /**
     * 加权打分（纯函数）。
     * 得分 = 权重×纤维密度 + 权重×吸墨率；两项权重和为 1，故得分仍在 [0,1]。
     * 得分为 0 时占比对半摊平：避免除零，也让零分纸样的贡献分解有确定展示值。
     */
    private fun score(paper: PaperFiber, scheme: WeightScheme): ScoreRecord {
        val densityPart = scheme.wDensity * paper.fiberDensity
        val absorbPart = scheme.wAbsorb * paper.inkAbsorb
        val score = densityPart + absorbPart

        val densityShare: Double
        val absorbShare: Double
        if (score == 0.0) {
            densityShare = 0.5
            absorbShare = 0.5
        } else {
            densityShare = densityPart / score
            absorbShare = absorbPart / score
        }

        return ScoreRecord(
            name = paper.name,
            score = score,
            densityPart = densityPart,
            absorbPart = absorbPart,
            densityShare = densityShare,
            absorbShare = absorbShare,
            rank = 0
        )
    }
}

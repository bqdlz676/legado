package io.legado.app.core.people.dossier.disambig

/**
 * 候选打分明细行（分项留痕，便于回读「凭什么给这个分」）。
 *
 * @param key 判据键（dynasty / deed / source / dynasty-conflict）。
 * @param score 分项分值（可为负）。
 * @param note 一句话依据。
 */
data class ScoreLine(
    val key: String,
    val score: Int,
    val note: String,
)

/**
 * 打分后候选视图：总分、分项、重合事迹与独立来源数。
 *
 * 〔DUP 隔离〕更名自 `ScoredCandidate`，避开
 * `core.recommend.score.RecommendationScorer.ScoredCandidate` 的同名嵌套类型。
 */
data class DisambigScored(
    val candidateId: String,
    val name: String,
    val dynasty: String,
    val totalScore: Int,
    val sourceCount: Int,
    val matchedDeeds: List<String>,
    val lines: List<ScoreLine>,
)

/**
 * 消歧打分纯函数件：按朝代、事迹重合、来源数逐项计分；不读时钟、不取随机、不改入参。
 */
object DisambigScorer {

    /**
     * 对单个候选打分。
     *
     * @param hintDynasty 上下文朝代提示；空串表示提示缺失，朝代判据不启用。
     * @param hintDeeds 上下文事迹关键词清单。
     */
    fun score(
        candidate: DisambigCandidate,
        hintDynasty: String,
        hintDeeds: List<String>,
    ): DisambigScored {
        val lines = ArrayList<ScoreLine>()
        val candDynasty = candidate.dynasty.trim()

        // 朝代：一致加分，明确冲突减分；两侧缺一不启用，记中性不扣分。
        val hintDyn = hintDynasty.trim()
        if (hintDyn.isNotEmpty() && candDynasty.isNotEmpty()) {
            if (hintDyn == candDynasty) {
                lines.add(ScoreLine("dynasty", DisambigWeights.W_DYNASTY, "朝代提示「$hintDyn」与候选朝代一致"))
            } else {
                lines.add(
                    ScoreLine(
                        "dynasty-conflict", -DisambigWeights.M_DYNASTY_CONFLICT,
                        "朝代提示「$hintDyn」与候选朝代「$candDynasty」互斥",
                    ),
                )
            }
        }

        // 事迹重合：提示事迹与候选事迹逐项比对；重合条数封顶，防长清单刷分。
        val hintSet = hintDeeds.map { it.trim() }.filter { it.isNotEmpty() }.toSet()
        val matched = candidate.deeds.map { it.trim() }
            .filter { it.isNotEmpty() && it in hintSet }
            .distinct()
            .take(DisambigWeights.DEED_MATCH_CAP)
        if (matched.isNotEmpty()) {
            lines.add(ScoreLine("deed", DisambigWeights.W_DEED_MATCH * matched.size,
                "重合事迹 ${matched.size} 条：${matched.joinToString("、")}"))
        }

        // 来源：独立来源去重计数，封顶计分；孤证在裁决件降档。
        val sources = candidate.sourceRefs.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        val sourceBonus = sources.take(DisambigWeights.SOURCE_CAP).size * DisambigWeights.W_SOURCE
        if (sourceBonus > 0) {
            lines.add(ScoreLine("source", sourceBonus,
                "独立来源 ${sources.size} 条，计分上限 ${DisambigWeights.SOURCE_CAP} 条"))
        }

        val total = lines.sumOf { it.score }
        return DisambigScored(
            candidateId = candidate.candidateId.trim(),
            name = candidate.name.trim(),
            dynasty = candDynasty,
            totalScore = total,
            sourceCount = sources.size,
            matchedDeeds = matched,
            lines = lines,
        )
    }

    /** 批量打分并按总分降序、同分按标识字典序（确定性稳定排序，同输入两次结果一致）。 */
    fun rank(
        candidates: List<DisambigCandidate>,
        hintDynasty: String,
        hintDeeds: List<String>,
    ): List<DisambigScored> = candidates.map { score(it, hintDynasty, hintDeeds) }
        .sortedWith(compareByDescending<DisambigScored> { it.totalScore }.thenBy { it.candidateId })
}

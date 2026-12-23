package io.legado.app.core.chronicle.gene2

/**
 * 同名人物候选档案：四维皆可空，空维不参与打分。
 *
 * @param id 候选唯一标识
 * @param birthYear 生年；未知为 null
 * @param nativePlace 籍贯；未知为 null 或空白串
 * @param office 官职；未知为 null 或空白串
 * @param works 代表著作；未知为 null 或空白串
 */
data class GeneProfile(
    val id: String,
    val birthYear: Int?,
    val nativePlace: String?,
    val office: String?,
    val works: String?,
)

/**
 * 消歧结果：入选者 + 可解释分项分。
 *
 * @param chosen 入选候选 id
 * @param scores 各候选总分（四维命中权重之和）
 * @param breakdown 各候选分项分：维度名 → 命中权重；未命中维度不入表
 */
data class DisambigResult(
    val chosen: String,
    val scores: Map<String, Int>,
    val breakdown: Map<String, Map<String, Int>>,
)

/**
 * 同名消歧：按生年 / 籍贯 / 官职 / 著作四维加权打分。
 *
 * 权重：生年 40、籍贯 25、官职 20、著作 15（生年排他性最强故权重最高）。
 * 查询四维全缺（全 null / 空白串）判 undecidable，返 null 不猜；
 * 候选总分并列第一亦返 null——证据不足不硬选。
 */
object Disambig {

    private const val W_YEAR: Int = 40
    private const val W_PLACE: Int = 25
    private const val W_OFFICE: Int = 20
    private const val W_WORKS: Int = 15

    /**
     * 从 [candidates] 中选出与 [query] 最吻合者；证据不足返 null。
     */
    fun resolve(query: GeneProfile, candidates: List<GeneProfile>): DisambigResult? {
        val qYear = query.birthYear
        val qPlace = query.nativePlace?.takeIf { it.isNotBlank() }
        val qOffice = query.office?.takeIf { it.isNotBlank() }
        val qWorks = query.works?.takeIf { it.isNotBlank() }
        if (qYear == null && qPlace == null && qOffice == null && qWorks == null) return null

        val scores = mutableMapOf<String, Int>()
        val breakdown = mutableMapOf<String, Map<String, Int>>()
        for (c in candidates) {
            val parts = linkedMapOf<String, Int>()
            var total = 0
            if (qYear != null && c.birthYear == qYear) {
                parts["birthYear"] = W_YEAR
                total += W_YEAR
            }
            if (qPlace != null && c.nativePlace == qPlace) {
                parts["nativePlace"] = W_PLACE
                total += W_PLACE
            }
            if (qOffice != null && c.office == qOffice) {
                parts["office"] = W_OFFICE
                total += W_OFFICE
            }
            if (qWorks != null && c.works == qWorks) {
                parts["works"] = W_WORKS
                total += W_WORKS
            }
            scores[c.id] = total
            breakdown[c.id] = parts
        }

        val top = scores.values.maxOrNull() ?: return null
        val best = scores.filterValues { it == top }
        if (best.size != 1) return null
        return DisambigResult(chosen = best.keys.first(), scores = scores, breakdown = breakdown)
    }
}

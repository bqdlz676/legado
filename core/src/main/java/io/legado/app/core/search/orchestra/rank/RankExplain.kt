package io.legado.app.core.search.orchestra.rank

/**
 * 单条命中的分数拆解（不可变）：原始分 → 归一 → 权重 → 加成 → 最终分逐档留痕，
 * 另附排查备注，供「为什么这条排前面 / 后面」回查。
 *
 * @param bookId 归属书籍 id
 * @param source 召回来源
 * @param rawScore 来源原始得分
 * @param normalized 源内归一值 [0,1]
 * @param weight 来源权重
 * @param boost 实际书架加成（已触顶）
 * @param finalScore 最终排序分 [0,1]
 * @param flags 命中的书架信号位
 * @param notes 人类可读排查备注；空集合表示无特殊说明
 */
data class ScoreBreakdown(
    val bookId: String,
    val source: String,
    val rawScore: Float,
    val normalized: Float,
    val weight: Float,
    val boost: Float,
    val finalScore: Float,
    val flags: Set<BookFlag>,
    val notes: List<String>,
)

/**
 * 分数拆解生成（纯函数）：逐条把 [RankedHit] 各档分数摊平，并标注权重为 0、有无加成、
 * 来源内最低等分界情形。备注只做事实标注，不重新打分、不改排序。
 *
 * 〔边界〕空输入返回空表；纯函数同参同果；不读时钟 / IO / 随机。
 */
object RankExplain {

    fun explain(items: List<RankedHit>): List<ScoreBreakdown> = items.map { r ->
        val notes = mutableListOf<String>()
        if (r.weight == 0f) notes += "来源权重为 0，基准分被压至 0"
        if (r.boost == 0f) {
            notes += "无书架加成"
        } else {
            notes += "书架加成：" + r.flags.joinToString(",") { it.name }
        }
        if (r.normalized <= 0f && r.weight > 0f) notes += "来源内相对得分最低"
        if (r.finalScore >= 1f) notes += "最终分已达上限 1"
        ScoreBreakdown(
            bookId = r.item.bookId,
            source = r.item.source,
            rawScore = r.item.rawScore,
            normalized = r.normalized,
            weight = r.weight,
            boost = r.boost,
            finalScore = r.finalScore,
            flags = r.flags,
            notes = notes.toList(),
        )
    }
}

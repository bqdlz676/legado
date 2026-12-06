package io.legado.app.core.people.dossier.disambig

/**
 * 同名者候选（待消歧的人物条目；纯数据，打分器只读不改）。
 *
 * @param candidateId 候选稳定标识；空白落 Unacceptable。
 * @param name 人名（同名组内字面相同，仅作留痕）。
 * @param dynasty 候选朝代；与提示朝代一致加分，明确冲突减分。
 * @param deeds 关键事迹关键词清单；与上下文事迹重合度是排第二的排他维度。
 * @param sourceRefs 独立来源标识清单；去重后计数即来源数，用于多源交叉验证。
 * @param birthYear 生年数值（可选）；卒年同口径。
 * @param deathYear 卒年数值（可选）。
 */
data class DisambigCandidate(
    val candidateId: String,
    val name: String,
    val dynasty: String,
    val deeds: List<String>,
    val sourceRefs: List<String>,
    val birthYear: Int?,
    val deathYear: Int?,
)

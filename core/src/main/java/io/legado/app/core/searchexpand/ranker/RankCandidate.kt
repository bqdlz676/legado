package io.legado.app.core.searchexpand.ranker

/**
 * 待排序的一条命中候选（结果排序包输入模型，纯 JVM 不可变值）。
 *
 * 〔分工边界〕本件只承载命中原始字段；位置加权、同分长度破并列、稳定排序都在 [HitRanker]
 * 内完成，本类不做任何加工，便于上游召回后逐条喂入统一排序。
 *
 * @param originalIndex 在原始候选序列中的下标；稳定排序兜底键，重排后不许丢
 * @param surface 命中文面；空白（`null` 不出现，折叠后为空串）在排序时剔入留痕、不占位
 * @param hitPosition 命中起始下标（在查询串 / 文档片段中的位次）；负值钳 0，越靠前加权越高
 * @param matchLength 命中词长；负值钳 0，同分时长者优先
 */
data class RankCandidate(
    val originalIndex: Int,
    val surface: String,
    val hitPosition: Int,
    val matchLength: Int,
)

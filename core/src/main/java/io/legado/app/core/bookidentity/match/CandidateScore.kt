package io.legado.app.core.bookidentity.match

/**
 * 候选匹配评分：总分 0f..1f，布尔位记录命中来源，便于阈值判定与归组追溯原因。
 */
data class CandidateScore(
    val score: Float,
    val titleHit: Boolean,
    val authorHit: Boolean,
    val isbnHit: Boolean
)

package io.legado.app.core.summary.score

/**
 * 分数归一化：把整数打分线性映射到 0f..1f，供选句环节按相对高低排序。
 */
object ScoreNormalizer {

    // 全相等时的占位归一值：既不偏向头部也不偏向尾部，交给选句环节按序号兜底
    private const val EQUAL_PLACEHOLDER = 0.5f

    /**
     * 空表原样回空；最小值映射 0f、最大值映射 1f；所有分数相等时统一给 0.5f，
     * 避免分母为 0 导致除零异常。
     */
    fun normalize(scores: List<Int>): List<Float> {
        if (scores.isEmpty()) return emptyList()

        val min = scores.min()
        val max = scores.max()
        if (max == min) return List(scores.size) { EQUAL_PLACEHOLDER }

        val range = (max - min).toFloat()
        return scores.map { ((it - min).toFloat() / range) }
    }
}

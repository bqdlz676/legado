package io.legado.app.core.a2.rank2

/**
 * 单词条单字段打分结果快照。
 *
 * @param score 饱和词频乘字段权重后的得分；degenerate 时恒为 0
 * @param clamped k1 或 b 越界被钳到合法区间时置 true
 * @param degenerate 文档长度为 0（空文档）时置 true，记 0 分
 */
data class ScoreResult(
    val score: Double,
    val clamped: Boolean,
    val degenerate: Boolean,
)

/**
 * BM25 式词频饱和打分器：词频随出现次数边际递减，再乘字段权重。
 *
 * 为什么只取饱和项不带 IDF：本层只对单字段单词条出分，文档频率归倒排层统计；
 * 两层分开后，同一套饱和口径可被召回与排序复用。
 */
object RankScorer {

    /** k1 合法下边界：低于此值词频饱和过快，区分度塌缩。 */
    const val K1_MIN: Double = 0.5

    /** k1 合法上边界：高于此值饱和过慢，退化成裸词频。 */
    const val K1_MAX: Double = 3.0

    /** b 合法下边界：0 为不做长度归一。 */
    const val B_MIN: Double = 0.0

    /** b 合法上边界：1 为完全按文档长度归一。 */
    const val B_MAX: Double = 1.0

    /**
     * 计算单字段得分。
     *
     * @param freq 词在文档内出现次数；负值按 0 计，避免脏输入拉低饱和项
     * @param docLen 文档长度（字数）；0 判 degenerate 记 0 分
     * @param avgDocLen 语料平均文档长度；≤0 时长度比退回 1，堵住除零
     * @param k1 词频饱和强度；越界钳到 [K1_MIN, K1_MAX] 标 clamped
     * @param b 长度归一权重；越界钳到 [B_MIN, B_MAX] 标 clamped
     * @param fieldWeight 字段权重；负值按 0 计
     */
    fun score(
        freq: Int,
        docLen: Int,
        avgDocLen: Int,
        k1: Double,
        b: Double,
        fieldWeight: Double,
    ): ScoreResult {
        if (docLen <= 0) {
            return ScoreResult(score = 0.0, clamped = false, degenerate = true)
        }
        var clamped = false
        val k1Fixed = k1.coerceIn(K1_MIN, K1_MAX)
        if (k1Fixed != k1) clamped = true
        val bFixed = b.coerceIn(B_MIN, B_MAX)
        if (bFixed != b) clamped = true
        val f = if (freq < 0) 0 else freq
        val w = if (fieldWeight < 0.0) 0.0 else fieldWeight
        val lenRatio = if (avgDocLen > 0) docLen.toDouble() / avgDocLen.toDouble() else 1.0
        val saturation = f.toDouble() * (k1Fixed + 1.0) /
            (f.toDouble() + k1Fixed * (1.0 - bFixed + bFixed * lenRatio))
        return ScoreResult(score = saturation * w, clamped = clamped, degenerate = false)
    }
}

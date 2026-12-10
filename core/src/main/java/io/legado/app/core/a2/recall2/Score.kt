package io.legado.app.core.a2.recall2

/**
 * 打分三因子原始取值，约定各自归一到 0..1。
 *
 * @param frequency 词频因子：命中词在候选文本中的出现强度
 * @param position 位置因子：命中位置越靠前得分越高（靠前章节 / 靠前字段）
 * @param freshness 新鲜度因子：内容越新得分越高（更新时间距今天数的归一反向值）
 */
data class ScoreFactors(
    val frequency: Double,
    val position: Double,
    val freshness: Double,
)

/**
 * 打分结果快照。
 *
 * @param score 加权总分；三因子全零时得分恒为 0
 * @param zeroScore 三因子全部为 0 时置 true。为什么单独留标：零分候选与「打分链路
 *  漏喂因子」在分数上都是 0，混在一起无法区分，上游需要这个标决定是丢弃还是排查。
 */
data class ScoreResult(
    val score: Double,
    val zeroScore: Boolean,
)

/**
 * 召回打分器：词频 + 位置 + 新鲜度三因子加权求和。
 *
 * 权重口径：三权之和为 1，分数可直接与同口径候选横向比较。
 */
object RecallScorer {

    /** 词频权重：相关性主信号，命中词出现强度最能说明候选与查询相关，故占半。 */
    const val WEIGHT_FREQUENCY: Double = 0.5

    /** 位置权重：次要信号，位置靠前只起加分作用，不能压过词频本身的相关性。 */
    const val WEIGHT_POSITION: Double = 0.3

    /** 新鲜度权重：调节信号，只在相关性接近时影响排序，故占比最低。 */
    const val WEIGHT_FRESHNESS: Double = 0.2

    /**
     * 计算单候选得分。
     *
     * 防御口径：负因子按 0 计，避免脏输入把总分拉成负数；零分判定看原始因子是否
     * 全为 0，而不是看加权结果，防止两个负因子抵消出 0 被误标 zeroScore。
     */
    fun score(factors: ScoreFactors): ScoreResult {
        val frequency = factors.frequency.coerceAtLeast(0.0)
        val position = factors.position.coerceAtLeast(0.0)
        val freshness = factors.freshness.coerceAtLeast(0.0)
        val total = WEIGHT_FREQUENCY * frequency +
            WEIGHT_POSITION * position +
            WEIGHT_FRESHNESS * freshness
        val zero = factors.frequency == 0.0 && factors.position == 0.0 && factors.freshness == 0.0
        return ScoreResult(score = total, zeroScore = zero)
    }
}

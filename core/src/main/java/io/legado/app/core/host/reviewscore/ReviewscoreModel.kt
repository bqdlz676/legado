package io.legado.app.core.host.reviewscore

/**
 * 评分聚合模型（包 · reviewscore）。
 *
 * 解决什么：把一串星级（1–5 整数）聚合成均值（放大 10 倍的整数，避免浮点）与
 * 分布桶计数；宿主只做归约，面板消费快照。本件纯 JVM 纯数据，不读系统时钟，
 * nowMs 仅由入参透传留痕，可离线单测。
 *
 * 判据对齐：
 * - 均值 meanX10 = sum*10 / count，整数向下取整，空序列为 0（判据①）；
 * - 分布桶按 1–5 星级各计一桶，下标 star-1（判据②）；
 * - 星级越界（<1 或 >5）不计入聚合，记 invalid（判据③）；
 * - count / sum 与有效条目一一对应，不重不漏（判据④）；
 * - Reset 清空聚合但保留累计统计（判据⑤）；
 * - 宿主四态 Ready / Degraded / Empty / Failed（判据⑥）。
 */

/** 聚合处置标记：供观测打点与单测断言。 */
enum class ScoreMark {
    /** 常规接受并改了聚合。 */
    PLAIN,

    /** 星级越界被拒出聚合。 */
    INVALID,

    /** 整批中含越界条目。 */
    MIXED,

    /** 全量复位。 */
    RESET,
}

/**
 * 评分聚合快照（不可变，外部只读）。
 *
 * @property count 有效星级条数。
 * @property sum 有效星级之和。
 * @property meanX10 均值放大 10 倍的整数，向下取整；空序列为 0。
 * @property buckets 长度 5 的分布桶，buckets[star-1] 为该星级条数。
 */
data class ScoreAggregate(
    val count: Int,
    val sum: Int,
    val meanX10: Int,
    val buckets: List<Int>,
) {

    companion object {
        /** 星级桶数（1–5）。 */
        const val BUCKET_COUNT: Int = 5

        /** 空聚合：零计数、零和、零均值、五桶全零。 */
        val Empty: ScoreAggregate = ScoreAggregate(
            count = 0,
            sum = 0,
            meanX10 = 0,
            buckets = List(BUCKET_COUNT) { 0 },
        )
    }
}

/** 评分聚合事件封闭集合：迁移规则收口在 [ReviewscoreHost]。 */
sealed interface ReviewscoreEvent {

    /** 追加一条星级；nowMs 仅留痕，不参与取钟。 */
    data class AddStar(val star: Int, val nowMs: Long) : ReviewscoreEvent

    /** 整批追加星级；逐条校验，越界条目出聚合。 */
    data class AddAll(val stars: List<Int>, val nowMs: Long) : ReviewscoreEvent

    /** 全量复位：清空聚合；累计统计不清零。 */
    data object Reset : ReviewscoreEvent
}

/**
 * 宿主显式状态。
 * [Ready] 聚合正常；[Degraded] 出现过越界条目；[Empty] 尚无有效星级；[Failed] 保留供后续扩展。
 */
enum class ReviewscoreStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}

package io.legado.app.core.stats.hourband.pattern

import io.legado.app.core.stats.hourband.dist.HourHistogram

/**
 * 一次小时分布统计的留痕：参与条数、界外丢弃数、是否全零。
 *
 * 为什么留痕与分布分开：展示层只看六档读法，排障与口径校验要回看「进来多少条、丢了多少、
 * 是否空表」；留痕件不参与摊格，只从直方图结论侧取数。
 *
 * @property totalEntries 实际摊入格内的记录条数
 * @property discarded 落在界外被丢弃的记录条数
 * @property allZero true = 全天累计读数为 0（含空输入）
 */
data class HourTrace(
    val totalEntries: Int,
    val discarded: Int,
    val allZero: Boolean,
) {

    companion object {

        /** 由直方图结论侧生成留痕；不重读原始记录。 */
        fun from(histogram: HourHistogram): HourTrace =
            HourTrace(
                totalEntries = histogram.totalEntries,
                discarded = histogram.discarded,
                allZero = histogram.totalSeconds == 0L,
            )
    }
}

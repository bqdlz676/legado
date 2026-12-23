package io.legado.app.core.stats.heat.streak

import io.legado.app.core.stats.heat.day.DayKey

/**
 * 连续阅读统计回执（不可变纯数据）。
 *
 * @property current 当前连续天数：截至锚点日（或前一天）往回不间断的有读天数；断链为 0
 * @property longest 扫描区间内出现过的最长连续天数
 * @property until 区间内最新一个有读日；空集为 null（显式无截至日，不就近取锚点日）
 */
data class Streak(
    val current: Int,
    val longest: Int,
    val until: DayKey?,
) {

    init {
        require(current >= 0 && longest >= 0) { "连续天数不能为负：current=$current longest=$longest" }
    }

    companion object {

        /** 空集兜底回执：三值归零，截至日为 null，不除零、不抛错。 */
        val EMPTY: Streak = Streak(0, 0, null)
    }
}

package io.legado.app.core.stats.heat.grid

/**
 * 强度分档纯裁决件：0 = 无读 / 补零，1..4 为四档正值强度。
 *
 * 四条阈值边界均含等号（左开右闭）：秒数 `(th[i-1], th[i]]` 落第 i 档；超过末档封顶 4。
 * 负数按 0 入档，不进脏数据；阈值口径为当日阅读秒数，与既有热力分箱件的日读数单位一致。
 *
 * 为什么固定四档而不是按区间最大值相对分箱：本层服务日历热力的固定色阶槽位，跨区间可比；
 * 相对最大值分箱归既有 `ReadingHeatmapBinner`，两件口径并存、互不替代。
 *
 * @property thresholds 四条升序阈值（秒），默认 5 / 15 / 30 / 60 分钟
 */
class HeatLevel(
    val thresholds: LongArray,
) {

    init {
        require(thresholds.size == 4) { "阈值须为四条，实际 ${thresholds.size}" }
        for (i in 1 until thresholds.size) {
            require(thresholds[i] >= thresholds[i - 1]) { "阈值须升序，第 $i 条小于前一条" }
        }
    }

    /**
     * 按当日秒数裁决档位 0..4。
     * 边界口径：`seconds == thresholds[i]` 落入第 i+1 档（等号归上一档）；负值归零。
     */
    fun levelFor(seconds: Long): Int {
        val v = if (seconds < 0) 0L else seconds
        if (v <= 0L) return 0
        if (v <= thresholds[0]) return 1
        if (v <= thresholds[1]) return 2
        if (v <= thresholds[2]) return 3
        return 4
    }

    companion object {

        /** 档位总数：0 加四档正值。 */
        const val LEVEL_COUNT: Int = 5

        /** 默认阈值：5 / 15 / 30 / 60 分钟（秒）。 */
        val DEFAULT: HeatLevel = HeatLevel(longArrayOf(300L, 900L, 1800L, 3600L))
    }
}

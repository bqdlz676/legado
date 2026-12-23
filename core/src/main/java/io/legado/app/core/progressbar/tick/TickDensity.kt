package io.legado.app.core.progressbar.tick

/**
 * 刻度密度口径策略（不可变纯数据）。
 *
 * 为什么独立成件：最小间距、上限条数、章界是否强制保留都是可配置规则，集中一处定义，
 * 避免裁剪分支里散落魔法数；同一策略对象贯穿去重、密度自适应全流程，口径一致可复核。
 *
 * @param minGap 刻度间最小归一化间距；两刻度位置差的绝对值小于此值判重合去重。
 * 浮点容差说明：归一化坐标经除法与累加会有末位抖动，用固定小阈值 [minGap] 比较而非
 * 精确相等，避免同一点被拆成两条几乎重合的刻度；阈值取 1e-4f，远小于肉眼可辨间距。
 * @param maxTicks 密度自适应上限条数；输出刻度（含强制刻度）不超过此值。
 * @param forceChapterBoundaries 章界强制开关：true 时 [TickMark.forced] 刻度在稀疏化中
 * 一律保留；false 时强制标记也参与稀疏化（仅保留去重与位置口径）。
 */
data class TickDensity(
    val minGap: Float,
    val maxTicks: Int,
    val forceChapterBoundaries: Boolean,
) {
    companion object {
        /** 缺省最小间距：浮点容差阈值，见 [TickDensity.minGap] 说明。 */
        const val DEFAULT_MIN_GAP: Float = 1e-4f

        /** 缺省密度上限：竖条 / 横条常见可容纳刻度数，超出再由上层换字号。 */
        const val DEFAULT_MAX_TICKS: Int = 24

        /** 缺省章界强制：章节边界刻度必须可见，否则翻到章首无参照。 */
        const val DEFAULT_FORCE_BOUNDARIES: Boolean = true

        /** 缺省策略工厂：调用方无需逐个填默认值。 */
        fun defaultDensity(): TickDensity =
            TickDensity(
                minGap = DEFAULT_MIN_GAP,
                maxTicks = DEFAULT_MAX_TICKS,
                forceChapterBoundaries = DEFAULT_FORCE_BOUNDARIES,
            )
    }
}

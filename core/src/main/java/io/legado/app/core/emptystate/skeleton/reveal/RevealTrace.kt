package io.legado.app.core.emptystate.skeleton.reveal

/**
 * 一次骨架展示的留痕：骨架段时长、全程时长、是否触顶超时切换。
 *
 * 为什么留痕与统计分开：轨迹是单次事实记录（纯数据），聚合平均与超时计数在 [RevealStats]；
 * 上层按次采集轨迹喂给统计层，不把累加状态写进轨迹件。时长为毫秒、负数钳 0，不抛异常。
 *
 * @param skeletonMs 骨架从挂上到交接的时长（毫秒）。
 * @param totalMs 本次展示全程时长（毫秒），含骨架段与交接后段落。
 * @param timedOut 是否由 [RevealGuard] 触顶强制切走；false 表示正常交接。
 */
data class RevealTrace(
    val skeletonMs: Long,
    val totalMs: Long,
    val timedOut: Boolean,
) {

    companion object {

        /** 记录一次展示；负时长钳 0，布尔原样落痕。 */
        fun record(
            skeletonMs: Long,
            totalMs: Long,
            timedOut: Boolean,
        ): RevealTrace = RevealTrace(
            skeletonMs = skeletonMs.coerceAtLeast(0L),
            totalMs = totalMs.coerceAtLeast(0L),
            timedOut = timedOut,
        )
    }
}

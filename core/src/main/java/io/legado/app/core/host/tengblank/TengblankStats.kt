package io.legado.app.core.host.tengblank

/**
 * 空态统计快照：六种情形各计多少次，字段不可变。
 * 为什么按情形计数：渲染层需要知道空态触发的是哪一支，才能对应切换空白纸面、点状墨滴或饱和色板。
 */
data class BlankStats(
    val total: Int,
    val emptyCount: Int,
    val singleCount: Int,
    val zeroRadiusCount: Int,
    val allNanCount: Int,
    val saturatedCount: Int,
    val faintCount: Int
) {

    companion object {

        /** 空快照：各情形计数为 0，下游无需判 null。 */
        fun empty(): BlankStats {
            return BlankStats(0, 0, 0, 0, 0, 0, 0)
        }

        /** 从批量兜底结果汇总，逐条按 kind 累加，不修改原结果对象。 */
        fun from(fallbacks: List<BlankFallback>): BlankStats {
            var empty = 0
            var single = 0
            var zeroRadius = 0
            var allNan = 0
            var saturated = 0
            var faint = 0

            for (fallback in fallbacks) {
                when (fallback.kind) {
                    BlankKind.EMPTY -> empty++
                    BlankKind.SINGLE -> single++
                    BlankKind.ZERO_RADIUS -> zeroRadius++
                    BlankKind.ALL_NAN -> allNan++
                    BlankKind.SATURATED -> saturated++
                    BlankKind.FAINT -> faint++
                }
            }

            return BlankStats(
                total = fallbacks.size,
                emptyCount = empty,
                singleCount = single,
                zeroRadiusCount = zeroRadius,
                allNanCount = allNan,
                saturatedCount = saturated,
                faintCount = faint
            )
        }
    }
}

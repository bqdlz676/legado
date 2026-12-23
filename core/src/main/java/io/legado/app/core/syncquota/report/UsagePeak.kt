package io.legado.app.core.syncquota.report

/**
 * 峰值保留台账（不可变）：逐类型保留历史最大用量；只升不降。
 * 为什么单独成件：快照是时点值，峰值是历史极值，口径不同，混在快照里会随回退被抹掉。
 */
class UsagePeak private constructor(
    private val peaks: Map<String, Int>,
) {
    /** 某类型历史峰值；无记录为 0。 */
    fun peakOf(kind: String): Int = peaks[kind] ?: 0

    /** 纳入一张快照：逐类型与现有峰值取大，返回新台账。 */
    fun record(snapshot: UsageSnapshot): UsagePeak {
        val next = peaks.toMutableMap()
        snapshot.byKind.forEach { (kind, count) ->
            val current = next[kind] ?: 0
            if (count > current) next[kind] = count
        }
        return UsagePeak(next)
    }

    /** 峰值合计；仅用于概览，逐类型口径以 [peakOf] 为准。 */
    fun totalPeak(): Int = peaks.values.sum()

    companion object {
        /** 空峰值台账。 */
        fun empty(): UsagePeak = UsagePeak(emptyMap())
    }
}

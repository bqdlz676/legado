package io.legado.app.core.sky.anomaly.mansion

/**
 * 二十八宿定位统计画像（批号 W617 · 纯 JVM；不可变快照 + 私有累加器）。
 *
 * 画像只累计分流计数，不持有单次回执；快照 [MansionProfile] 为只读不可变数据。
 */
data class MansionProfile(
    val resolved: Long,
    val invalid: Long,
    val empty: Long,
    val total: Long,
    val perQuadrant: Map<String, Long>,
) {
    companion object {
        /** 空基线：全零，供首轮对账与未接流量场景兜底。 */
        val Empty: MansionProfile = MansionProfile(0L, 0L, 0L, 0L, emptyMap())

        /**
         * 快照组装：总轮次 = 解得 + 非法 + 空表；分组计数由调用方按回执归约传入。
         */
        fun snapshot(
            resolved: Long,
            invalid: Long,
            empty: Long,
            perQuadrant: Map<String, Long>,
        ): MansionProfile {
            val safeResolved = resolved.coerceAtLeast(0L)
            val safeInvalid = invalid.coerceAtLeast(0L)
            val safeEmpty = empty.coerceAtLeast(0L)
            return MansionProfile(
                resolved = safeResolved,
                invalid = safeInvalid,
                empty = safeEmpty,
                total = safeResolved + safeInvalid + safeEmpty,
                perQuadrant = perQuadrant,
            )
        }
    }
}

/** 逐轮回放定位回执的私有累加器；线程安全不在本层承诺（纯计算件，调用方单线程使用）。 */
class MansionProfileRecorder {

    private var resolved: Long = 0L
    private var invalid: Long = 0L
    private var empty: Long = 0L
    private val perQuadrant: LinkedHashMap<String, Long> = LinkedHashMap()

    /** 回放一条定位回执；未识别分支不计入任何桶，保证计数闭环可对账。 */
    fun record(outcome: MansionOutcome) {
        when (outcome) {
            is MansionOutcome.Resolved -> {
                resolved += 1L
                perQuadrant[outcome.quadrantLabel] = perQuadrant.getOrDefault(outcome.quadrantLabel, 0L) + 1L
            }
            is MansionOutcome.InvalidInput -> invalid += 1L
            is MansionOutcome.EmptyTable -> empty += 1L
        }
    }

    /** 出只读快照；累加器本身不外露。 */
    fun snapshot(): MansionProfile =
        MansionProfile.snapshot(resolved, invalid, empty, perQuadrant.toMap())
}

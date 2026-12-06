package io.legado.app.core.sky.anomaly.season

/**
 * 节气 / 季节判定统计画像（批号 W617 · 纯 JVM；不可变快照 + 私有累加器）。
 *
 * 画像只累计分流计数与季节桶，不持有单次回执；快照 [SeasonProfile] 只读不可变。
 */
data class SeasonProfile(
    val resolved: Long,
    val invalidEpoch: Long,
    val invalidLongitude: Long,
    val total: Long,
    val perSeason: Map<String, Long>,
) {
    companion object {
        /** 空基线：全零，供首轮对账与未接流量场景兜底。 */
        val Empty: SeasonProfile = SeasonProfile(0L, 0L, 0L, 0L, emptyMap())

        /** 快照组装：总轮次 = 解得 + 纪元非法 + 黄经非法；季节桶由调用方归约传入。 */
        fun snapshot(
            resolved: Long,
            invalidEpoch: Long,
            invalidLongitude: Long,
            perSeason: Map<String, Long>,
        ): SeasonProfile {
            val r = resolved.coerceAtLeast(0L)
            val e = invalidEpoch.coerceAtLeast(0L)
            val l = invalidLongitude.coerceAtLeast(0L)
            return SeasonProfile(
                resolved = r,
                invalidEpoch = e,
                invalidLongitude = l,
                total = r + e + l,
                perSeason = perSeason,
            )
        }
    }
}

/** 逐轮回放节气回执的私有累加器；调用方单线程使用，本层不承诺线程安全。 */
class SeasonProfileRecorder {

    private var resolved: Long = 0L
    private var invalidEpoch: Long = 0L
    private var invalidLongitude: Long = 0L
    private val perSeason: LinkedHashMap<String, Long> = LinkedHashMap()

    /** 回放一条判定回执；未识别分支不计桶，保证计数闭环可对账。 */
    fun record(outcome: SeasonOutcome) {
        when (outcome) {
            is SeasonOutcome.Resolved -> {
                resolved += 1L
                perSeason[outcome.seasonLabel] = perSeason.getOrDefault(outcome.seasonLabel, 0L) + 1L
            }
            is SeasonOutcome.InvalidEpoch -> invalidEpoch += 1L
            is SeasonOutcome.InvalidLongitude -> invalidLongitude += 1L
        }
    }

    /** 出只读快照；累加器本身不外露。 */
    fun snapshot(): SeasonProfile =
        SeasonProfile.snapshot(resolved, invalidEpoch, invalidLongitude, perSeason.toMap())
}

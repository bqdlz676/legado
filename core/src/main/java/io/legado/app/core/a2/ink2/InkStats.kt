package io.legado.app.core.a2.ink2

/**
 * 上墨画像只读快照。
 *
 * 为什么用不可变快照：计数在归档与干湿分析链路里持续累加，直接暴露可变字段会让
 * 上层读到半更新状态；取快照时刻冻结一帧，对账基于同一帧数字。
 *
 * @param inkCount 归档上墨次数
 * @param jiao 焦档次数
 * @param nong 浓档次数
 * @param zhong 重档次数
 * @param dan 淡档次数
 * @param qing 清档次数
 * @param ambiguous 临界抖动带归档次数
 * @param clamped 含水率越界钳制次数
 * @param dry 干笔支路次数
 * @param invalid 明度非法归档次数
 * @param averageSpreadRadius 平均扩散半径；无干湿记录为 0，不除零
 */
data class InkStats(
    val inkCount: Long,
    val jiao: Long,
    val nong: Long,
    val zhong: Long,
    val dan: Long,
    val qing: Long,
    val ambiguous: Long,
    val clamped: Long,
    val dry: Long,
    val invalid: Long,
    val averageSpreadRadius: Double,
) {

    companion object {
        /** 空基线：全部归零，避免下游对 null 快照拆字段。 */
        val Empty: InkStats = InkStats(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0.0)
    }
}

/**
 * 可变累加器：归档结果与干湿结果就地上报，取 [snapshot] 冻结一帧。
 * 本层只计数与求均值，分档归 [Tier]、干湿归 [Wet]。
 */
class InkStatsRecorder {

    private var inkCount = 0L
    private val tierCounts = LongArray(InkTier.values().size)
    private var ambiguous = 0L
    private var clamped = 0L
    private var dry = 0L
    private var invalid = 0L
    private var radiusSum = 0.0
    private var wetCount = 0L

    /** 上报一次归档：累计上墨次数、档位次数与临界/非法标记。临界抖动条目不进档位桶，单计 ambiguous 标记。 */
    fun record(tier: TierResult) {
        inkCount++
        if (!tier.ambiguous) tierCounts[tier.tier.ordinal]++
        if (tier.ambiguous) ambiguous++
        if (tier.invalid) invalid++
    }

    /** 上报一次干湿分析：累计钳制与干笔标记，并把扩散半径纳入均值。 */
    fun record(wet: WetResult) {
        if (wet.clamped) clamped++
        if (wet.dry) dry++
        radiusSum += wet.spreadRadius
        wetCount++
    }

    /** 取当前计数只读快照；平均半径按干湿记录次数摊，无记录返 0 不除零。 */
    fun snapshot(): InkStats {
        val avg = if (wetCount == 0L) 0.0 else radiusSum / wetCount
        return InkStats(
            inkCount = inkCount,
            jiao = tierCounts[0],
            nong = tierCounts[1],
            zhong = tierCounts[2],
            dan = tierCounts[3],
            qing = tierCounts[4],
            ambiguous = ambiguous,
            clamped = clamped,
            dry = dry,
            invalid = invalid,
            averageSpreadRadius = avg,
        )
    }
}

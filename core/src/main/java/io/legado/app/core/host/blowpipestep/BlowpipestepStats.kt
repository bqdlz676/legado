package io.legado.app.core.host.blowpipestep

/**
 * 吹制分阶包的只读累计计数。
 * 五阶计数与四档计数分桶归集，便于观测工序温度分布；
 * 统计件独立于状态机，接线观测只快照不取内部字段。
 */
class BlowpipestepStats {

    /** 进入 Host 的总调用次数；含被拒入参路径。 */
    var eventTotal: Int = 0
        private set

    /** 判定成功、返回 OK 结果的次数。 */
    var validCount: Int = 0
        private set

    /** 被错误码拒入的次数；与 validCount 之和恒等于 eventTotal。 */
    var rejectedCount: Int = 0
        private set

    /** NaN / Infinite 被拦截的次数；浮点第一道闸。 */
    var nanGuardCount: Int = 0
        private set

    /** 恰好落在主边界值上、归入高阶的次数；用于核对边界归属口径。 */
    var boundaryHitCount: Int = 0
        private set

    /** 相邻两次落阶发生阶位跳转的次数；用于巡检温度曲线是否来回跳阶。 */
    var transitionCount: Int = 0
        private set

    /** 主阶工艺要点被取出的次数；观测注记接口是否被接线侧消费。 */
    var advisoryServedCount: Int = 0
        private set

    /** 退火档提示被取出的次数；与主阶提示分桶观测。 */
    var bandAdvisoryCount: Int = 0
        private set

    /** 五阶分桶计数，下标与 StepStage.index 对齐。 */
    private val stageBuckets: IntArray = IntArray(StepStage.values().size)

    /** 退火四档分桶计数，下标与 AnnealBand.index 对齐。 */
    private val bandBuckets: IntArray = IntArray(AnnealBand.values().size)

    fun recordEvent() {
        eventTotal += 1
    }

    fun recordValid(stage: StepStage, band: AnnealBand, boundaryHit: Boolean) {
        validCount += 1
        stageBuckets[stage.index] += 1
        bandBuckets[band.index] += 1
        if (boundaryHit) boundaryHitCount += 1
    }

    fun recordRejected(nonFinite: Boolean) {
        rejectedCount += 1
        if (nonFinite) nanGuardCount += 1
    }

    /** 取某阶累计次数；越界下标回落 0，防止快照侧数组外溢。 */
    fun stageCount(stage: StepStage): Int = stageBuckets[stage.index]

    /** 取某退火档累计次数；越界下标回落 0。 */
    fun bandCount(band: AnnealBand): Int = bandBuckets[band.index]

    /** 登记一次阶间跳转；由批量序列复核时调用。 */
    fun recordTransition() {
        transitionCount += 1
    }

    /** 登记一次主阶提示取出；advisory 接口每次调用计一笔。 */
    fun recordAdvisory() {
        advisoryServedCount += 1
    }

    /** 登记一次退火档提示取出；与主阶提示分桶。 */
    fun recordBandAdvisory() {
        bandAdvisoryCount += 1
    }

    /** 快照成只读 Map；键名固定，接线侧按键取数。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "validCount" to validCount,
        "rejectedCount" to rejectedCount,
        "nanGuardCount" to nanGuardCount,
        "boundaryHitCount" to boundaryHitCount,
        "transitionCount" to transitionCount,
        "advisoryServedCount" to advisoryServedCount,
        "bandAdvisoryCount" to bandAdvisoryCount,
        "stageBatch" to stageBuckets[StepStage.BATCH.index],
        "stageMelt" to stageBuckets[StepStage.MELT.index],
        "stageGather" to stageBuckets[StepStage.GATHER.index],
        "stageBlow" to stageBuckets[StepStage.BLOW.index],
        "stageAnneal" to stageBuckets[StepStage.ANNEAL.index],
        "bandSoak" to bandBuckets[AnnealBand.SOAK.index],
        "bandCool1" to bandBuckets[AnnealBand.SLOW_COOL_1.index],
        "bandCool2" to bandBuckets[AnnealBand.SLOW_COOL_2.index],
        "bandReady" to bandBuckets[AnnealBand.READY.index]
    )

    companion object {
        /** 空统计件；供测试与未接线路径使用，全部归零。 */
        val Empty: BlowpipestepStats
            get() = BlowpipestepStats()
    }
}

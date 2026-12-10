package io.legado.app.core.host.bucketstep

/**
 * 落阶统计件：按五阶分栏累计命中次数，另记丰足度栏、水深累计与失败次数。
 * data class 不手写 equals/hashCode；Empty 为零档起点。
 */
data class BucketstepStats(
    /** 累计判定请求数 */
    val judged: Int = 0,

    /** 涸阶命中数 */
    val dry: Int = 0,

    /** 浅阶命中数 */
    val shallow: Int = 0,

    /** 中阶命中数 */
    val middle: Int = 0,

    /** 深阶命中数 */
    val deep: Int = 0,

    /** 涌阶命中数 */
    val surge: Int = 0,

    /** 校验失败次数 */
    val failed: Int = 0,

    /** 枯竭档次数（与涸阶对应，独立一栏供丰度口径汇总） */
    val depleted: Int = 0,

    /** 满溢档次数（与涌阶对应） */
    val full: Int = 0,

    /** 累计现存水深（米），各次成功判定落账 */
    val totalWaterDepthM: Double = 0.0,

    /** 最近一次落阶编号（涸 0 至涌 4），失败时保持上一次有效值 */
    val lastTierIndex: Int = -1
) {

    /** 快照：回显当前累计 */
    fun snapshot(): BucketstepStats = this

    /**
     * 按一次落阶状态追加累计。
     * 为什么按阶分栏：可直接看出水位分布偏向哪一阶，不必回看逐条结果。
     */
    fun record(state: BucketstepState): BucketstepStats {
        return when (state) {
            is BucketstepState.Ready -> recordReady(state)
            is BucketstepState.Failed -> copy(judged = judged + 1, failed = failed + 1)
            BucketstepState.Empty -> copy(judged = judged + 1)
            BucketstepState.Degraded -> copy(judged = judged + 1)
        }
    }

    /**
     * 成功态分档落账：阶位、丰足度、水深与阶序编号分别累计。
     */
    private fun recordReady(state: BucketstepState.Ready): BucketstepStats {
        val result = state.result
        val tierDelta = when (result.tier) {
            BucketstepTier.Dry -> copy(judged = judged + 1, dry = dry + 1)
            BucketstepTier.Shallow -> copy(judged = judged + 1, shallow = shallow + 1)
            BucketstepTier.Middle -> copy(judged = judged + 1, middle = middle + 1)
            BucketstepTier.Deep -> copy(judged = judged + 1, deep = deep + 1)
            BucketstepTier.Surge -> copy(judged = judged + 1, surge = surge + 1)
        }
        val availabilityDelta = when (result.availability) {
            BucketstepAvailability.Depleted -> tierDelta.copy(depleted = depleted + 1)
            BucketstepAvailability.Full -> tierDelta.copy(full = full + 1)
            else -> tierDelta
        }
        return availabilityDelta.copy(
            totalWaterDepthM = totalWaterDepthM + result.waterDepthM,
            lastTierIndex = result.tierIndex
        )
    }

    companion object {
        /** 零档起点 */
        val Empty = BucketstepStats()
    }
}

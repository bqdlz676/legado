package io.legado.app.core.host.canalform

/**
 * 断面批次累计台账：只读计数，不参与判定。
 *
 * 为什么单独成类：判定状态与批次台账分离，复位判定不清台账，
 * 壳层回看历史趋势时不会被一次重置冲掉；台账自身用不可变副本累加。
 * 失败按归因码分列计数，便于定位是哪一维入参在拖高失败率。
 */
data class CanalformStats(
    val eventTotal: Int,
    val readyCount: Int,
    val failedCount: Int,
    val nanCount: Int,
    val outOfRangeCount: Int,
    val dischargeSum: Double,
    val dischargeMax: Double,
    val areaSum: Double,
    val areaMax: Double,
    val velocityMax: Double,
    val failWidth: Int,
    val failSide: Int,
    val failSlope: Int,
    val failDepth: Int,
    val failRough: Int,
    val failDegenerate: Int,
) {
    companion object {
        /** 空台账哨兵；首事件前一切计数为零、累加量为零。 */
        val Empty = CanalformStats(
            0, 0, 0, 0, 0, 0.0, 0.0, 0.0, 0.0, 0.0,
            0, 0, 0, 0, 0, 0,
        )
    }

    /** 成功断面均值流量；无成功记录时回 0.0，避免壳层除零。 */
    val meanDischarge: Double
        get() = if (readyCount == 0) 0.0 else dischargeSum / readyCount

    /** 失败占比；无事件时回 0.0，供壳层画质量条。 */
    val failureRate: Double
        get() = if (eventTotal == 0) 0.0 else failedCount.toDouble() / eventTotal

    /** 失败归因码是否都已被分列覆盖；供自检发现新增归因码漏挂计数。 */
    val failureBucketsCovered: Boolean
        get() = failWidth + failSide + failSlope + failDepth + failRough + failDegenerate == failedCount

    /** 记一次成功断面：累加流量与面积，刷新流量/面积/流速峰值。 */
    fun recordReady(area: Double, discharge: Double, velocity: Double): CanalformStats = copy(
        eventTotal = eventTotal + 1,
        readyCount = readyCount + 1,
        dischargeSum = dischargeSum + discharge,
        dischargeMax = if (discharge > dischargeMax) discharge else dischargeMax,
        areaSum = areaSum + area,
        areaMax = if (area > areaMax) area else areaMax,
        velocityMax = if (velocity > velocityMax) velocity else velocityMax,
    )

    /** 记一次失败：按归因码归入对应桶，NaN 另计一类，便于区分换算误差与越界填写。 */
    fun recordFailed(reason: CanalFormReason): CanalformStats {
        val isNan = reason.name.endsWith("NAN")
        val bucket = when (reason) {
            CanalFormReason.WIDTH_NAN, CanalFormReason.WIDTH_NEG -> copy(failWidth = failWidth + 1)
            CanalFormReason.SIDE_NAN, CanalFormReason.SIDE_NEG -> copy(failSide = failSide + 1)
            CanalFormReason.SLOPE_NAN, CanalFormReason.SLOPE_NON_POSITIVE -> copy(failSlope = failSlope + 1)
            CanalFormReason.DEPTH_NAN, CanalFormReason.DEPTH_NEG -> copy(failDepth = failDepth + 1)
            CanalFormReason.ROUGH_NAN, CanalFormReason.ROUGH_NON_POSITIVE -> copy(failRough = failRough + 1)
            CanalFormReason.DEGENERATE -> copy(failDegenerate = failDegenerate + 1)
            CanalFormReason.READY -> this
        }
        return bucket.copy(
            eventTotal = eventTotal + 1,
            failedCount = failedCount + 1,
            nanCount = nanCount + if (isNan) 1 else 0,
            outOfRangeCount = outOfRangeCount + if (isNan) 0 else 1,
        )
    }
}

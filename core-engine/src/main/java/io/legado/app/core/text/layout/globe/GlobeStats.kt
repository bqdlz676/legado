package io.legado.app.core.text.layout.globe

/**
 * 球面一趟运算的统计口径快照（只读；后续累加不改快照）。
 *
 * @property pointCount 喂入的球面点总数。
 * @property invalid 非有效入参次数。
 * @property clamped 纬度越界钳边界 / 段数超上限钳顶次数。
 * @property normalized 经度归一次数。
 * @property samePoint 两点重合次数。
 * @property antipodal 对径点次数。
 * @property back 背面不可见裁决次数。
 * @property edgeFade 擦边淡出裁决次数。
 * @property front 可见裁决次数。
 * @property splitAtDateLine 跨日期变更线拆分次数。
 * @property assumed 段数回落下限次数。
 * @property averageDistanceKm 已记录大圆距离的平均距离（km）；无记录记 0。
 * @property maxDistanceKm 已记录大圆距离的最大值（km）；无记录记 0。
 * @property averageSegments 已记录折线的平均插值段数；无记录记 0。
 */
data class GlobeStatsSnapshot(
    val pointCount: Int,
    val invalid: Int,
    val clamped: Int,
    val normalized: Int,
    val samePoint: Int,
    val antipodal: Int,
    val back: Int,
    val edgeFade: Int,
    val front: Int,
    val splitAtDateLine: Int,
    val assumed: Int,
    val averageDistanceKm: Double,
    val maxDistanceKm: Double,
    val averageSegments: Double,
) {
    companion object {
        /** 空输入归零快照；口径与 [GlobeStats.snapshot] 空仓一致。 */
        val EMPTY: GlobeStatsSnapshot = GlobeStatsSnapshot(
            pointCount = 0,
            invalid = 0,
            clamped = 0,
            normalized = 0,
            samePoint = 0,
            antipodal = 0,
            back = 0,
            edgeFade = 0,
            front = 0,
            splitAtDateLine = 0,
            assumed = 0,
            averageDistanceKm = 0.0,
            maxDistanceKm = 0.0,
            averageSegments = 0.0,
        )
    }
}

/**
 * 计数器：逐次喂入球面点 / 大圆结论 / 剔除裁决 / 折线结果，出与输入逐项对账的快照。
 *
 * 〔口径〕计数器自身不持有检索句柄；快照与内部计数脱钩，后续累加不改快照。
 */
class GlobeStats {

    private var pointCount: Int = 0
    private var invalid: Int = 0
    private var clamped: Int = 0
    private var normalized: Int = 0
    private var samePoint: Int = 0
    private var antipodal: Int = 0
    private var back: Int = 0
    private var edgeFade: Int = 0
    private var front: Int = 0
    private var splitAtDateLine: Int = 0
    private var assumed: Int = 0

    private var distanceSum: Double = 0.0
    private var distanceCount: Int = 0
    private var maxDistance: Double = 0.0

    private var segmentSum: Int = 0
    private var pathCount: Int = 0

    /** 记录一个构造出的球面点及其口径标记。 */
    fun recordSphere(point: SpherePoint) {
        pointCount += 1
        countPointFlags(point.flags)
    }

    /** 记录一次大圆运算结论；距离纳入平均与最大值统计。 */
    fun recordCircle(result: GreatCircleResult) {
        countCircleFlags(result.flags)
        if (GlobeFlag.INVALID in result.flags) return
        distanceSum += result.distanceKm
        distanceCount += 1
        if (result.distanceKm > maxDistance) maxDistance = result.distanceKm
    }

    /** 记录一次背面剔除裁决。 */
    fun recordCull(verdict: GlobeFlag) {
        when (verdict) {
            GlobeFlag.BACK -> back += 1
            GlobeFlag.EDGE_FADE -> edgeFade += 1
            GlobeFlag.FRONT -> front += 1
            GlobeFlag.INVALID -> invalid += 1
            else -> Unit
        }
    }

    /** 记录一条折线；段数纳入平均段数统计。 */
    fun recordPath(result: PathResult) {
        countPathFlags(result.flags)
        if (GlobeFlag.INVALID in result.flags) return
        segmentSum += result.effectiveSegments
        pathCount += 1
    }

    private fun countPointFlags(flags: Set<GlobeFlag>) {
        if (GlobeFlag.INVALID in flags) invalid += 1
        if (GlobeFlag.CLAMPED in flags) clamped += 1
        if (GlobeFlag.NORMALIZED in flags) normalized += 1
    }

    private fun countCircleFlags(flags: Set<GlobeFlag>) {
        if (GlobeFlag.SAME_POINT in flags) samePoint += 1
        if (GlobeFlag.ANTIPODAL in flags) antipodal += 1
        if (GlobeFlag.INVALID in flags) invalid += 1
    }

    private fun countPathFlags(flags: Set<GlobeFlag>) {
        if (GlobeFlag.SPLIT_AT_DATE_LINE in flags) splitAtDateLine += 1
        if (GlobeFlag.ASSUMED in flags) assumed += 1
        if (GlobeFlag.CLAMPED in flags) clamped += 1
        if (GlobeFlag.INVALID in flags) invalid += 1
    }

    /** 取当前统计快照；返回值与内部计数脱钩。 */
    fun snapshot(): GlobeStatsSnapshot {
        val averageDistance = if (distanceCount > 0) distanceSum / distanceCount else 0.0
        val averageSegments = if (pathCount > 0) segmentSum.toDouble() / pathCount else 0.0
        return GlobeStatsSnapshot(
            pointCount = pointCount,
            invalid = invalid,
            clamped = clamped,
            normalized = normalized,
            samePoint = samePoint,
            antipodal = antipodal,
            back = back,
            edgeFade = edgeFade,
            front = front,
            splitAtDateLine = splitAtDateLine,
            assumed = assumed,
            averageDistanceKm = averageDistance,
            maxDistanceKm = maxDistance,
            averageSegments = averageSegments,
        )
    }
}

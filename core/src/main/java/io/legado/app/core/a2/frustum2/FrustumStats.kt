package io.legado.app.core.a2.frustum2

/**
 * 视锥剔除画像只读快照。
 *
 * @param cullCount 剔除判定上报总次数
 * @param outsideCount 完全在外被剔除次数
 * @param insideCount 完全在内保留次数
 * @param intersectCount 跨越边界保留次数
 * @param renormalizedCount 平面法向被重新单位化次数
 * @param invalidCount 平面或球判 invalid 次数
 * @param rejectRatio 剔除率＝outside / 判定总数；无记录为 0，不除零
 */
data class FrustumStats(
    val cullCount: Long,
    val outsideCount: Long,
    val insideCount: Long,
    val intersectCount: Long,
    val renormalizedCount: Long,
    val invalidCount: Long,
    val rejectRatio: Double,
) {
    companion object {
        /** 空基线：计数归零、剔除率 0。 */
        val Empty: FrustumStats = FrustumStats(0, 0, 0, 0, 0, 0, 0.0)
    }
}

/**
 * 视锥剔除累加器：判定结果与平面构造结果同条到达，就地递增后取快照冻结一帧。
 *
 * 为什么剔除率按判定总数摊而不是按保留数：剔除率要回答「送进视锥的几何里有多少
 * 被挡在外面」，分母是全部候选；按保留数摊会让相交越多的场景比率越失真。
 */
class FrustumStatsRecorder {

    private var cullCount = 0L
    private var outsideCount = 0L
    private var insideCount = 0L
    private var intersectCount = 0L
    private var renormalizedCount = 0L
    private var invalidCount = 0L

    /** 上报一条包围球判定结果。 */
    fun recordCull(result: CullResult) {
        cullCount++
        when (result.verdict) {
            Visibility.OUTSIDE -> outsideCount++
            Visibility.INSIDE -> insideCount++
            Visibility.INTERSECT -> intersectCount++
        }
        if (result.invalid) invalidCount++
    }

    /** 上报一条平面构造结果：累计法向重归一与平面 invalid。 */
    fun recordPlane(plane: Plane3) {
        if (plane.renormalized) renormalizedCount++
        if (plane.invalid) invalidCount++
    }

    /** 取当前计数只读快照；剔除率按判定总数摊，零记录返 0。 */
    fun snapshot(): FrustumStats {
        val ratio = if (cullCount == 0L) 0.0 else outsideCount.toDouble() / cullCount
        return FrustumStats(
            cullCount = cullCount,
            outsideCount = outsideCount,
            insideCount = insideCount,
            intersectCount = intersectCount,
            renormalizedCount = renormalizedCount,
            invalidCount = invalidCount,
            rejectRatio = ratio,
        )
    }
}

package io.legado.app.core.text.layout.loupe

/**
 * 放大镜一趟手势的统计快照：各裁决痕次数、平均往返误差、翻转与越界钳制合计。
 *
 * 〔口径〕统计只读各结果快照，不回写裁决；空输入给全零统计，不抛空指针。
 * 镜框外映射（null）计入 [outsideCount]，不参与平均往返误差。
 */
data class LensStats(
    val lensCount: Int,
    val invalidCount: Int,
    val clampedCount: Int,
    val recenteredCount: Int,
    val clampedEdgeCount: Int,
    val flipXCount: Int,
    val flipYCount: Int,
    val insideCount: Int,
    val exactCount: Int,
    val driftCount: Int,
    val outsideCount: Int,
    val avgRoundtripErrorPx: Float,
    val flipCount: Int,
) {

    companion object {

        /**
         * 汇总一批镜片规格、定位、翻转、映射结果。
         *
         * @param lenses 本趟镜片规格列表。
         * @param places 定位结果列表。
         * @param flips 翻转结果列表。
         * @param maps 映射结果列表；null 表示镜框外未命中。
         */
        fun summarize(
            lenses: List<Lens>,
            places: List<PlacedLens>,
            flips: List<FlippedLens>,
            maps: List<MappedPoint?>,
        ): LensStats {
            val invalid = lenses.count { it.status == LensSpecStatus.INVALID }
            val clamped = lenses.count { it.status == LensSpecStatus.CLAMPED }
            val recentered = places.count { it.status == PlaceStatus.RECENTERED }
            val clampedEdge = flips.count { it.clampedEdge }
            // 按主态记账：翻转档只数主态 FLIP_X / FLIP_Y；CLAMPED_EDGE 案上的辅助翻转轴旗
            // 不计入翻转轴向计数（与四态互斥留痕口径一致）。
            val flipX = flips.count { it.status == EdgeStatus.FLIP_X }
            val flipY = flips.count { it.status == EdgeStatus.FLIP_Y }
            val inside = flips.count { it.status == EdgeStatus.INSIDE }
            val outside = maps.count { it == null }
            val exact = maps.count { it?.status == MapStatus.EXACT }
            val drift = maps.count { it?.status == MapStatus.DRIFT }

            val tracked = maps.filterNotNull()
            val avgError = if (tracked.isEmpty()) {
                0f
            } else {
                (tracked.sumOf { it.errorPx.toDouble() } / tracked.size).toFloat()
            }

            return LensStats(
                lensCount = lenses.size,
                invalidCount = invalid,
                clampedCount = clamped,
                recenteredCount = recentered,
                clampedEdgeCount = clampedEdge,
                flipXCount = flipX,
                flipYCount = flipY,
                insideCount = inside,
                exactCount = exact,
                driftCount = drift,
                outsideCount = outside,
                avgRoundtripErrorPx = avgError,
                flipCount = flipX + flipY,
            )
        }
    }
}

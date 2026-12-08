package io.legado.app.core.host.rooftileform

/**
 * 屋面形制汇总（Stats 层）。
 *
 * 为什么单独一层：Host 面向单条屋面，Stats 面向一批屋面的下料与排程，
 * 把聚合口径固定在这里，界面与测试都只依赖同一套平均值与错误分布。
 */

/** 面积分档阈值（平方米）：小屋面、中屋面、大屋面三档，供下料分组。 */
object RooftileTier {
    const val SMALL_MAX: Double = 20.0
    const val MID_MAX: Double = 60.0

    /** 按面积归档；无效条（面积 0）归入小档，避免空键。 */
    fun tierOf(areaM2: Double): String = when {
        areaM2 < SMALL_MAX -> "小屋面"
        areaM2 < MID_MAX -> "中屋面"
        else -> "大屋面"
    }
}

/**
 * 一批屋面的覆瓦量汇总。
 * @param sampleCount 参与汇总的结果条数（含失败条）
 * @param validCount 错误码为 OK 的条数
 * @param totalAreaM2 有效条覆瓦面积之和（平方米）
 * @param totalTiles 有效条净瓦片总数之和（片）
 * @param totalRidges 有效条瓦垄数之和（道）
 * @param wasteTiles 有效条含损耗下料片数之和（片）
 * @param avgTilesPerRidge 有效条单垄瓦片数的算术平均（片）
 * @param avgAreaPerRoof 有效条单坡平均面积（平方米）
 * @param flatRoofCount 落入平坡口径的条数
 * @param tierBreakdown 面积分档条数
 * @param errBreakdown 各错误码出现次数，键为错误码、值为条数
 */
data class RooftileStats(
    val sampleCount: Int,
    val validCount: Int,
    val totalAreaM2: Double,
    val totalTiles: Long,
    val totalRidges: Int,
    val wasteTiles: Long,
    val avgTilesPerRidge: Double,
    val avgAreaPerRoof: Double,
    val flatRoofCount: Int,
    val tierBreakdown: Map<String, Int>,
    val errBreakdown: Map<RooftileErr, Int>
) {
    /** 失败条数 = 总条数 - 有效条数，供界面直接展示“待复核”数量。 */
    val invalidCount: Int
        get() = sampleCount - validCount

    /** 有效条面积占比；无有效条时返回 0，避免除零。 */
    fun validAreaRatio(overallArea: Double): Double {
        if (overallArea <= 0.0) return 0.0
        return totalAreaM2 / overallArea
    }

    /** 损耗片数占净用量比例；无净用量时为 0，供下料复核备损是否偏高。 */
    fun wasteRatio(): Double =
        if (totalTiles == 0L) 0.0 else wasteTiles.toDouble() / totalTiles

    /** 平坡条占有效条比例；无有效条时为 0。 */
    fun flatRatio(): Double =
        if (validCount == 0) 0.0 else flatRoofCount.toDouble() / validCount

    /** 某一面积档的条数占有效条比例；档名不存在时返回 0。 */
    fun tierRatio(tier: String): Double {
        if (validCount == 0) return 0.0
        return (tierBreakdown[tier] ?: 0).toDouble() / validCount
    }
}

/** 汇总计算器，纯函数式：同一批结果重复汇总得到同一对象。 */
class RooftileStatsHost {

    /**
     * 汇总多条屋面结果。
     *
     * 口径说明：失败条的数值项在 Host 里已归零，因此求和时直接累加不会
     * 把坏数据混进总量；错误分布单独按码计数，便于定位是哪一类入参最常出错。
     * 空列表返回全零的确定对象，不抛异常。
     */
    fun summarize(results: List<RooftileFormResult>): RooftileStats {
        if (results.isEmpty()) {
            return emptyStats()
        }

        var valid = 0
        var areaSum = 0.0
        var tileSum = 0L
        var ridgeSum = 0
        var wasteSum = 0L
        var perRidgeSum = 0
        var flatCount = 0
        val tierMap = HashMap<String, Int>()
        val breakdown = HashMap<RooftileErr, Int>()

        for (r in results) {
            // 错误码先计数；OK 条再进有效累加链，两条路径互不干扰。
            breakdown[r.err] = (breakdown[r.err] ?: 0) + 1
            if (r.isValid) {
                valid += 1
                areaSum += r.coverAreaM2
                tileSum += r.totalTiles
                ridgeSum += r.ridgeCount
                wasteSum += r.tilesWithWaste
                perRidgeSum += r.tilesPerRidge
                if (r.flatRoof) flatCount += 1
                val tier = RooftileTier.tierOf(r.coverAreaM2)
                tierMap[tier] = (tierMap[tier] ?: 0) + 1
            }
        }

        val avgPerRidge = if (valid == 0) 0.0 else perRidgeSum.toDouble() / valid
        val avgArea = if (valid == 0) 0.0 else areaSum / valid
        return RooftileStats(
            sampleCount = results.size,
            validCount = valid,
            totalAreaM2 = areaSum,
            totalTiles = tileSum,
            totalRidges = ridgeSum,
            wasteTiles = wasteSum,
            avgTilesPerRidge = avgPerRidge,
            avgAreaPerRoof = avgArea,
            flatRoofCount = flatCount,
            tierBreakdown = tierMap,
            errBreakdown = breakdown
        )
    }

    /** 空批结果：全零、错误分布为空表，调用方可直接判空态。 */
    private fun emptyStats(): RooftileStats = RooftileStats(
        sampleCount = 0,
        validCount = 0,
        totalAreaM2 = 0.0,
        totalTiles = 0L,
        totalRidges = 0,
        wasteTiles = 0L,
        avgTilesPerRidge = 0.0,
        avgAreaPerRoof = 0.0,
        flatRoofCount = 0,
        tierBreakdown = emptyMap(),
        errBreakdown = emptyMap()
    )
}

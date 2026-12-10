package io.legado.app.core.host.cauldronform

/**
 * 釜身形制批量统计：对一组形制注记做汇总，供范铸料单汇总与排序前置使用。
 *
 * 为什么统计只累加有效模型：越界模型的派生量被 Host 落为 0，
 * 若一并入平均数会把残缺料单洗成「小釜」假象，因此先分流再汇总。
 * 适用条件：入参列表可为空；空列表返回零值统计，不抛异常。
 */
data class CauldronFormStats(
    val totalCount: Int,            // 料单条目总数（含越界）
    val validCount: Int,             // 有效形制条数
    val invalidCount: Int,           // 越界形制条数
    val totalCavityVolume: Double,  // 有效形制腔容积合计
    val averageCavityVolume: Double, // 有效形制平均腔容积
    val totalBottomArea: Double,     // 有效形制受热底面积合计
    val averageBottomArea: Double,   // 有效形制平均受热底面积
    val totalIronWater: Double,      // 有效形制需铁水合计
    val totalIronWeightKg: Double,   // 有效形制折算铁料重量合计
    val largest: CauldronFormModel?, // 腔容积最大的有效形制
    val smallest: CauldronFormModel? // 腔容积最小的有效形制
) {
    /** 有效率：0–1；无条目时为 0，避免除零。 */
    val validRatio: Double
        get() = if (totalCount == 0) 0.0 else validCount.toDouble() / totalCount
}

/**
 * 统计装配器：把列表遍历与汇总职责从 Host 拆出，Host 只管单件推算。
 */
object CauldronFormStatsBuilder {

    /**
     * 汇总一批形制注记。
     * 最大值与最小值在一次遍历中同步更新，避免二次扫描；
     * 空列表或全越界时 largest / smallest 记为 null，调用方需判空。
     */
    fun build(items: List<CauldronFormModel>): CauldronFormStats {
        var valid = 0
        var invalid = 0
        var sumVolume = 0.0
        var sumArea = 0.0
        var sumIron = 0.0
        var sumWeight = 0.0
        var largest: CauldronFormModel? = null
        var smallest: CauldronFormModel? = null

        for (item in items) {
            if (item.isValid) {
                valid += 1
                sumVolume += item.cavityVolume
                sumArea += item.bottomArea
                sumIron += item.ironWaterVolume
                sumWeight += item.ironWeightKg
                largest = pickLargest(largest, item)
                smallest = pickSmallest(smallest, item)
            } else {
                invalid += 1
            }
        }

        val averageVolume = if (valid == 0) 0.0 else sumVolume / valid
        val averageArea = if (valid == 0) 0.0 else sumArea / valid
        return CauldronFormStats(
            totalCount = items.size,
            validCount = valid,
            invalidCount = invalid,
            totalCavityVolume = sumVolume,
            averageCavityVolume = averageVolume,
            totalBottomArea = sumArea,
            averageBottomArea = averageArea,
            totalIronWater = sumIron,
            totalIronWeightKg = sumWeight,
            largest = largest,
            smallest = smallest
        )
    }

    /** 腔容积更大者胜出；首条直接落位，保证空态不抛。 */
    private fun pickLargest(
        current: CauldronFormModel?,
        candidate: CauldronFormModel
    ): CauldronFormModel = when {
        current == null -> candidate
        candidate.cavityVolume > current.cavityVolume -> candidate
        else -> current
    }

    /** 腔容积更小者胜出；与最大比较方向相反，单独成函数避免写反。 */
    private fun pickSmallest(
        current: CauldronFormModel?,
        candidate: CauldronFormModel
    ): CauldronFormModel = when {
        current == null -> candidate
        candidate.cavityVolume < current.cavityVolume -> candidate
        else -> current
    }

    /** 按错误码归类计数：返回码 → 条数，便于料单排查越界分布。 */
    fun countByError(items: List<CauldronFormModel>): Map<Int, Int> {
        val bag = HashMap<Int, Int>()
        for (item in items) {
            if (!item.isValid) {
                bag[item.errorCode] = (bag[item.errorCode] ?: 0) + 1
            }
        }
        return bag
    }

    /** 口沿标签计数：敛口 / 侈口 / 直口各几件，供器型配比对照。 */
    fun countByMouthTag(items: List<CauldronFormModel>): Map<String, Int> {
        val bag = LinkedHashMap<String, Int>()
        for (item in items) {
            if (item.isValid) {
                val tag = CauldronFormHost.mouthTag(item)
                bag[tag] = (bag[tag] ?: 0) + 1
            }
        }
        return bag
    }

    /** 腹身标签计数：深腹 / 浅腹各几件，与口沿标签相互独立。 */
    fun countByBellyTag(items: List<CauldronFormModel>): Map<String, Int> {
        val bag = LinkedHashMap<String, Int>()
        for (item in items) {
            if (item.isValid) {
                val tag = CauldronFormHost.bellyTag(item)
                bag[tag] = (bag[tag] ?: 0) + 1
            }
        }
        return bag
    }

    /** 深腹釜件数：供器型配比对照，只计有效形制。 */
    fun countDeepBelly(items: List<CauldronFormModel>): Int =
        items.count { it.isValid && it.isDeepBelly }

    /** 敛口釜件数：与深腹计数口径一致，互不替代。 */
    fun countNarrowMouth(items: List<CauldronFormModel>): Int =
        items.count { it.isValid && it.isNarrowMouth }

    /** 有效形制平均容量（升）：腔容积合计折算后按有效条目均分。 */
    fun averageLiter(items: List<CauldronFormModel>): Double {
        val valid = items.filter { it.isValid }
        if (valid.isEmpty()) return 0.0
        return valid.sumOf { it.cavityLiter } / valid.size
    }

    /** 有效形制平均侧壁面积：外表面用料对照口径，空列表返回 0。 */
    fun averageSideWall(items: List<CauldronFormModel>): Double {
        val valid = items.filter { it.isValid }
        if (valid.isEmpty()) return 0.0
        return valid.sumOf { it.sideWallArea } / valid.size
    }
}

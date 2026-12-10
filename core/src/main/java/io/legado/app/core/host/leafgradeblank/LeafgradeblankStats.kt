package io.legado.app.core.host.leafgradeblank

/**
 * 六种兜底批次汇总宿主。
 * 正常与兜底分开计数；修复条数要求修复值有限且落在合法区间内，
 * 防止把仍含 NaN 的记录算作已修复。
 */
class LeafgradeblankStats {

    /** 汇总一批兜底记录；空列表返回全零统计。 */
    fun summarize(records: List<LeafgradeblankRecord>): LeafgradeblankStatsSummary {
        val total = records.size
        val normal = records.filter { it.fallbackCode == LeafgradeblankFallback.NORMAL.code }
        val fallback = records - normal.toSet()

        val repaired = fallback.count { isRepaired(it) }
        val usable = records.count { it.usable }
        val empty = records.count { it.fallbackCode == LeafgradeblankFallback.EMPTY_ROAST.code }
        val avgWeight = if (records.isEmpty()) 0.0 else records.sumOf { it.repairedWeightKg } / records.size
        val breakdown = records.groupingBy { it.fallbackCode }.eachCount()

        return LeafgradeblankStatsSummary(
            total = total,
            normalCount = normal.size,
            fallbackCount = fallback.size,
            repairedCount = repaired,
            usableCount = usable,
            emptyCount = empty,
            avgRepairedWeightKg = avgWeight,
            breakdown = breakdown
        )
    }

    /** 兜底记录总条数：非正常类别均计入。 */
    fun fallbackCount(records: List<LeafgradeblankRecord>): Int =
        records.count { it.fallbackCode != LeafgradeblankFallback.NORMAL.code }

    /** 某类兜底出现次数；无记录返回 0。 */
    fun countOf(records: List<LeafgradeblankRecord>, fallbackCode: Int): Int =
        records.count { it.fallbackCode == fallbackCode }

    /** 兜底占比；空列表记 0，防除零。 */
    fun fallbackRatio(records: List<LeafgradeblankRecord>): Double {
        if (records.isEmpty()) return 0.0
        val fallback = records.count { it.fallbackCode != LeafgradeblankFallback.NORMAL.code }
        return fallback.toDouble() / records.size
    }

    /** 可挂账占比：usable 记录数 / 总数；空列表记 0。 */
    fun usableRatio(records: List<LeafgradeblankRecord>): Double {
        if (records.isEmpty()) return 0.0
        return records.count { it.usable }.toDouble() / records.size
    }

    /** 某类兜底的平均修复重；该类无记录返回 0，防除零。 */
    fun avgRepairedWeightOf(records: List<LeafgradeblankRecord>, fallbackCode: Int): Double {
        val group = records.filter { it.fallbackCode == fallbackCode }
        if (group.isEmpty()) return 0.0
        return group.sumOf { it.repairedWeightKg } / group.size
    }

    /** 某类兜底中可挂账的条数；无记录返回 0。 */
    fun usableCountOf(records: List<LeafgradeblankRecord>, fallbackCode: Int): Int =
        records.count { it.fallbackCode == fallbackCode && it.usable }

    /** 正常投料占比；空列表记 0。 */
    fun normalRatio(records: List<LeafgradeblankRecord>): Double {
        if (records.isEmpty()) return 0.0
        return records.count { it.fallbackCode == LeafgradeblankFallback.NORMAL.code }.toDouble() / records.size
    }

    /** 修复成功率：已修复条数 / 兜底条数；无兜底记 0，防除零。 */
    fun repairRate(records: List<LeafgradeblankRecord>): Double {
        val fallback = records.count { it.fallbackCode != LeafgradeblankFallback.NORMAL.code }
        if (fallback == 0) return 0.0
        val repaired = records.count { it.fallbackCode != LeafgradeblankFallback.NORMAL.code && isRepaired(it) }
        return repaired.toDouble() / fallback
    }

    /** 空茶焙占比；空列表记 0。 */
    fun emptyRatio(records: List<LeafgradeblankRecord>): Double {
        if (records.isEmpty()) return 0.0
        return records.count { it.fallbackCode == LeafgradeblankFallback.EMPTY_ROAST.code }.toDouble() / records.size
    }

    /** 修复重合计：所有记录修复重求和，供挂账总量对账。 */
    fun repairedWeightSum(records: List<LeafgradeblankRecord>): Double =
        records.sumOf { it.repairedWeightKg }

    /**
     * 修复是否有效：修复重有限且在鲜叶重合法区间内。
     * 适用条件：仅对兜底记录判定；正常记录修复值即原值，不重复核验。
     */
    private fun isRepaired(record: LeafgradeblankRecord): Boolean {
        val w = record.repairedWeightKg
        return w.isFinite() &&
            w >= LeafgradeblankConst.FRESH_WEIGHT_MIN_KG &&
            w <= LeafgradeblankConst.FRESH_WEIGHT_MAX_KG
    }
}

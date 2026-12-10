package io.legado.app.core.host.palmfanform

/**
 * 形制批量统计结果：只汇总有效条目，非法条目计入 invalid 但不进均值与合计。
 * 空批量时各均值与极值回落零值，保证调用方拿到确定对象而不是 null。
 */
data class PalmfanformStats(
    val total: Int,
    val valid: Int,
    val invalid: Int,
    val totalArea: Double,
    val averageArea: Double,
    val totalLeaves: Int,
    val averageLeaves: Double,
    val maxArm: Double,
    val averageArm: Double,
    val averageDiameter: Double
)

/**
 * 形制统计归集器：输入一批形制模型，输出合计、均值、极值。
 * 均值一律先判分母为零再除，避免空批或全非法时出现除零。
 */
class PalmfanformStatsCollector {

    fun tally(items: List<PalmfanformModel>): PalmfanformStats {
        val total = items.size
        var valid = 0
        var invalid = 0
        var totalArea = 0.0
        var totalLeaves = 0
        var totalArm = 0.0
        var totalDiameter = 0.0
        var maxArm = 0.0

        for (item in items) {
            if (item.isValid()) {
                valid += 1
                totalArea += item.area
                totalLeaves += item.leafCount
                totalArm += item.arm
                totalDiameter += item.diameter
                if (item.arm > maxArm) {
                    maxArm = item.arm
                }
            } else {
                invalid += 1
            }
        }

        // 有效数为零时所有均值回落零：分母被守住，不会产生 NaN。
        val averageArea = if (valid > 0) totalArea / valid else 0.0
        val averageLeaves = if (valid > 0) totalLeaves.toDouble() / valid else 0.0
        val averageArm = if (valid > 0) totalArm / valid else 0.0
        val averageDiameter = if (valid > 0) totalDiameter / valid else 0.0

        return PalmfanformStats(
            total = total,
            valid = valid,
            invalid = invalid,
            totalArea = totalArea,
            averageArea = averageArea,
            totalLeaves = totalLeaves,
            averageLeaves = averageLeaves,
            maxArm = maxArm,
            averageArm = averageArm,
            averageDiameter = averageDiameter
        )
    }

    // 用料汇总：批量需要备的蒲叶总张数，直接来自有效条目叶数合计。
    fun totalLeaves(items: List<PalmfanformModel>): Int {
        return tally(items).totalLeaves
    }

    // 废品率：非法条目占比；空批量回落零，语义为“没有可判样本”。
    fun rejectRate(items: List<PalmfanformModel>): Double {
        if (items.isEmpty()) return 0.0
        return tally(items).invalid.toDouble() / items.size
    }

    // 大扇件数：径达大扇分界径的有效条目计数，供分级排产。
    fun largeFanCount(items: List<PalmfanformModel>): Int {
        var count = 0
        for (item in items) {
            if (item.isLargeFan()) {
                count += 1
            }
        }
        return count
    }

    // 轻柄件数：力臂不超轻柄上限的有效条目计数。
    fun lightHandleCount(items: List<PalmfanformModel>): Int {
        var count = 0
        for (item in items) {
            if (item.isLightHandle()) {
                count += 1
            }
        }
        return count
    }

    // 单骨均摊面积：有效条目 areaPerRib 均值；空批或全非法回落零，分母先判零。
    fun averageAreaPerRib(items: List<PalmfanformModel>): Double {
        val valid = items.filter { it.isValid() }
        if (valid.isEmpty()) return 0.0
        var sum = 0.0
        for (item in valid) {
            sum += item.areaPerRib()
        }
        return sum / valid.size
    }

    // 弧长合计：有效条目半圆弧长之和，供包边条下料总长估算。
    fun totalArc(items: List<PalmfanformModel>): Double {
        var sum = 0.0
        for (item in items) {
            if (item.isValid()) {
                sum += item.arcLength()
            }
        }
        return sum
    }

    // 叶料强度：总叶数除以总面积，单位 cm² 每叶；空批回落零，防除零。
    fun leafPerArea(items: List<PalmfanformModel>): Double {
        val stats = tally(items)
        if (stats.totalArea <= 0.0) return 0.0
        return stats.totalArea / stats.totalLeaves
    }
}

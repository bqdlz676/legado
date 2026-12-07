package io.legado.app.core.host.vatform

/**
 * 瓮身形制汇总统计。
 *
 * 为什么单独成 Stats：Host 负责单件推算，Stats 负责一批注记的横向汇总；
 * 两者解耦后，统计口径调整不会影响单件形制推算，单测也可分别覆盖。
 * 全部为纯函数、无内部可变状态，重复调用同一批输入结果一致（幂等）。
 */
data class VatFormStats(
    val total: Int,
    val validCount: Int,
    val errorCount: Int,
    val avgCapacityMl: Double,
    val minCapacityMl: Double,
    val maxCapacityMl: Double,
    val totalWetWeightG: Double,
    val maxWetWeightG: Double,
    val minSlopeDeg: Double,
    val maxSlopeDeg: Double,
    val avgSlopeDeg: Double,
    val smallCount: Int,
    val mediumCount: Int,
    val largeCount: Int
) {
    companion object {
        /** 空批兜底：全零统计对象，禁止返回 null，便于上游直接渲染空态。 */
        val EMPTY = VatFormStats(
            total = 0,
            validCount = 0,
            errorCount = 0,
            avgCapacityMl = 0.0,
            minCapacityMl = 0.0,
            maxCapacityMl = 0.0,
            totalWetWeightG = 0.0,
            maxWetWeightG = 0.0,
            minSlopeDeg = 0.0,
            maxSlopeDeg = 0.0,
            avgSlopeDeg = 0.0,
            smallCount = 0,
            mediumCount = 0,
            largeCount = 0
        )
    }
}

/**
 * 对一批形制注记做汇总。
 *
 * 口径说明：
 *  - 容量均值、湿重最大值、坡度区间只统计合法件；失败件计入 errorCount，
 *    不参与数值平均，避免零值拉低均值造成误读。
 *  - 合法件为零时，各数值字段归零，坡度区间不做无意义的极值初始化。
 */
class VatFormStatsAggregator {

    fun summarize(items: List<VatFormModel>): VatFormStats {
        if (items.isEmpty()) return VatFormStats.EMPTY

        val valid = items.filter { it.isValid }
        val errors = items.size - valid.size

        if (valid.isEmpty()) {
            return VatFormStats(
                total = items.size,
                validCount = 0,
                errorCount = errors,
                avgCapacityMl = 0.0,
                minCapacityMl = 0.0,
                maxCapacityMl = 0.0,
                totalWetWeightG = 0.0,
                maxWetWeightG = 0.0,
                minSlopeDeg = 0.0,
                maxSlopeDeg = 0.0,
                avgSlopeDeg = 0.0,
                smallCount = 0,
                mediumCount = 0,
                largeCount = 0
            )
        }

        val totalCapacity = valid.sumOf { it.capacityMl }
        val avgCapacity = totalCapacity / valid.size
        val minCapacity = valid.minOf { it.capacityMl }
        val maxCapacity = valid.maxOf { it.capacityMl }
        val totalWet = valid.sumOf { it.wetWeightG }
        val maxWet = valid.maxOf { it.wetWeightG }
        val minSlope = valid.minOf { it.wallSlopeDeg }
        val maxSlope = valid.maxOf { it.wallSlopeDeg }
        val avgSlope = valid.sumOf { it.wallSlopeDeg } / valid.size
        val small = valid.count { VatSizeClass.of(it.capacityMl) == VatSizeClass.SMALL }
        val medium = valid.count { VatSizeClass.of(it.capacityMl) == VatSizeClass.MEDIUM }
        val large = valid.count { VatSizeClass.of(it.capacityMl) == VatSizeClass.LARGE }

        return VatFormStats(
            total = items.size,
            validCount = valid.size,
            errorCount = errors,
            avgCapacityMl = avgCapacity,
            minCapacityMl = minCapacity,
            maxCapacityMl = maxCapacity,
            totalWetWeightG = totalWet,
            maxWetWeightG = maxWet,
            minSlopeDeg = minSlope,
            maxSlopeDeg = maxSlope,
            avgSlopeDeg = avgSlope,
            smallCount = small,
            mediumCount = medium,
            largeCount = large
        )
    }

    /**
     * 统计指定错误码出现次数。
     *
     * 适用条件：用于质检报表定位哪一类越界最集中；只数失败件，合法件不匹配任何码。
     */
    fun countByError(items: List<VatFormModel>, code: Int): Int {
        return items.count { !it.isValid && it.errorCode == code }
    }
}

package io.legado.app.core.host.crossbowform

/**
 * 形制批量统计结果：只汇总有效条目，非法条目计入 invalid 但不进均值与合计。
 * 空批量时各均值与极值回落零值，保证调用方拿到确定对象而不是 null。
 */
data class CrossbowformStats(
    val total: Int,
    val valid: Int,
    val invalid: Int,
    val totalRange: Double,
    val averageRange: Double,
    val maxForce: Double,
    val averageForce: Double,
    val totalMargin: Double,
    val averageMargin: Double,
    val maxBrace: Double
)

/**
 * 形制统计归集器：输入一批形制模型，输出合计、均值、极值。
 * 均值一律先判分母为零再除，避免空批或全非法时出现除零。
 */
class CrossbowformStatsCollector {

    fun tally(items: List<CrossbowformModel>): CrossbowformStats {
        val total = items.size
        var valid = 0
        var invalid = 0
        var totalRange = 0.0
        var totalForce = 0.0
        var totalMargin = 0.0
        var maxForce = 0.0
        var maxBrace = 0.0

        for (item in items) {
            if (item.isValid()) {
                valid += 1
                totalRange += item.effectiveRange
                totalForce += item.drawForce
                totalMargin += item.stringMargin
                if (item.drawForce > maxForce) {
                    maxForce = item.drawForce
                }
                if (item.braceHeight > maxBrace) {
                    maxBrace = item.braceHeight
                }
            } else {
                invalid += 1
            }
        }

        // 有效数为零时所有均值回落零：分母被守住，不会产生 NaN。
        val averageRange = if (valid > 0) totalRange / valid else 0.0
        val averageForce = if (valid > 0) totalForce / valid else 0.0
        val averageMargin = if (valid > 0) totalMargin / valid else 0.0

        return CrossbowformStats(
            total = total,
            valid = valid,
            invalid = invalid,
            totalRange = totalRange,
            averageRange = averageRange,
            maxForce = maxForce,
            averageForce = averageForce,
            totalMargin = totalMargin,
            averageMargin = averageMargin,
            maxBrace = maxBrace
        )
    }

    // 射程合计：批量有效条目射程之和，供弩次排远参考。
    fun totalRange(items: List<CrossbowformModel>): Double {
        return tally(items).totalRange
    }

    // 废品率：非法条目占比；空批量回落零，语义为“没有可判样本”。
    fun rejectRate(items: List<CrossbowformModel>): Double {
        if (items.isEmpty()) return 0.0
        return tally(items).invalid.toDouble() / items.size
    }

    // 强弩件数：力达强弩分界的有效条目计数，供分级排产。
    fun strongCount(items: List<CrossbowformModel>): Int {
        var count = 0
        for (item in items) {
            if (item.isStrong()) {
                count += 1
            }
        }
        return count
    }

    // 余量吃紧件数：上弦余量达到下限的有效条目计数；余量不足的要返工重弦。
    fun tightStringCount(items: List<CrossbowformModel>): Int {
        var count = 0
        for (item in items) {
            if (item.marginAdequate()) {
                count += 1
            }
        }
        return count
    }

    // 平均单位力射程：有效条目 rangePerForce 均值；空批或全非法回落零，分母先判零。
    fun averageRangePerForce(items: List<CrossbowformModel>): Double {
        val valid = items.filter { it.isValid() }
        if (valid.isEmpty()) return 0.0
        var sum = 0.0
        for (item in valid) {
            sum += item.rangePerForce()
        }
        return sum / valid.size
    }

    // 三角闭合件数：几何闭合的有效条目计数；不闭合的条目弓身系不住弦。
    fun closedGeometryCount(items: List<CrossbowformModel>): Int {
        var count = 0
        for (item in items) {
            if (item.geometryClosed()) {
                count += 1
            }
        }
        return count
    }

    // 拱高合计：有效条目拱高之和，供弓胎用料长度估算。
    fun totalBrace(items: List<CrossbowformModel>): Double {
        var sum = 0.0
        for (item in items) {
            if (item.isValid()) {
                sum += item.braceHeight
            }
        }
        return sum
    }
}

package io.legado.app.core.host.strawcushionform

/**
 * 蒲团形制汇总统计：只统计有效样本的几何量，错误样本单独按错误码计数。
 * 为什么分开：非法入参的几何量已被 Host 归零，混进平均会拉低均值且无法解释。
 */
data class StrawCushionFormSummary(
    val total: Int,
    val validCount: Int,
    val errorCount: Int,
    val avgRopeLengthCm: Double,
    val maxSeatAreaCm2: Double,
    val totalRopeLengthCm: Double,
    val errorCodes: Map<Int, Int>
) {
    companion object {
        /** 空列表兜底：全部计数为零、均值为零，保证调用方拿到确定对象而非 null。 */
        val EMPTY = StrawCushionFormSummary(
            total = 0,
            validCount = 0,
            errorCount = 0,
            avgRopeLengthCm = 0.0,
            maxSeatAreaCm2 = 0.0,
            totalRopeLengthCm = 0.0,
            errorCodes = emptyMap()
        )
    }
}

/**
 * 形制统计器：对一批 [StrawCushionFormResult] 做聚合。
 * 适用条件：结果对象已由 Host 校验；本类不再复核数值合法性，只做汇总。
 */
class StrawCushionStats {

    /**
     * 汇总入口。空列表直接返回 [StrawCushionFormSummary.EMPTY]，
     * 均值分母用有效样本数判断，避免除零。
     */
    fun summarize(results: List<StrawCushionFormResult>): StrawCushionFormSummary {
        if (results.isEmpty()) {
            return StrawCushionFormSummary.EMPTY
        }

        val valid = results.filter { it.valid }
        val total = results.size
        val validCount = valid.size

        // 平均需绳长：只在有效样本上求均值；无有效样本时给 0.0，由 validCount 标识空态。
        val avgRopeLength = if (validCount == 0) {
            0.0
        } else {
            valid.sumOf { it.ropeLengthCm } / validCount
        }

        // 最大坐面面积：空集合 maxByOrNull 为 null，这里显式回退 0.0，避免可空传播。
        val maxSeatArea = valid.maxByOrNull { it.seatAreaCm2 }?.seatAreaCm2 ?: 0.0

        val totalRopeLength = valid.sumOf { it.ropeLengthCm }

        // 错误码分布：按码聚合计数，便于上层定位是哪一类入参越界最多。
        val errorCodes = results
            .filter { !it.valid }
            .groupingBy { it.errorCode }
            .eachCount()

        return StrawCushionFormSummary(
            total = total,
            validCount = validCount,
            errorCount = total - validCount,
            avgRopeLengthCm = avgRopeLength,
            maxSeatAreaCm2 = maxSeatArea,
            totalRopeLengthCm = totalRopeLength,
            errorCodes = errorCodes
        )
    }

    /**
     * 有效样本的平均盘圈数：单独暴露，便于排工艺时核对叠层是否过厚。
     * 无有效样本返回 0.0，口径与均值一致。
     */
    fun avgCoilTurns(results: List<StrawCushionFormResult>): Double {
        val valid = results.filter { it.valid }
        if (valid.isEmpty()) {
            return 0.0
        }
        return valid.sumOf { it.coilTurns } / valid.size
    }

    /** 单条样本中最长需绳长：排料时按最大那条备料；无有效样本回 0.0。 */
    fun maxRopeLength(results: List<StrawCushionFormResult>): Double {
        val valid = results.filter { it.valid }
        if (valid.isEmpty()) {
            return 0.0
        }
        return valid.maxOf { it.ropeLengthCm }
    }

    /**
     * 径厚比异常清单：返回比值越出 [3.0, 12.0] 的样本序号。
     * 为什么给序号而不是对象：上层只需要定位哪条要复核，清单保持轻量。
     */
    fun proportionWarnings(results: List<StrawCushionFormResult>): List<Int> {
        val lower = 3.0
        val upper = 12.0
        val warnings = mutableListOf<Int>()
        results.forEachIndexed { index, result ->
            if (!result.valid) {
                return@forEachIndexed
            }
            val ratio = if (result.thicknessCm > 0.0) {
                result.diameterCm / result.thicknessCm
            } else {
                0.0
            }
            if (ratio < lower || ratio > upper) {
                warnings.add(index)
            }
        }
        return warnings
    }

    /** 平均坐面面积：只在有效样本上求均值；无有效样本回 0.0。 */
    fun averageSeatArea(results: List<StrawCushionFormResult>): Double {
        val valid = results.filter { it.valid }
        if (valid.isEmpty()) {
            return 0.0
        }
        return valid.sumOf { it.seatAreaCm2 } / valid.size
    }

    /** 有效样本占比：有效数 / 总数；空列表回 0.0，便于看一批料子的合格率。 */
    fun validRatio(results: List<StrawCushionFormResult>): Double {
        if (results.isEmpty()) {
            return 0.0
        }
        return results.count { it.valid }.toDouble() / results.size
    }

    /** 叠层圈数极差：最大叠层减最小叠层，看一批蒲团厚薄是否均匀；不足两条回 0.0。 */
    fun coilTurnsSpread(results: List<StrawCushionFormResult>): Double {
        val valid = results.filter { it.valid }
        if (valid.size < 2) {
            return 0.0
        }
        return valid.maxOf { it.coilTurns } - valid.minOf { it.coilTurns }
    }

    /** 坐面总面积：全部有效样本坐面面积之和，用于批量备货时估算接触面。 */
    fun totalSeatArea(results: List<StrawCushionFormResult>): Double {
        return results.filter { it.valid }.sumOf { it.seatAreaCm2 }
    }

    /** 总捆数估算：把全部有效样本的需绳长汇总后按捆折算，向上取整。 */
    fun totalBundleCount(results: List<StrawCushionFormResult>, bundleLengthCm: Double): Int {
        val totalLength = results.filter { it.valid }.sumOf { it.ropeLengthCm }
        if (bundleLengthCm <= 0.0 || totalLength <= 0.0) {
            return 0
        }
        return kotlin.math.ceil(totalLength / bundleLengthCm).toInt()
    }
}

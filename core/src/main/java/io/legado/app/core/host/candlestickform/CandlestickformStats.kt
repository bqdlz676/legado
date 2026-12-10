package io.legado.app.core.host.candlestickform

/**
 * 烛台形制批量汇总。
 *
 * 为什么汇总只吃有效记录：非法记录的几何字段是安全默认值 0.0，
 * 混进平均会把重心、角度、蜡烛上限整体拉偏；因此均值类指标只统计 valid，
 * 非法记录单独按错误码计数，供台账定位返工部件。
 */
data class FormStats(
    /** 传入记录总数，含非法。 */
    val total: Int,
    /** 推算有效条数。 */
    val validCount: Int,
    /** 推算非法条数。 */
    val invalidCount: Int,
    /** 有效记录平均重心高度（毫米）；无有效记录时为 0.0。 */
    val avgCgHeight: Double,
    /** 有效记录中最窄的稳定角（度）；无有效记录时为 0.0。 */
    val minStabilityAngleDeg: Double,
    /** 有效记录平均可承蜡烛直径上限（毫米）；无有效记录时为 0.0。 */
    val avgCandleDiamMax: Double,
    /** 有效记录平均座盘径（毫米）；无有效记录时为 0.0。 */
    val avgBaseD: Double,
    /** 有效记录平均立杆高（毫米）；无有效记录时为 0.0。 */
    val avgShaftH: Double,
    /** 有效记录平均烛插座径（毫米）；无有效记录时为 0.0。 */
    val avgSocketD: Double,
    /** 有效记录中最高重心高度（毫米）；无有效记录时为 0.0。 */
    val maxCgHeight: Double,
    /** 有效记录中最宽蜡烛直径上限（毫米）；无有效记录时为 0.0。 */
    val maxCandleDiamMax: Double,
    /** 稳定角跨度：最窄到最宽的角度差；无有效记录时为 0.0。 */
    val angleSpreadDeg: Double,
    /** 重心高度跨度：最高与最低之差；无有效记录时为 0.0。 */
    val cgSpread: Double,
    /** 蜡烛上限跨度：最宽与最窄之差；无有效记录时为 0.0。 */
    val candleSpread: Double,
    /** 综合画像判定计数，键为判定名。 */
    val verdictByLabel: Map<String, Int>,
    /** 非法记录按错误码分组计数，键为 FormCode 取值。 */
    val invalidByCode: Map<Int, Int>
)

/**
 * 形制汇总器。
 * 适用条件：批量加工台账；空列表返回全零确定对象，不抛异常。
 */
class CandlestickformStats {

    /**
     * 对一组推算结果做汇总。
     * 均值按有效记录算术平均；最窄稳定角取最小值，它代表整批中最易倾覆的一件。
     */
    fun summarize(results: List<FormResult>): FormStats {
        val valid = results.filter { it.valid }
        val invalid = results.filter { !it.valid }

        val avgCg = averageOf(valid) { it.cgHeight }
        val avgCandle = averageOf(valid) { it.candleDiamMax }
        val avgBase = averageOf(valid) { it.baseD }
        val avgShaft = averageOf(valid) { it.shaftH }
        val avgSocket = averageOf(valid) { it.socketD }

        // 极值只在有效记录上取；空集回落 0.0，避免 minOf/maxOf 抛异常。
        val minAngle = if (valid.isEmpty()) 0.0 else valid.minOf { it.stabilityAngleDeg }
        val maxAngle = if (valid.isEmpty()) 0.0 else valid.maxOf { it.stabilityAngleDeg }
        val maxCg = if (valid.isEmpty()) 0.0 else valid.maxOf { it.cgHeight }
        val minCg = if (valid.isEmpty()) 0.0 else valid.minOf { it.cgHeight }
        val maxCandle = if (valid.isEmpty()) 0.0 else valid.maxOf { it.candleDiamMax }
        val minCandle = if (valid.isEmpty()) 0.0 else valid.minOf { it.candleDiamMax }

        // 跨度 = 最大减最小；整批同质时跨度为 0，直观反映尺寸一致性。
        val angleSpread = maxAngle - minAngle
        val cgSpread = maxCg - minCg
        val candleSpread = maxCandle - minCandle

        // 画像计数：判定阈值与 CandlestickformHost.verdict 保持同一口径，
        // 这里只做计数聚合，不另立一套阈值，避免两处口径漂移。
        val verdictByLabel = LinkedHashMap<String, Int>()
        for (item in valid) {
            val label = classifyLabel(item)
            verdictByLabel[label] = (verdictByLabel[label] ?: 0) + 1
        }

        // 按错误码累加同码条数；LinkedHashMap 保持首见顺序，便于报告逐条对照。
        val byCode = LinkedHashMap<Int, Int>()
        for (item in invalid) {
            byCode[item.code] = (byCode[item.code] ?: 0) + 1
        }

        return FormStats(
            total = results.size,
            validCount = valid.size,
            invalidCount = invalid.size,
            avgCgHeight = avgCg,
            minStabilityAngleDeg = minAngle,
            avgCandleDiamMax = avgCandle,
            avgBaseD = avgBase,
            avgShaftH = avgShaft,
            avgSocketD = avgSocket,
            maxCgHeight = maxCg,
            maxCandleDiamMax = maxCandle,
            angleSpreadDeg = angleSpread,
            cgSpread = cgSpread,
            candleSpread = candleSpread,
            verdictByLabel = verdictByLabel,
            invalidByCode = byCode
        )
    }

    /** 与 Host.verdict 同口径的本地判定，供汇总计数使用；返回判定名。 */
    private fun classifyLabel(item: FormResult): String {
        if (item.stabilityAngleDeg < FormLimit.WEAK_BASE_ANGLE_DEG) {
            return FormVerdict.WEAK_BASE.name
        }
        if (item.shaftH > FormLimit.EPS && item.cgHeight > item.shaftH * 2.0 / 3.0) {
            return FormVerdict.TOP_HEAVY.name
        }
        return FormVerdict.STABLE.name
    }

    /** 对有效记录取某字段算术平均；空集返回 0.0，避免除零。 */
    private fun averageOf(valid: List<FormResult>, selector: (FormResult) -> Double): Double {
        if (valid.isEmpty()) {
            return 0.0
        }
        var sum = 0.0
        for (item in valid) {
            sum += selector(item)
        }
        return sum / valid.size
    }
}

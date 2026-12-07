package io.legado.app.core.host.mastpoleform

/**
 * 桅帆注记汇总：对一批推算模型做计数、极值与错误码分布统计。
 * 适用条件：只累加已产出的 [MastpoleFormModel]，不重新推算；空批返回全零快照，
 * 避免除零与空指针。
 */
data class MastpoleFormStatsSnapshot(
    val totalCount: Int,
    val validCount: Int,
    val invalidCount: Int,
    val validRatio: Double,
    val averageThrust: Double,
    val maxThrust: Double,
    val maxHeelMoment: Double,
    val minStabilityMargin: Double,
    val averageStabilityMargin: Double,
    val lowMarginCount: Int,
    val countByErrorCode: Map<Int, Int>
)

/** 累加器：逐条喂入模型，随时可取快照；reset 清空后可复用同一实例。 */
class MastpoleFormStats {

    private var total: Int = 0
    private var valid: Int = 0
    private var invalid: Int = 0
    private var thrustSum: Double = 0.0
    private var thrustMax: Double = 0.0
    private var heelMax: Double = 0.0
    private var marginMin: Double = Double.POSITIVE_INFINITY
    private var marginSum: Double = 0.0
    private var lowMargin: Int = 0
    private val errorCodes = HashMap<Int, Int>()

    /** 喂入一条注记模型；非法条目只计数并登记错误码，不参与派生量平均。 */
    fun add(model: MastpoleFormModel) {
        total += 1
        if (model.isValid) {
            valid += 1
            thrustSum += model.thrust
            marginSum += model.stabilityMargin
            if (model.thrust > thrustMax) thrustMax = model.thrust
            if (model.heelMoment > heelMax) heelMax = model.heelMoment
            if (model.stabilityMargin < marginMin) marginMin = model.stabilityMargin
            if (model.isMarginLow) lowMargin += 1
        } else {
            invalid += 1
            errorCodes[model.errorCode] = (errorCodes[model.errorCode] ?: 0) + 1
        }
    }

    /** 取快照：有效条数为零时均值与极值回零，余量最小值也回零，不向外暴露无穷大。 */
    fun snapshot(): MastpoleFormStatsSnapshot {
        val avgThrust = if (valid == 0) 0.0 else thrustSum / valid
        val avgMargin = if (valid == 0) 0.0 else marginSum / valid
        val minMargin = if (valid == 0) 0.0 else marginMin
        val ratio = if (total == 0) 0.0 else valid.toDouble() / total
        return MastpoleFormStatsSnapshot(
            totalCount = total,
            validCount = valid,
            invalidCount = invalid,
            validRatio = ratio,
            averageThrust = avgThrust,
            maxThrust = thrustMax,
            maxHeelMoment = heelMax,
            minStabilityMargin = minMargin,
            averageStabilityMargin = avgMargin,
            lowMarginCount = lowMargin,
            countByErrorCode = errorCodes.toMap()
        )
    }

    /** 清空累加状态；复用实例时先 reset，防止两批数据串味。 */
    fun reset() {
        total = 0
        valid = 0
        invalid = 0
        thrustSum = 0.0
        thrustMax = 0.0
        heelMax = 0.0
        marginMin = Double.POSITIVE_INFINITY
        marginSum = 0.0
        lowMargin = 0
        errorCodes.clear()
    }

    /** 便捷批量入口：喂入整批模型并返回快照。 */
    fun collect(models: List<MastpoleFormModel>): MastpoleFormStatsSnapshot {
        models.forEach { add(it) }
        return snapshot()
    }

    /** 错误码归属计数：供注记层按码排查是桅高、帆面还是角度出界。 */
    fun countOf(code: Int): Int {
        return errorCodes[code] ?: 0
    }

    /** 低余量占比：告急条目占有效条目的比例；无有效条目返回零。 */
    fun lowMarginRatio(): Double {
        if (valid == 0) return 0.0
        return lowMargin.toDouble() / valid
    }

    /** 非法占比：出错条目占总数的比例；空批返回零。 */
    fun invalidRatio(): Double {
        if (total == 0) return 0.0
        return invalid.toDouble() / total
    }
}

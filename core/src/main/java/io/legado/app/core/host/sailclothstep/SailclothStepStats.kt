package io.legado.app.core.host.sailclothstep

/**
 * 风阶分布汇总：统计一批落阶结果的档次数、众数档、风速极值与边界 / 跳变情况。
 * 适用条件：只统计已产出的 [SailclothStepModel]；非法读数计入 invalid，
 * 不参与风速均值与档次数分布。
 */
data class SailclothStepStatsSnapshot(
    val totalCount: Int,
    val validCount: Int,
    val invalidCount: Int,
    val countPerBand: List<Int>,
    val dominantBandIndex: Int,
    val dominantBandName: String,
    val averageSpeed: Double,
    val minSpeed: Double,
    val maxSpeed: Double,
    val boundaryCount: Int,
    val transitionCount: Int
)

/** 累加器：五档计数固定为长度 5 的列表，空批各档为零。 */
class SailclothStepStats {

    private var total: Int = 0
    private var valid: Int = 0
    private var invalid: Int = 0
    private val bandCounts = IntArray(5)
    private var speedSum: Double = 0.0
    private var speedMin: Double = Double.POSITIVE_INFINITY
    private var speedMax: Double = Double.NEGATIVE_INFINITY
    private var boundary: Int = 0

    /** 喂入一条落阶模型；合法条目按档序号累加计数与风速，边界读数单独计数。 */
    fun add(model: SailclothStepModel) {
        total += 1
        if (model.isValid) {
            valid += 1
            if (model.bandIndex in 0..4) bandCounts[model.bandIndex] += 1
            speedSum += model.windSpeed
            if (model.windSpeed < speedMin) speedMin = model.windSpeed
            if (model.windSpeed > speedMax) speedMax = model.windSpeed
            if (model.isBoundary) boundary += 1
        } else {
            invalid += 1
        }
    }

    /** 取快照：空批时众数档记 -1，均值与极值回零，不暴露无穷大。 */
    fun snapshot(host: SailclothStepHost, models: List<SailclothStepModel>): SailclothStepStatsSnapshot {
        val avgSpeed = if (valid == 0) 0.0 else speedSum / valid
        val minSpeed = if (valid == 0) 0.0 else speedMin
        val maxSpeed = if (valid == 0) 0.0 else speedMax
        // 众数档取计数最大者；并列时取序号靠前者，保证结果确定可复现。
        var dominant = -1
        var dominantCount = 0
        bandCounts.forEachIndexed { index, count ->
            if (count > dominantCount) {
                dominantCount = count
                dominant = index
            }
        }
        return SailclothStepStatsSnapshot(
            totalCount = total,
            validCount = valid,
            invalidCount = invalid,
            countPerBand = bandCounts.toList(),
            dominantBandIndex = dominant,
            dominantBandName = if (dominant >= 0) host.bandNameOf(dominant) else "未归类",
            averageSpeed = avgSpeed,
            minSpeed = minSpeed,
            maxSpeed = maxSpeed,
            boundaryCount = boundary,
            transitionCount = host.countTransitions(models)
        )
    }

    /** 清空累加状态；复用实例前调用，避免两批分布串味。 */
    fun reset() {
        total = 0
        valid = 0
        invalid = 0
        bandCounts.fill(0)
        speedSum = 0.0
        speedMin = Double.POSITIVE_INFINITY
        speedMax = Double.NEGATIVE_INFINITY
        boundary = 0
    }

    /** 便捷批量入口：喂入整批落阶结果并返回快照。 */
    fun collect(models: List<SailclothStepModel>, host: SailclothStepHost): SailclothStepStatsSnapshot {
        models.forEach { add(it) }
        return snapshot(host, models)
    }

    /** 有效占比：合法读数占总数比例；空批返回零。 */
    fun validRatio(): Double {
        if (total == 0) return 0.0
        return valid.toDouble() / total
    }

    /** 狂风档条数：供告警层统计需要避险的读数有多少。 */
    fun stormCount(): Int {
        return bandCounts[SailclothStepModel.BAND_STORM]
    }

    /** 指定档条数：越界序号返回零。 */
    fun countOfBand(index: Int): Int {
        return if (index in 0..4) bandCounts[index] else 0
    }

    /** 合法读数条数直取：供展示层单独渲染有效样本数。 */
    fun validCount(): Int = valid

    /** 非法读数条数直取：供排查坏读数来源。 */
    fun invalidCount(): Int = invalid

    /** 软风档条数：低速样本计数，与狂风档对照看风场两端分布。 */
    fun calmCount(): Int = bandCounts[SailclothStepModel.BAND_CALM]
}

package io.legado.app.core.host.guqinslabform

/**
 * 形制分布汇总：统计一批推算结果的通过 / 降级 / 失败条数与面积容积极值。
 * 适用条件：只累加已产出的 [GuqinslabFormMeasure]；空批返回全零快照，占比在总数为零时记零，避免除零。
 */
data class GuqinslabFormStatsSnapshot(
    val totalCount: Int,
    val readyCount: Int,
    val degradedCount: Int,
    val failedCount: Int,
    val areaSum: Double,
    val volumeSum: Double,
    val stringLengthSum: Double,
    val maxArea: Double,
    val minArea: Double,
    val averageArea: Double,
    val okRatio: Double,
    val countByErrorCode: Map<Int, Int>,
    val dominantErrorCode: Int,
    val note: String
)

/** 累加器：按错误码计数；字典 key 为码，便于持久化与对照。 */
class GuqinslabFormStats {

    private var total: Int = 0
    private var ready: Int = 0
    private var degraded: Int = 0
    private var failed: Int = 0
    private var areaSum: Double = 0.0
    private var volumeSum: Double = 0.0
    private var stringSum: Double = 0.0
    private var maxArea: Double = 0.0
    private var minArea: Double = 0.0
    private val errorCounts = HashMap<Int, Int>()

    /** 喂入一条结果：按错误码分流；通过条目才把数值累加进面积容积总量。 */
    fun add(measure: GuqinslabFormMeasure, isDegraded: Boolean = false) {
        total += 1
        errorCounts[measure.errorCode] = (errorCounts[measure.errorCode] ?: 0) + 1
        when {
            measure.isOk && isDegraded -> this.degraded += 1
            measure.isOk -> ready += 1
            else -> failed += 1
        }
        if (measure.isOk) {
            areaSum += measure.panelAreaCm2
            volumeSum += measure.cavityVolumeCm3
            stringSum += measure.effectiveStringLengthCm
            if (total == 1 || measure.panelAreaCm2 > maxArea) maxArea = measure.panelAreaCm2
            if (total == 1 || measure.panelAreaCm2 < minArea) minArea = measure.panelAreaCm2
        }
    }

    /** 取快照：通过率 =（通过 + 降级）/ 总数；众数错误码取计数最高者，并列取码小者。 */
    fun snapshot(): GuqinslabFormStatsSnapshot {
        val pass = ready + degraded
        val ratio = if (total == 0) 0.0 else pass.toDouble() / total
        val average = if (total == 0) 0.0 else areaSum / total
        var dominantCode = 0
        var dominantCount = 0
        errorCounts.forEach { (code, count) ->
            if (count > dominantCount || (count == dominantCount && code < dominantCode)) {
                dominantCount = count
                dominantCode = code
            }
        }
        val note = when {
            total == 0 -> "无形制条目"
            failed == 0 -> "全部条目可推算"
            else -> "含 ${failed} 条失败条目"
        }
        return GuqinslabFormStatsSnapshot(
            totalCount = total,
            readyCount = ready,
            degradedCount = degraded,
            failedCount = failed,
            areaSum = areaSum,
            volumeSum = volumeSum,
            stringLengthSum = stringSum,
            maxArea = maxArea,
            minArea = minArea,
            averageArea = average,
            okRatio = ratio,
            countByErrorCode = errorCounts.toMap(),
            dominantErrorCode = dominantCode,
            note = note
        )
    }

    /** 清空累加状态；复用实例前调用，保证幂等计数不串批。 */
    fun reset() {
        total = 0
        ready = 0
        degraded = 0
        failed = 0
        areaSum = 0.0
        volumeSum = 0.0
        stringSum = 0.0
        maxArea = 0.0
        minArea = 0.0
        errorCounts.clear()
    }

    /** 便捷批量入口：喂入整批结果并返回快照。 */
    fun collect(measures: List<GuqinslabFormMeasure>): GuqinslabFormStatsSnapshot {
        measures.forEach { add(it) }
        return snapshot()
    }

    /** 指定错误码条数：未出现返回零。 */
    fun countOf(errorCode: Int): Int = errorCounts[errorCode] ?: 0

    /** 指定错误码占比：空批返回零，防除零。 */
    fun ratioOf(errorCode: Int): Double {
        if (total == 0) return 0.0
        return countOf(errorCode).toDouble() / total
    }

    /** 失败条目条数直取：供表单层统计需返工的琴材数。 */
    fun failedCount(): Int = failed

    /** 是否全批通过：没有一条失败时返回真，供展示层切换空态与告警版式。 */
    fun isAllPass(): Boolean = total > 0 && failed == 0

    /** 面积均值直取：空批记零。 */
    fun averageArea(): Double = if (total == 0) 0.0 else areaSum / total

    companion object {
        /** 空统计：全零空表，与空批快照口径一致。 */
        val Empty: GuqinslabFormStatsSnapshot = GuqinslabFormStatsSnapshot(
            totalCount = 0,
            readyCount = 0,
            degradedCount = 0,
            failedCount = 0,
            areaSum = 0.0,
            volumeSum = 0.0,
            stringLengthSum = 0.0,
            maxArea = 0.0,
            minArea = 0.0,
            averageArea = 0.0,
            okRatio = 0.0,
            countByErrorCode = emptyMap(),
            dominantErrorCode = 0,
            note = "无形制条目"
        )
    }
}

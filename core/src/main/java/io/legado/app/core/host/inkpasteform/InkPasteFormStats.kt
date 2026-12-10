package io.legado.app.core.host.inkpasteform

/**
 * 印泥盒身形制注记——累计层。
 * 职责：批量跑盒样时累计合格/越界数量、总容泥量、最大可钤次数，给台账出一份摘要。
 * 为什么自存快照而不是暴露内部可变字段：调用方拿到摘要后看不到累计器，避免外部改账。
 */

/**
 * 形制统计摘要。
 * 全部数值为累计快照；[okCalls] 与 [errCalls] 之和恒等于 [totalCalls]，便于对账。
 */
data class InkPasteFormStatsModel(
    val totalCalls: Int,
    val okCalls: Int,
    val errCalls: Int,
    val totalCapacityMl: Double,
    val maxStamps: Long,
    val minCapacityMl: Double,
    val avgCapacityMl: Double,
    val lastCode: Int,
    val errByCode: Map<Int, Int>,
)

/** 形制累计器：逐条 record 入账，snapshot 取当前快照。 */
class InkPasteFormStats {

    private var totalCalls: Int = 0
    private var okCalls: Int = 0
    private var errCalls: Int = 0
    private var totalCapacityMl: Double = 0.0
    private var maxStamps: Long = 0L
    private var minCapacityMl: Double = 0.0
    private var maxCapacityMl: Double = 0.0
    private var lastCode: Int = -1
    /** 合格样密封面宽留档，供厚边分布统计；只存合格样。 */
    private val okRimWidths: MutableList<Double> = mutableListOf()
    /** 错误码分档计数：台账要看出越界主要卡在尺寸还是盖身配合，单独留一张小账。 */
    private val errByCode: MutableMap<Int, Int> = mutableMapOf()

    /**
     * 入账一条形制结果。
     * 只累加合格样的容泥量与可钤次数：越界样派生量是安全缺省，混进平均会拉偏台账。
     */
    fun record(model: InkPasteFormModel) {
        totalCalls += 1
        lastCode = model.code
        if (model.code == FormCode.OK) {
            okCalls += 1
            totalCapacityMl += model.capacityMl
            // 最大可钤次数只升不降，取历次合格样的峰值。
            if (model.stamps > maxStamps) {
                maxStamps = model.stamps
            }
            // 最小容量只降不升；首条合格样直接落为初值。
            if (minCapacityMl <= 0.0 || model.capacityMl < minCapacityMl) {
                minCapacityMl = model.capacityMl
            }
            // 最大容量只升不降，与最小值配成容量极差。
            if (model.capacityMl > maxCapacityMl) {
                maxCapacityMl = model.capacityMl
            }
            okRimWidths.add(model.rimWidthMm)
        } else {
            errCalls += 1
            // 同一错误码累计一次，便于台账按码定位问题尺寸。
            errByCode[model.code] = (errByCode[model.code] ?: 0) + 1
        }
    }

    /**
     * 取当前快照。
     * 均值分母用合格条数：没有合格样时均值记 0，避免除零；不把越界样摊进单样均值。
     */
    fun snapshot(): InkPasteFormStatsModel {
        val avg = if (okCalls > 0) totalCapacityMl / okCalls else 0.0
        return InkPasteFormStatsModel(
            totalCalls = totalCalls,
            okCalls = okCalls,
            errCalls = errCalls,
            totalCapacityMl = totalCapacityMl,
            maxStamps = maxStamps,
            minCapacityMl = minCapacityMl,
            avgCapacityMl = avg,
            lastCode = lastCode,
            errByCode = errByCode.toMap(),
        )
    }

    /** 合格占比（0–1），无入账时记 0，供台账画合格率曲线。 */
    fun okRatio(): Double {
        return if (totalCalls > 0) okCalls.toDouble() / totalCalls else 0.0
    }

    /** 密封面宽不低于阈值的合格样只数，供台账看盖沿厚薄分布。 */
    fun boxesWithRimAtLeast(thresholdMm: Double): Int {
        var count = 0
        // 只数合格样：越界样密封面宽是占位值，不参与厚边统计。
        for (entry in okRimWidths) {
            if (entry >= thresholdMm) count += 1
        }
        return count
    }

    /** 合格样容量极差（最大减最小），无合格样记 0。 */
    fun capacitySpread(): Double {
        if (okCalls == 0) return 0.0
        return maxCapacityMl - minCapacityMl
    }

    /** 清空累计：换一批盒样重跑前调用，保证两批数据不串账。 */
    fun reset() {
        totalCalls = 0
        okCalls = 0
        errCalls = 0
        totalCapacityMl = 0.0
        maxStamps = 0L
        minCapacityMl = 0.0
        maxCapacityMl = 0.0
        lastCode = -1
        okRimWidths.clear()
        errByCode.clear()
    }
}

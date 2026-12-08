package io.legado.app.core.host.hoopbindstep

/** 分阶统计结果：各阶命中次数、已推进到的最高阶、边界间距参考值。 */
data class HoopStageStats(
    val stageCounts: Map<HoopStage, Int>,
    val furthestStage: HoopStage,
    val boundaryGap12: Double,
    val boundaryGap23: Double,
    val boundaryGap34: Double,
    val boundaryGap45: Double,
    val totalValid: Int,
)

/**
 * 分阶统计器。
 * 为什么统计独立成类：Host 只回答“这一箍落哪阶”，Stats 负责把一批工序记录汇总成
 * 进度分布；两职责分开后，落阶规则改动不会牵动汇总口径。
 */
class HoopBindStepStats {

    /**
     * 汇总一批落阶结果。
     * 失败记录不计入各阶计数，但 totalValid 只数成功项；furthestStage 取成功记录里
     * 序号最大的一阶，空表时回退首阶，保证返回值非空。
     */
    fun summarize(results: List<HoopStageResult>): HoopStageStats {
        val counts = mutableMapOf<HoopStage, Int>()
        for (stage in HoopStage.values()) {
            counts[stage] = 0
        }
        var valid = 0
        var furthest = HoopStage.SELECT_BOARD
        for (item in results) {
            if (item.errorCode != HoopStageCode.OK) {
                continue
            }
            valid += 1
            counts[item.stage] = (counts[item.stage] ?: 0) + 1
            if (item.stage.order > furthest.order) {
                furthest = item.stage
            }
        }

        return HoopStageStats(
            stageCounts = counts,
            furthestStage = furthest,
            boundaryGap12 = HoopStageBoundaries.B2 - HoopStageBoundaries.B1,
            boundaryGap23 = HoopStageBoundaries.B3 - HoopStageBoundaries.B2,
            boundaryGap34 = HoopStageBoundaries.B4 - HoopStageBoundaries.B3,
            boundaryGap45 = 1.0 - HoopStageBoundaries.B4,
            totalValid = valid,
        )
    }

    /**
     * 计算两道相邻边界之间的桶高跨度（厘米）。
     * 入参总高非法时回退 0.0：跨度依赖总高，总高不成立就不给参考值。
     */
    fun boundarySpanCm(totalHeightCm: Double, upper: Double, lower: Double): Double {
        if (!isFinite(totalHeightCm) || totalHeightCm <= 0.0) {
            return 0.0
        }
        if (!isFinite(upper) || !isFinite(lower)) {
            return 0.0
        }
        val gap = upper - lower
        if (gap < 0.0) {
            return 0.0
        }
        return gap * totalHeightCm
    }

    /**
     * 四道边界距桶底的实际高度（厘米）。
     * 总高非法时回退全零表：与 Host 的箍位表口径一致，不给悬空参考值。
     */
    fun boundaryHeightsCm(totalHeightCm: Double): List<Double> {
        if (!isFinite(totalHeightCm) || totalHeightCm <= 0.0) {
            return listOf(0.0, 0.0, 0.0, 0.0)
        }
        return listOf(
            HoopStageBoundaries.B1 * totalHeightCm,
            HoopStageBoundaries.B2 * totalHeightCm,
            HoopStageBoundaries.B3 * totalHeightCm,
            HoopStageBoundaries.B4 * totalHeightCm,
        )
    }

    /** 各阶在桶高方向的中位比例：用于估算该阶工序完成到一半的位置。 */
    fun stageMidpointRatio(stage: HoopStage): Double {
        return when (stage) {
            HoopStage.SELECT_BOARD -> HoopStageBoundaries.B1 / 2.0
            HoopStage.PLANE_ARC -> (HoopStageBoundaries.B1 + HoopStageBoundaries.B2) / 2.0
            HoopStage.JOIN_BODY -> (HoopStageBoundaries.B2 + HoopStageBoundaries.B3) / 2.0
            HoopStage.PUT_HOOP -> (HoopStageBoundaries.B3 + HoopStageBoundaries.B4) / 2.0
            HoopStage.TEST_LEAK -> (HoopStageBoundaries.B4 + 1.0) / 2.0
        }
    }

    /** 各阶对应压上的箍道数：备料与试漏不压箍，中段三阶各记一道参考箍。 */
    fun hoopBandsForStage(stage: HoopStage): Int {
        return when (stage) {
            HoopStage.SELECT_BOARD -> 0
            HoopStage.PLANE_ARC -> 1
            HoopStage.JOIN_BODY -> 1
            HoopStage.PUT_HOOP -> 1
            HoopStage.TEST_LEAK -> 0
        }
    }

    /** 生成一句落阶说明：成功给工序名与比例，失败给落码原因。 */
    fun describe(result: HoopStageResult): String {
        return if (result.errorCode == HoopStageCode.OK) {
            "${result.stage.label} · 比例 ${String.format("%.2f", result.ratio)}"
        } else {
            "分阶失败：${result.message}"
        }
    }

    /** 全阶文案清单：按工序序号排列，供界面或日志顺序展示。 */
    fun allStageLabels(): List<String> {
        return HoopStage.values().map { it.label }
    }

    /** 一批落阶记录的平均高度占比：只统计成功项，失败记录不拉低均值。 */
    fun averageRatio(results: List<HoopStageResult>): Double {
        var total = 0.0
        var valid = 0
        for (item in results) {
            if (item.errorCode == HoopStageCode.OK) {
                total += item.ratio
                valid += 1
            }
        }
        return safeDivide(total, valid.toDouble())
    }

    /** 工序推进率：最远阶序号除以总阶数 5，给进度一个 0..1 的参考量。 */
    fun advanceRate(results: List<HoopStageResult>): Double {
        val summary = summarize(results)
        return summary.furthestStage.order / HoopStage.values().size.toDouble()
    }

    /** 统计某一阶在一批记录中的命中次数；未命中回退 0。 */
    fun countForStage(results: List<HoopStageResult>, stage: HoopStage): Int {
        var count = 0
        for (item in results) {
            if (item.errorCode == HoopStageCode.OK && item.stage == stage) {
                count += 1
            }
        }
        return count
    }

    /** 四道边界比例清单：按自底向上顺序返回，供界面刻度与日志对照。 */
    fun boundaryList(): List<Double> {
        return listOf(
            HoopStageBoundaries.B1,
            HoopStageBoundaries.B2,
            HoopStageBoundaries.B3,
            HoopStageBoundaries.B4,
        )
    }

    /** 取某一阶的序号与文案拼串：日志留痕时一眼可读。 */
    fun stageOrderLabel(stage: HoopStage): String {
        return "${stage.order}.${stage.label}"
    }

    /** 安全除法：分母非正回退 0.0，统计环节禁止除零。 */
    private fun safeDivide(numerator: Double, denominator: Double): Double {
        if (denominator.isNaN() || denominator.isInfinite() || denominator <= 0.0) {
            return 0.0
        }
        return numerator / denominator
    }

    /** 有限性判定：NaN 与无穷均视为非法。 */
    private fun isFinite(value: Double): Boolean {
        return !value.isNaN() && !value.isInfinite()
    }
}

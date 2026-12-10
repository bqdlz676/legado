package io.legado.app.core.host.cocoonboilstep

/**
 * 煮茧分阶判定入口。
 *
 * 边界归属写死为高阶（达到下限即进入该档）：25.0 → 煮茧，70.0 → 索绪，
 * 90.0 → 缫丝，100.0 → 络丝。理由：煮茧产线按"汤温达到下道工序下限就转段"
 * 组织，边界样本若归低阶，会被误判为尚未转段，与车间实际操作相反；归高阶
 * 可避免上下两档重复计数。实现上用左闭右开区间 [下边界, 上边界) 表达。
 */
object CocoonBoilHost {

    /**
     * 单样本落阶。
     * @return 阶下标 0..4；非数值返回 -1，由批次汇总记为无效样本。
     */
    fun classify(temperature: Double): Int {
        if (temperature.isNaN() || temperature.isInfinite()) return -1

        return when {
            temperature < CocoonBoilModel.EDGE_SELECT -> 0
            temperature < CocoonBoilModel.EDGE_BOIL -> 1
            temperature < CocoonBoilModel.EDGE_GROPE -> 2
            temperature < CocoonBoilModel.EDGE_REEL -> 3
            else -> 4
        }
    }

    /**
     * 批次汇总：逐样本落阶并按五阶计数，附占比与冷暖极值。
     *
     * 为什么无效样本单独计数而不是整批发错：一批中混入个别异常采样是常态，
     * 整批丢弃会丢掉其余有效数据；单独记 invalidCount，调用方可自行决定是否
     * 重采。只有整批为空或全部无效时才返回错误码。
     */
    fun summarize(model: CocoonBoilModel): CocoonBoilStats {
        if (model.isEmpty()) {
            return CocoonBoilStats.empty(
                CocoonBoilStats.ERR_EMPTY,
                "批次没有温度样本",
                invalid = 0,
                total = 0
            )
        }

        val counts = IntArray(CocoonBoilModel.STAGE_COUNT)
        val validTemps = mutableListOf<Double>()
        var invalid = 0

        for (temp in model.temperatures) {
            val stage = classify(temp)
            if (stage < 0) {
                invalid += 1
            } else {
                counts[stage] += 1
                validTemps.add(temp)
            }
        }

        val total = validTemps.size
        if (total == 0) {
            return CocoonBoilStats.empty(
                CocoonBoilStats.ERR_NON_FINITE,
                "整批样本均为非数值，无有效落阶",
                invalid = invalid,
                total = 0
            )
        }

        val fractionBase = total.toDouble()
        val stages = CocoonBoilModel.STAGE_NAMES.mapIndexed { i, name ->
            CocoonBoilStageCount(
                stageIndex = i,
                stageName = name,
                count = counts[i],
                fraction = counts[i] / fractionBase,
                advice = CocoonBoilModel.STAGE_ADVICE[i]
            )
        }

        val sampleTotal = total + invalid
        val warmest = validTemps.maxOrNull() ?: Double.NaN
        val coldest = validTemps.minOrNull() ?: Double.NaN
        val dominant = dominantStage(counts)
        val stable = counts.count { it > 0 } <= 1
        val drift = if (validTemps.isEmpty()) Double.NaN else warmest - coldest
        val boundary = boundaryCount(model.temperatures)

        return CocoonBoilStats(
            stages = stages,
            total = total,
            invalidCount = invalid,
            invalidRatio = invalid.toDouble() / sampleTotal,
            warmest = warmest,
            coldest = coldest,
            dominantStageIndex = dominant,
            isStable = stable,
            drift = drift,
            boundaryCount = boundary,
            errorCode = CocoonBoilStats.OK,
            note = "落阶汇总完成"
        )
    }

    /** 带阶名的落阶结果：下标与阶名成对返回，供日志逐条展示。 */
    fun classifyWithLabel(temperature: Double): Pair<Int, String> {
        val stage = classify(temperature)
        return stage to stageName(stage)
    }

    /** 指定阶的命中条数；越界下标返回 0。 */
    fun countStage(stats: CocoonBoilStats, stageIndex: Int): Int {
        if (stageIndex < 0 || stageIndex >= stats.stages.size) return 0
        return stats.stages[stageIndex].count
    }

    /** 有效样本冷暖极值中点（最高温与最低温的均值）；无有效样本记 NaN。 */
    fun averageTemp(stats: CocoonBoilStats): Double {
        if (stats.total == 0) return Double.NaN
        return (stats.warmest + stats.coldest) / 2.0
    }

    /** 阶名与提示的对照表，供设置页整表渲染。 */
    fun stageAdviceTable(): List<Pair<String, String>> =
        CocoonBoilModel.STAGE_NAMES.zip(CocoonBoilModel.STAGE_ADVICE)

    /** 全部阶名清单，顺序固定。 */
    fun stageNames(): List<String> = CocoonBoilModel.STAGE_NAMES

    /** 主落阶阶名；无有效样本返回 "未知阶"。 */
    fun dominantName(stats: CocoonBoilStats): String =
        stageName(stats.dominantStageIndex)

    /** 阶名到命中条数的对照表，供表格直接渲染。 */
    fun stageCountMap(stats: CocoonBoilStats): Map<String, Int> =
        stats.stages.associate { it.stageName to it.count }

    /** 指定阶的样本温度列表；越界阶返回空表。 */
    fun samplesAtStage(temperatures: List<Double>, stageIndex: Int): List<Double> =
        temperatures.filter { classify(it) == stageIndex }

    /** 批次是否跨越多阶；单阶稳定返回 false。 */
    fun spansMultipleStages(stats: CocoonBoilStats): Boolean =
        !stats.isStable && stats.hasValidSample

    /** 阶温区文案整表：阶名、区间、提示三列并列。 */
    fun stageTable(): List<Triple<String, String, String>> =
        CocoonBoilModel.STAGE_NAMES.mapIndexed { index, name ->
            Triple(name, stageRangeLabel(index), stageAdvice(index))
        }

    /** 批次无效样本温度列表；供重采清单使用。 */
    fun invalidTemperatures(temperatures: List<Double>): List<Double> =
        temperatures.filter { classify(it) < 0 }

    /** 批次有效样本温度列表；与无效列表互补，二者之和等于原序列。 */
    fun validTemperatures(temperatures: List<Double>): List<Double> =
        temperatures.filter { classify(it) >= 0 }

    /** 单样本落阶文案：阶名加区间，供采样点悬浮提示。 */
    fun describeSample(temperature: Double): String {
        val (stage, name) = classifyWithLabel(temperature)
        if (stage < 0) return "无效温度"
        return "$name（${stageRangeLabel(stage)}）"
    }

    /** 下标是否为合法阶；越界与 -1 均返回 false。 */
    fun isValidStage(index: Int): Boolean =
        index in 0 until CocoonBoilModel.STAGE_COUNT

    /** 批次有效样本占比；空批记 0。 */
    fun validRatio(stats: CocoonBoilStats): Double {
        if (stats.sampleTotal == 0) return 0.0
        return stats.total.toDouble() / stats.sampleTotal
    }

    /** 全量落阶：返回每个样本的阶下标，无效样本记 -1。 */
    fun classifyAll(temperatures: List<Double>): List<Int> =
        temperatures.map { classify(it) }

    /** 命中最多的阶；并列取下标靠前者；全空返回 -1。 */
    private fun dominantStage(counts: IntArray): Int {
        var best = -1
        var bestCount = 0
        counts.forEachIndexed { index, count ->
            if (count > bestCount) {
                best = index
                bestCount = count
            }
        }
        return best
    }

    /** 阶温区文案：开口端用 "以上" / "以下" 表达，避免无穷值直接上屏。 */
    fun stageRangeLabel(index: Int): String {
        val range = stageRange(index)
        val low = range.first
        val high = range.second
        return when (index) {
            0 -> "低于 ${high}°C"
            4 -> "${low}°C 以上"
            else -> "[${low}°C, ${high}°C)"
        }
    }

    /** 四档边界清单，供界面绘制温区刻度。 */
    fun boundaryList(): List<Double> = CocoonBoilModel.EDGES

    /** 边界样本计数：恰好落在四档边界上的样本个数。 */
    fun boundaryCount(temperatures: List<Double>): Int =
        temperatures.count { isBoundary(it) }

    /** 按温度取阶工艺提示；无效温度返回空串。 */
    fun adviceForTemp(temperature: Double): String {
        val stage = classify(temperature)
        return stageAdvice(stage)
    }

    /**
     * 阶名反查：供日志与测试按下标取名。
     * 越界下标返回 "未知阶"，不抛异常。
     */
    fun stageName(index: Int): String {
        if (index < 0 || index >= CocoonBoilModel.STAGE_NAMES.size) return "未知阶"
        return CocoonBoilModel.STAGE_NAMES[index]
    }

    /** 阶工艺提示反查，越界返回空串。 */
    fun stageAdvice(index: Int): String {
        if (index < 0 || index >= CocoonBoilModel.STAGE_ADVICE.size) return ""
        return CocoonBoilModel.STAGE_ADVICE[index]
    }

    /**
     * 阶温区返回：左闭右开，开口端用无穷值表示。
     * 为什么给区间而不是单点：落阶判定的依据是温区，界面画温条时需要上下界。
     */
    fun stageRange(index: Int): Pair<Double, Double> = when (index) {
        0 -> Double.NEGATIVE_INFINITY to CocoonBoilModel.EDGE_SELECT
        1 -> CocoonBoilModel.EDGE_SELECT to CocoonBoilModel.EDGE_BOIL
        2 -> CocoonBoilModel.EDGE_BOIL to CocoonBoilModel.EDGE_GROPE
        3 -> CocoonBoilModel.EDGE_GROPE to CocoonBoilModel.EDGE_REEL
        4 -> CocoonBoilModel.EDGE_WIND to Double.POSITIVE_INFINITY
        else -> Double.NaN to Double.NaN
    }

    /** 判断温度是否恰好落在任一阶边界上；边界样本归高阶，需单独标注。 */
    fun isBoundary(temperature: Double): Boolean =
        temperature == CocoonBoilModel.EDGE_SELECT ||
            temperature == CocoonBoilModel.EDGE_BOIL ||
            temperature == CocoonBoilModel.EDGE_GROPE ||
            temperature == CocoonBoilModel.EDGE_REEL
}

package io.legado.app.core.host.kilnfirestep

// 宿主层：边界校验 + 落阶判定 + 序列归并，纯函数输出四态状态。
// 为什么判定用链式 when 而不是区间表：等值归属要写死在比较符里，链式 < 天然左闭右开，
// 落在边界上的温度归入以该边界为起点的下一段，不靠浮点容差。

/** 默认四道边界：低温→中温 300，中温→高温 800，高温→还原 1050，还原→冷却 1280。 */
private val DEFAULT_BOUNDARIES: List<Double> = listOf(300.0, 800.0, 1050.0, 1280.0)

/** 边界应有数量：五段需要四道分界。 */
private const val BOUNDARY_COUNT: Int = 4

/** 火候宿主：入口收 Spec 与样本序列，出口回 sealed 状态。 */
class KilnfireStepHost {

    /** 取默认边界构造 Spec，调用方不传边界时走这套常规烧成曲线。 */
    fun defaultSpec(): KilnfireStepSpec = KilnfireStepSpec(DEFAULT_BOUNDARIES)

    /** 便捷重载：用默认边界判单个温度，返回阶段枚举。 */
    fun classify(temperature: Double): KilnfireStage {
        return stageOf(temperature, DEFAULT_BOUNDARIES)
    }

    /**
     * 落阶判定（左闭右开，等值归属写死）：
     * t < b0 低温；b0 ≤ t < b1 中温；b1 ≤ t < b2 高温；b2 ≤ t < b3 还原；t ≥ b3 冷却。
     * 适用条件：边界已校验为有限且不降序；样本温度为有限值。
     */
    fun stageOf(temperature: Double, boundaries: List<Double>): KilnfireStage = when {
        temperature < boundaries[0] -> KilnfireStage.LOW
        temperature < boundaries[1] -> KilnfireStage.MID
        temperature < boundaries[2] -> KilnfireStage.HIGH
        temperature < boundaries[3] -> KilnfireStage.REDUCTION
        else -> KilnfireStage.COOLING
    }

    /** 便捷重载：默认边界 + 样本序列一次归并。 */
    fun evaluate(samples: List<Double>): KilnfireStepState {
        return evaluate(KilnfireStepSpec(DEFAULT_BOUNDARIES), samples)
    }

    /**
     * 主入口：先校边界（空→数量→有限性→顺序），再校样本，最后归并序列。
     * 校验靠前先命中：边界没修好之前不看样本，避免两类错误互相掩盖。
     */
    fun evaluate(spec: KilnfireStepSpec, samples: List<Double>): KilnfireStepState {
        val boundaries = spec.boundaries

        // 空态判据：边界列表本身为空，没有分段依据。
        if (boundaries.isEmpty()) {
            return KilnfireStepState.Empty
        }

        // 数量校验：五段必须四道边界，多一道少一道都无法对齐下标。
        if (boundaries.size != BOUNDARY_COUNT) {
            return KilnfireStepState.Failed(
                KilnfireStepCode.BAD_BOUNDARY,
                "边界数量应为 $BOUNDARY_COUNT，实际 ${boundaries.size}"
            )
        }

        // 有限性校验：NaN 与无穷不能参与大小比较。
        for (b in boundaries) {
            if (!b.isFinite()) {
                return KilnfireStepState.Failed(KilnfireStepCode.BAD_BOUNDARY, "边界含非有限数值")
            }
        }

        // 顺序校验：边界必须不降序；倒挂时段区间为空甚至反向，落阶无意义。
        for (i in 0 until boundaries.size - 1) {
            if (boundaries[i + 1] < boundaries[i]) {
                return KilnfireStepState.Failed(KilnfireStepCode.BAD_ORDER, "边界顺序倒挂")
            }
        }

        // 空态判据：没有温度样本可归并。
        if (samples.isEmpty()) {
            return KilnfireStepState.Empty
        }

        // 样本有限性校验：坏样本整条序列作废，回传 BAD_SAMPLE。
        for (t in samples) {
            if (!t.isFinite()) {
                return KilnfireStepState.Failed(KilnfireStepCode.BAD_SAMPLE, "样本含非有限数值")
            }
        }

        val stats = merge(boundaries, samples)

        // 相邻边界相等形成零时长段：不拦，降级提示该段退化。
        val note = equalBoundaryNote(boundaries)
        if (note.isEmpty()) {
            return KilnfireStepState.Ready(stats)
        }
        return KilnfireStepState.Degraded(stats, note)
    }

    /** 序列归并：逐点落阶、累计五段计数与占比、统计切换、折返、温区跨度与越界。 */
    private fun merge(boundaries: List<Double>, samples: List<Double>): KilnfireStepStats {
        val stages = samples.map { stageOf(it, boundaries) }
        var countLow = 0
        var countMid = 0
        var countHigh = 0
        var countReduction = 0
        var countCooling = 0
        var transitions = 0
        var outOfRange = 0
        var minTemp = samples[0]
        var maxTemp = samples[0]

        for (index in stages.indices) {
            val stage = stages[index]
            when (stage) {
                KilnfireStage.LOW -> countLow += 1
                KilnfireStage.MID -> countMid += 1
                KilnfireStage.HIGH -> countHigh += 1
                KilnfireStage.REDUCTION -> countReduction += 1
                KilnfireStage.COOLING -> countCooling += 1
            }
            if (index > 0 && stage.index != stages[index - 1].index) {
                transitions += 1
            }
            val t = samples[index]
            if (t < boundaries[0] || t > boundaries[3]) {
                outOfRange += 1
            }
            if (t < minTemp) {
                minTemp = t
            }
            if (t > maxTemp) {
                maxTemp = t
            }
        }

        val total = samples.size
        // 占比按计数分摊：总数已校验非空，可安全相除；分母为零的极端路径不进本函数。
        val shareLow = countLow.toDouble() / total * 100.0
        val shareMid = countMid.toDouble() / total * 100.0
        val shareHigh = countHigh.toDouble() / total * 100.0
        val shareReduction = countReduction.toDouble() / total * 100.0
        val shareCooling = countCooling.toDouble() / total * 100.0

        val lastStage = stages[stages.size - 1]
        val firstStage = stages[0]
        // 连续段数 = 切换次数 + 一：单样本也是一段，不记零段。
        val runCount = transitions + 1
        val label = stages.joinToString("→") { it.label }

        // 走向按首末样本比较：持平见于恒温记录，升降温只看端点不看中间折返。
        val directionLabel = when {
            samples.last() > samples.first() -> "升温"
            samples.last() < samples.first() -> "降温"
            else -> "持平"
        }
        val reachedReduction = countReduction > 0
        val reachedCooling = countCooling > 0
        val reachedHigh = countHigh > 0

        // 段中点：低温段从零温到首道边界，其余取相邻边界中值，供温区标注对照。
        val lowMidpoint = boundaries[0] / 2.0
        val midMidpoint = (boundaries[0] + boundaries[1]) / 2.0
        val highMidpoint = (boundaries[1] + boundaries[2]) / 2.0
        val reductionMidpoint = (boundaries[2] + boundaries[3]) / 2.0

        // 平均温度：样本数已校验非空，可安全相除；首末温差只看两个端点。
        val averageTemp = samples.sumOf { it } / total
        val firstLastDelta = samples.last() - samples.first()
        val isAscending = firstLastDelta >= 0.0
        val boundaryTable = "b0=${boundaries[0]}, b1=${boundaries[1]}, b2=${boundaries[2]}, b3=${boundaries[3]}"
        val distinctStageCount = stages.distinct().size

        return KilnfireStepStats(
            code = KilnfireStepCode.READY,
            boundary1 = boundaries[0],
            boundary2 = boundaries[1],
            boundary3 = boundaries[2],
            boundary4 = boundaries[3],
            stageIndex = lastStage.index,
            stageName = lastStage.label,
            firstStageIndex = firstStage.index,
            sampleCount = total,
            countLow = countLow,
            countMid = countMid,
            countHigh = countHigh,
            countReduction = countReduction,
            countCooling = countCooling,
            shareLow = shareLow,
            shareMid = shareMid,
            shareHigh = shareHigh,
            shareReduction = shareReduction,
            shareCooling = shareCooling,
            transitionCount = transitions,
            runCount = runCount,
            minTemp = minTemp,
            maxTemp = maxTemp,
            tempSpan = maxTemp - minTemp,
            outOfRangeCount = outOfRange,
            sequenceLabel = label,
            directionLabel = directionLabel,
            reachedReduction = reachedReduction,
            reachedCooling = reachedCooling,
            highHoldCount = countHigh,
            lowMidpoint = lowMidpoint,
            midMidpoint = midMidpoint,
            highMidpoint = highMidpoint,
            reductionMidpoint = reductionMidpoint,
            averageTemp = averageTemp,
            firstLastDelta = firstLastDelta,
            boundaryTable = boundaryTable,
            distinctStageCount = distinctStageCount,
            reachedHigh = reachedHigh,
            isAscending = isAscending
        )
    }

    /** 相邻相等边界提示：哪一段被压成零时长，注明边界下标。 */
    private fun equalBoundaryNote(boundaries: List<Double>): String {
        val parts = mutableListOf<String>()
        for (i in 0 until boundaries.size - 1) {
            if (boundaries[i] == boundaries[i + 1]) {
                parts.add("第 ${i + 1} 与第 ${i + 2} 道边界相等，相邻段零时长")
            }
        }
        return parts.joinToString("；")
    }
}

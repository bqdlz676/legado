package io.legado.app.core.host.loomstep

/**
 * 烧成分段主机：把温度序列切进预热 / 氧化 / 还原 / 保温 / 冷却五段。
 *
 * 排版约定：
 * 1. 校验顺序先于计算：空序列 → 非有限值 → 温度下限；越界以错误码收口，不抛异常。
 * 2. 等值归属写死：边界温度归入右段（闭左下开右），200 归氧化、500 归还原、
 *    800 归保温、1000 归冷却；判定只沿温度轴，不看升降方向。
 * 3. 同计数的主段归下标较小者，保证重复解析结果一致，不依赖哈希序。
 * 4. 纯 JVM：无平台依赖与协程，时间由 nowMs 入参携带，不读系统时钟。
 */
class LoomStepHost {

    /**
     * 依据模型输入落段计数，返回三态之一；非法入参以错误码收口。
     * 为什么校验、落段与统计收口在本入口：空序列/非有限值/越下限只在此处按固定顺序拦下，
     * 边界归属与平局归左口径不向外放开，外部不就地改温度序列，保证同一序列重复解析结论一致。
     */
    fun resolve(model: LoomStepModel): LoomStepState {
        val temperatures = model.temperatures

        // 空序列先拦截：没有温度对象，五段计数与覆盖标志都无从建立。
        if (temperatures.isEmpty()) {
            val stats = LoomStepStats.Empty.copy(errorCode = LoomStepStats.CODE_EMPTY)
            return LoomStepState.Empty("温度序列为空：无对象可落段")
        }

        // 非有限值扫描：NaN 与无穷会污染比较与占比，先整段拦下并给出错误码。
        for (temp in temperatures) {
            if (!temp.isFinite()) {
                val stats = LoomStepStats.Empty.copy(errorCode = LoomStepStats.CODE_NONFINITE)
                return LoomStepState.Failed(stats, "温度含非有限值：temp=$temp")
            }
        }

        // 下限校验：低于绝对零度不成立，不把越界值混入段计数。
        for (temp in temperatures) {
            if (temp < LoomStepStats.MIN_TEMP) {
                val stats = LoomStepStats.Empty.copy(errorCode = LoomStepStats.CODE_OUTOFRANGE)
                return LoomStepState.Failed(stats, "温度低于绝对零度：temp=$temp")
            }
        }

        val stats = compute(temperatures)
        return LoomStepState.Ready(stats)
    }

    /**
     * 落段判定：温度沿固定边界档归入五段之一。
     *
     * 适用条件：入参已通过有限值与下限校验；边界值归右段是写死口径，
     * 上层不得再按左闭右开自行改判。
     */
    fun segmentOf(temp: Double): Int = when {
        temp < LoomStepStats.BOUNDARIES[0] -> 0
        temp < LoomStepStats.BOUNDARIES[1] -> 1
        temp < LoomStepStats.BOUNDARIES[2] -> 2
        temp < LoomStepStats.BOUNDARIES[3] -> 3
        else -> 4
    }

    /** 段名回查：下标越界时回退到末段名，避免调用方取空。 */
    fun labelOf(band: Int): String {
        val safe = band.coerceIn(0, LoomStepStats.BAND_COUNT - 1)
        return LoomStepStats.LABELS[safe]
    }

    /** 是否正落在某条段边界上：边界命中单独计数，便于核对等值归属口径。 */
    fun isOnBoundary(temp: Double): Boolean =
        LoomStepStats.BOUNDARIES.any { kotlin.math.abs(it - temp) <= BOUNDARY_EPSILON }

    /** 段下标是否合法：外部回查段名与温幅前先过这道闸，非法下标不取空。 */
    fun isValidBand(band: Int): Boolean =
        band in 0 until LoomStepStats.BAND_COUNT

    /** 温度直读段名：先落段再回查标签，判定与命名口径保持一致。 */
    fun segmentLabelOfTemp(temp: Double): String = labelOf(segmentOf(temp))

    /** 五段标签副本：外层展示用，回传副本避免内部标签表被改写。 */
    fun allLabels(): List<String> = LoomStepStats.LABELS.toList()

    /** 边界条数：段数减一，供核对边界命中表长度。 */
    fun boundaryCount(): Int = LoomStepStats.BOUNDARIES.size

    /** 段温幅：段内上界减下界；末段无上界，以固定窑顶温计幅。 */
    fun spanOf(band: Int): Double {
        val safe = band.coerceIn(0, LoomStepStats.BAND_COUNT - 1)
        if (safe == 0) return LoomStepStats.BOUNDARIES[0] - LoomStepStats.MIN_TEMP
        if (safe == LoomStepStats.BAND_COUNT - 1) return 800.0
        val lower = LoomStepStats.BOUNDARIES[safe - 1]
        val upper = LoomStepStats.BOUNDARIES[safe]
        return upper - lower
    }

    /** 多点序列的分段统计：计数、占比、覆盖、主段、游程、跨段跳变与极值。 */
    private fun compute(temperatures: List<Double>): LoomStepStats {
        val counts = IntArray(LoomStepStats.BAND_COUNT)
        val bandSum = DoubleArray(LoomStepStats.BAND_COUNT)
        val bandMax = DoubleArray(LoomStepStats.BAND_COUNT)
        val boundaryHits = IntArray(LoomStepStats.BOUNDARIES.size)
        val runBands = mutableListOf<Int>()
        val runLengths = mutableListOf<Int>()
        var minTemp = temperatures[0]
        var maxTemp = temperatures[0]
        var tempSum = 0.0
        var previousBand = -1
        var previousTemp = temperatures[0]
        var crossBandCount = 0
        var currentRunBand = -1
        var currentRunLength = 0
        var ascending = true
        var descending = true

        for (temp in temperatures) {
            val band = segmentOf(temp)
            counts[band] += 1
            bandSum[band] += temp
            if (temp > bandMax[band]) bandMax[band] = temp
            tempSum += temp
            if (temp < minTemp) minTemp = temp
            if (temp > maxTemp) maxTemp = temp
            // 走向标志：相邻比较，一旦出现反向就摘掉对应标志；首点不参与比较。
            if (temp < previousTemp) ascending = false
            if (temp > previousTemp) descending = false
            previousTemp = temp

            // 边界命中：逐条边界比对，相等即计入对应边界的命中次数。
            for (boundary in LoomStepStats.BOUNDARIES.indices) {
                if (kotlin.math.abs(LoomStepStats.BOUNDARIES[boundary] - temp) <= BOUNDARY_EPSILON) {
                    boundaryHits[boundary] += 1
                }
            }

            // 跨段跳变与游程：落段不同即闭合上一游程，新游程从当前点起算。
            if (previousBand >= 0 && band != previousBand) {
                crossBandCount += 1
                runBands.add(currentRunBand)
                runLengths.add(currentRunLength)
                currentRunLength = 0
            }
            if (currentRunBand != band) currentRunBand = band
            currentRunLength += 1
            previousBand = band
        }
        // 序列收尾：最后一段游程落袋，避免末段长度漏计。
        if (currentRunLength > 0) {
            runBands.add(currentRunBand)
            runLengths.add(currentRunLength)
        }

        val total = temperatures.size
        val meanTemp = tempSum / total
        val shares = counts.map { it.toDouble() / total }
        val coverage = counts.map { it > 0 }
        val missedBands = coverage.indices.filter { !coverage[it] }

        // 主段：扫一遍计数取最大；同计数先到的下标更小，天然满足平局归左。
        var dominant = 0
        for (band in 1 until LoomStepStats.BAND_COUNT) {
            if (counts[band] > counts[dominant]) dominant = band
        }
        val dominantShare = if (total > 0) counts[dominant].toDouble() / total else 0.0
        val fullCoverage = missedBands.isEmpty()
        // 已覆盖段数与平均占比：覆盖数供缺口核对，平均占比用于核对五段分母一致。
        val coveredBandCount = coverage.count { it }
        val avgShare = if (LoomStepStats.BAND_COUNT > 0) shares.average() else 0.0
        val coverageRatio = coveredBandCount.toDouble() / LoomStepStats.BAND_COUNT
        // 已覆盖段名：按段下标顺序回查标签，供展示层直接列出走过的烧成阶段。
        val coveredLabels = coverage.indices.filter { coverage[it] }.map { labelOf(it) }

        // 段内均值与段内最高温：无人段记 0.0，不保留负无穷快照，避免打点读出脏值。
        val bandMeans = counts.indices.map { band ->
            if (counts[band] > 0) bandSum[band] / counts[band] else 0.0
        }
        val bandMaxes = counts.indices.map { band ->
            if (counts[band] > 0) bandMax[band] else 0.0
        }

        // 最长游程：同长度先到的游程保留，结果与输入顺序一一对应。
        var longestRunBand = -1
        var longestRunLength = 0
        for (run in runBands.indices) {
            if (runLengths[run] > longestRunLength) {
                longestRunLength = runLengths[run]
                longestRunBand = runBands[run]
            }
        }

        return LoomStepStats(
            total = total,
            counts = counts.toList(),
            shares = shares,
            coverage = coverage,
            missedBands = missedBands,
            dominant = dominant,
            dominantShare = dominantShare,
            fullCoverage = fullCoverage,
            crossBandCount = crossBandCount,
            minTemp = minTemp,
            maxTemp = maxTemp,
            meanTemp = meanTemp,
            runCount = runBands.size,
            runBands = runBands.toList(),
            runLengths = runLengths.toList(),
            longestRunBand = longestRunBand,
            longestRunLength = longestRunLength,
            boundaryHits = boundaryHits.toList(),
            dominantLabel = labelOf(dominant),
            bandMeans = bandMeans,
            bandMaxes = bandMaxes,
            ascending = ascending,
            descending = descending,
            coveredBandCount = coveredBandCount,
            avgShare = avgShare,
            coverageRatio = coverageRatio,
            longestRunLabel = if (longestRunBand >= 0) labelOf(longestRunBand) else "",
            coveredLabels = coveredLabels,
            errorCode = 0
        )
    }

    private companion object {
        /** 边界命中浮点容差：精确边界判等用，isOnBoundary 与序列落袋共用。 */
        const val BOUNDARY_EPSILON: Double = 1e-9
    }
}

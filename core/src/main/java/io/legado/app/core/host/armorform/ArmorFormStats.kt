package io.legado.app.core.host.armorform

/**
 * armorform 批次统计：对一组甲片入参跑 Host，汇总成功派生量均值/极值、失败码分布与分档计数。
 * 纯函数聚合，重复调用结果一致；空列表返回全零板，不返 null。
 */
object ArmorFormStats {

    /** 汇总入口：逐项 evaluate，成功项计入派生量累加，失败项只记错误码，不污染均值。 */
    fun tally(items: List<RawScales>): ArmorFormStatsBoard {
        // 累加器分别挂成功计数与各派生量求和；失败计数与错误码字典单独维护。
        var okCount = 0
        var failCount = 0
        var sumCoverage = 0.0
        var sumMobility = 0.0
        var sumEqThickness = 0.0
        var minCoverage = Double.NaN
        var maxCoverage = Double.NaN
        var minMobility = Double.NaN
        var maxMobility = Double.NaN
        val failByCode = HashMap<ArmorFormErrorCode, Int>()
        val bandByCoverage = HashMap<CoverageBand, Int>()
        val rigidityByKind = HashMap<Rigidity, Int>()
        // 先把三档计数初始化为零，避免空态下字典缺键导致上层取数判空。
        bandByCoverage[CoverageBand.HIGH] = 0
        bandByCoverage[CoverageBand.MID] = 0
        bandByCoverage[CoverageBand.LOW] = 0
        rigidityByKind[Rigidity.SOFT] = 0
        rigidityByKind[Rigidity.MID] = 0
        rigidityByKind[Rigidity.STIFF] = 0

        // 逐项走 Host 校验；Host 不抛异常，所以循环内无需兜底 try。
        for (raw in items) {
            when (val result = ArmorFormHost.evaluate(raw)) {
                is ArmorFormResult.Ok -> {
                    okCount += 1
                    val o = result.outcome
                    sumCoverage += o.coverage
                    sumMobility += o.mobility
                    sumEqThickness += o.eqThickness
                    // 极值首项直接赋值，后续逐项比较；NaN 初值只在空板时保留。
                    minCoverage = minIfNaN(minCoverage, o.coverage)
                    maxCoverage = maxIfNaN(maxCoverage, o.coverage)
                    minMobility = minIfNaN(minMobility, o.mobility)
                    maxMobility = maxIfNaN(maxMobility, o.mobility)
                    // 分档计数按覆盖率归并，档位判定复用 Host 的边界口径。
                    val band = ArmorFormHost.bandOf(o.coverage)
                    bandByCoverage[band] = (bandByCoverage[band] ?: 0) + 1
                    // 刚柔计数按刚柔指数归并，阈值口径与 Host.rigidityOf 保持一致。
                    val rigidity = ArmorFormHost.rigidityOf(o.stiffness)
                    rigidityByKind[rigidity] = (rigidityByKind[rigidity] ?: 0) + 1
                }
                is ArmorFormResult.Fail -> {
                    failCount += 1
                    val code = result.failure.code
                    failByCode[code] = (failByCode[code] ?: 0) + 1
                }
            }
        }

        // 均值除以成功计数；成功为零时均值返回 NaN 而非 0，避免把空态误读成"覆盖率为零"。
        val avgCoverage = if (okCount == 0) Double.NaN else sumCoverage / okCount
        val avgMobility = if (okCount == 0) Double.NaN else sumMobility / okCount
        val avgEqThickness = if (okCount == 0) Double.NaN else sumEqThickness / okCount

        return ArmorFormStatsBoard(
            total = items.size,
            okCount = okCount,
            failCount = failCount,
            avgCoverage = avgCoverage,
            avgMobility = avgMobility,
            avgEqThickness = avgEqThickness,
            minCoverage = minCoverage,
            maxCoverage = maxCoverage,
            minMobility = minMobility,
            maxMobility = maxMobility,
            failByCode = failByCode,
            bandByCoverage = bandByCoverage,
            rigidityByKind = rigidityByKind
        )
    }

    /** 通过率：成功项占总数之比；空列表返回 0，避免除零。 */
    fun passRate(board: ArmorFormStatsBoard): Double {
        if (board.total == 0) return 0.0
        return board.okCount.toDouble() / board.total
    }

    /** 失败主因：返回计数最高的错误码；无失败项返回 null，由上层决定展示文案。 */
    fun dominantFailure(board: ArmorFormStatsBoard): ArmorFormErrorCode? {
        var best: ArmorFormErrorCode? = null
        var bestCount = 0
        for ((code, count) in board.failByCode) {
            if (count > bestCount) {
                best = code
                bestCount = count
            }
        }
        return best
    }

    /** 最小值工具：初值为 NaN 时直接落首项；适用所有极值累加的初始化分支。 */
    private fun minIfNaN(current: Double, candidate: Double): Double {
        if (current.isNaN()) return candidate
        return if (candidate < current) candidate else current
    }

    /** 最大值工具：初值为 NaN 时直接落首项；与 minIfNaN 成对使用，保证极值口径一致。 */
    private fun maxIfNaN(current: Double, candidate: Double): Double {
        if (current.isNaN()) return candidate
        return if (candidate > current) candidate else current
    }

    /** 是否零失败：失败计数为零即记为干净批次；空批次也算干净，便于上层直接放行。 */
    fun failureFree(board: ArmorFormStatsBoard): Boolean {
        return board.failCount == 0
    }

    /** 主导档位：成功项中计数最高的覆盖率档；无成功项返回 null，由上层决定展示文案。 */
    fun dominantBand(board: ArmorFormStatsBoard): CoverageBand? {
        var best: CoverageBand? = null
        var bestCount = 0
        for ((band, count) in board.bandByCoverage) {
            if (count > bestCount) {
                best = band
                bestCount = count
            }
        }
        return best
    }

    /** 分档通过率：指定档位成功项占批次总数之比；总数为零返回 0，避免除零。 */
    fun bandPassRate(board: ArmorFormStatsBoard, band: CoverageBand): Double {
        if (board.total == 0) return 0.0
        val bandCount = board.bandByCoverage[band] ?: 0
        return bandCount.toDouble() / board.total
    }

    /** 主导刚柔档：成功项中计数最高的刚柔类；无成功项返回 null，口径与主导档位一致。 */
    fun dominantRigidity(board: ArmorFormStatsBoard): Rigidity? {
        var best: Rigidity? = null
        var bestCount = 0
        for ((kind, count) in board.rigidityByKind) {
            if (count > bestCount) {
                best = kind
                bestCount = count
            }
        }
        return best
    }
}

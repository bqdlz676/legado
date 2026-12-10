package io.legado.app.core.host.strawknitstep

/**
 * 分阶批量汇总。
 * 为什么 Stats 只吃 Model：分布口径与判定口径分离，避免汇总层另写一套边界比较；
 * 适用条件：入参列表可为空，空表返回零值汇总，不抛异常、不返回 null。
 */
class StrawknitstepStats {

    /**
     * 汇总结果快照。
     * 各阶件数按 1–5 固定位置存表：key 用档位编号，便于与 Host 的 stageCode 直接对账。
     */
    data class Summary(
        val sampleCount: Int,
        val validCount: Int,
        val invalidCount: Int,
        // 各阶件数：key=stageCode，value=件数；未命中的阶不出现在表里
        val stageTally: Map<Int, Int>,
        // 命中边界值的件数：恰在 8/16/24/32 之一的样本
        val boundaryHits: Int,
        // 成形样本的平均密度、最低密度、最高密度
        val avgDensity: Double,
        val minDensity: Double,
        val maxDensity: Double,
        // 进度最低阶与最高阶：一批样本覆盖到工序流的哪两端
        val lowestStage: Int,
        val highestStage: Int,
        // 错误码分布：key=错误码，value=件数
        val errorCodeTally: Map<Int, Int>
    )

    /**
     * 汇总一批分阶结果。
     * 分母取成形件数；无成形件时密度统计返零值，先判分母再除，杜绝除零。
     */
    fun summarize(items: List<StrawknitstepModel>): Summary {
        // 空表直接返零值：避免在空集合上取 min/max 抛异常
        if (items.isEmpty()) {
            return Summary(0, 0, 0, emptyMap(), 0, 0.0, 0.0, 0.0, 0, 0, emptyMap())
        }
        val valid = items.filter { it.isValid }
        if (valid.isEmpty()) {
            return Summary(
                sampleCount = items.size,
                validCount = 0,
                invalidCount = items.size,
                stageTally = emptyMap(),
                boundaryHits = 0,
                avgDensity = 0.0,
                minDensity = 0.0,
                maxDensity = 0.0,
                lowestStage = 0,
                highestStage = 0,
                errorCodeTally = tallyErrors(items)
            )
        }

        val tally = LinkedHashMap<Int, Int>()
        for (item in valid) {
            tally[item.stageCode] = (tally[item.stageCode] ?: 0) + 1
        }
        val boundaryHits = valid.count { it.onBoundary }
        val n = valid.size.toDouble()
        val avgDensity = valid.sumOf { it.density } / n
        val minDensity = valid.minOf { it.density }
        val maxDensity = valid.maxOf { it.density }
        // 工序流覆盖两端：最低阶号即工序最前道，最高阶号即最后道
        val lowestStage = valid.minOf { it.stageCode }
        val highestStage = valid.maxOf { it.stageCode }

        return Summary(
            sampleCount = items.size,
            validCount = valid.size,
            invalidCount = items.size - valid.size,
            stageTally = tally,
            boundaryHits = boundaryHits,
            avgDensity = avgDensity,
            minDensity = minDensity,
            maxDensity = maxDensity,
            lowestStage = lowestStage,
            highestStage = highestStage,
            errorCodeTally = tallyErrors(items)
        )
    }

    // 单阶件数查询：上层问"打结阶出了几件"时直接按编号取，缺档返 0
    fun countByStage(items: List<StrawknitstepModel>, stageCode: Int): Int {
        return items.count { it.isValid && it.stageCode == stageCode }
    }

    // 工序顺序巡检：按列表顺序看档位是否只升不降；
    // 适用条件：一批样本对应同一件蓑衣的工序推进，回退即说明工序记录有乱序
    fun isNonDecreasingStages(items: List<StrawknitstepModel>): Boolean {
        val codes = items.filter { it.isValid }.map { it.stageCode }
        for (i in 1 until codes.size) {
            if (codes[i] < codes[i - 1]) return false
        }
        return true
    }

    // 边界命中占比：成形样本里卡在边界值的比例；无成形件返 0，先判分母
    fun boundaryRatio(items: List<StrawknitstepModel>): Double {
        val valid = items.filter { it.isValid }
        if (valid.isEmpty()) return 0.0
        return valid.count { it.onBoundary }.toDouble() / valid.size.toDouble()
    }

    // 错误码台账：非法件逐件记码，同码累加
    private fun tallyErrors(items: List<StrawknitstepModel>): Map<Int, Int> {
        val tally = LinkedHashMap<Int, Int>()
        for (item in items) {
            if (!item.isValid) {
                tally[item.errorCode] = (tally[item.errorCode] ?: 0) + 1
            }
        }
        return tally
    }

    // 各阶平均密度：key=stageCode，value=该阶成形样本平均密度；空阶不入表
    fun avgDensityByStage(items: List<StrawknitstepModel>): Map<Int, Double> {
        val sums = LinkedHashMap<Int, Double>()
        val counts = LinkedHashMap<Int, Int>()
        for (item in items) {
            if (!item.isValid) continue
            sums[item.stageCode] = (sums[item.stageCode] ?: 0.0) + item.density
            counts[item.stageCode] = (counts[item.stageCode] ?: 0) + 1
        }
        val out = LinkedHashMap<Int, Double>()
        for (code in sums.keys) {
            val n = counts[code] ?: 1
            out[code] = (sums[code] ?: 0.0) / n.toDouble()
        }
        return out
    }

    // 工序覆盖阶数：五阶里被成形样本触及的阶数，供排程看工序流完整度
    fun coveredStageCount(items: List<StrawknitstepModel>): Int {
        return items.filter { it.isValid }.map { it.stageCode }.distinct().size
    }

    // 非法样本件数：供汇总层单独看脏数据规模，不与成形件混计
    fun invalidCount(items: List<StrawknitstepModel>): Int {
        return items.count { !it.isValid }
    }

    // 边界样本清单：恰在四道边界上的密度原值，回放归属口径时逐点可查
    fun boundaryDensities(items: List<StrawknitstepModel>): List<Double> {
        return items.filter { it.onBoundary }.map { it.density }
    }

    // 平均距阶差距：成形样本距下一阶的平均余量；无成形件返 0，先判分母
    fun averageGapToNext(items: List<StrawknitstepModel>): Double {
        val valid = items.filter { it.isValid }
        if (valid.isEmpty()) return 0.0
        return valid.sumOf { it.gapToNext } / valid.size.toDouble()
    }

    // 工序名序列：按列表顺序导出档位中文名，供注记流水展示
    fun stageNameSequence(items: List<StrawknitstepModel>): List<String> {
        return items.filter { it.isValid }.map { it.stageName }
    }

    // 密度极差：成形样本最高密度减最低密度，看一批样本编片松紧跨度；空表返 0
    fun densitySpread(items: List<StrawknitstepModel>): Double {
        val valid = items.filter { it.isValid }
        if (valid.isEmpty()) return 0.0
        return valid.maxOf { it.density } - valid.minOf { it.density }
    }

    // 非法样本占比：脏数据规模相对总样本的比例；空表返 0，先判分母
    fun invalidRatio(items: List<StrawknitstepModel>): Double {
        if (items.isEmpty()) return 0.0
        return invalidCount(items).toDouble() / items.size.toDouble()
    }

    // 距阶差距序列：成形样本各自距下一阶的余量，供排程看各阶余量分布
    fun gapSequence(items: List<StrawknitstepModel>): List<Double> {
        return items.filter { it.isValid }.map { it.gapToNext }
    }
}

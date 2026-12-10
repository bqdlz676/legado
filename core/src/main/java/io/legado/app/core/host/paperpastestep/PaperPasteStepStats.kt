package io.legado.app.core.host.paperpastestep

/**
 * 糊纸分阶汇总 Stats：统计阶次分布、档位分布与边界命中情况。
 * 只消费 Host 产出的 StepResult，不重新做层数映射。
 */
data class StepSummary(
    val total: Int,
    val stageCounts: Map<PasteStep, Int>,
    val tierCounts: Map<PaperTier, Int>,
    val boundaryCount: Int,
    val overRangeCount: Int,
    val avgLayers: Double,
    val frontStage: PasteStep
)

/**
 * 分阶汇总器：纯函数，重复调用结果一致。
 */
class PaperPasteStepStats {

    private val host = PaperPasteStepHost()

    /**
     * 汇总一组分阶结果。
     *
     * 平均层数用原始层数直接平均：负层数视为未上纸参与均值，
     * 与“≤0 归破篾”的口径保持一致；空集合均值回落零。
     * frontStage 取出现次数最多的阶次，并列时取编号靠前者。
     */
    fun summarize(results: List<StepResult>): StepSummary {
        val stageCounts = results.groupingBy { it.stage }.eachCount()
        val tierCounts = results.groupingBy { it.tier }.eachCount()
        val boundaryCount = results.count { it.onBoundary }
        val overRangeCount = results.count { host.isOverRange(it.layers) }
        val avgLayers = avgLayers(results.map { it.layers })
        val frontStage = frontOf(stageCounts)

        return StepSummary(
            total = results.size,
            stageCounts = stageCounts,
            tierCounts = tierCounts,
            boundaryCount = boundaryCount,
            overRangeCount = overRangeCount,
            avgLayers = avgLayers,
            frontStage = frontStage
        )
    }

    /**
     * 边界命中占比：边界条数 / 总条数。
     * 分母先判零：空列表回落零，避免除零；占比只作工艺观察值，不参与排序。
     */
    fun boundaryRatio(results: List<StepResult>): Double {
        if (results.isEmpty()) {
            return 0.0
        }
        return results.count { it.onBoundary }.toDouble() / results.size
    }

    /**
     * 某一阶次的落阶条数：便于验收逐条核对阶次归属。
     */
    fun countStage(results: List<StepResult>, stage: PasteStep): Int {
        return results.count { it.stage == stage }
    }

    /** 平均层数工具：空集合回落零。 */
    private fun avgLayers(values: List<Int>): Double {
        if (values.isEmpty()) {
            return 0.0
        }
        return values.sum().toDouble() / values.size
    }

    /** 众数阶次：并列取编号靠前，保证结果确定不依赖 Map 遍历顺序。 */
    private fun frontOf(counts: Map<PasteStep, Int>): PasteStep {
        return PasteStep.entries.minByOrNull { stage ->
            val count = counts[stage] ?: 0
            // 先按条数降序（取负号实现 minBy 排序），再按编号升序破并列。
            -count * 100 + stage.index
        } ?: PasteStep.SPLIT
    }

    /** 样本里出现过的阶次链：按工序先后排列，空表返回空链。 */
    fun presentChain(results: List<StepResult>): List<PasteStep> {
        return results.map { it.stage }.distinct().sortedBy { it.index }
    }

    /** 层数中位数：偶数样本取中间两值的平均，衡量一批灯的整体厚度。 */
    fun medianLayers(results: List<StepResult>): Double {
        val values = results.map { it.layers }.sorted()
        if (values.isEmpty()) {
            return 0.0
        }
        val mid = values.size / 2
        return if (values.size % 2 == 1) {
            values[mid].toDouble()
        } else {
            (values[mid - 1] + values[mid]) / 2.0
        }
    }

    /**
     * 已到糊纸及以后的占比：衡量一批灯是否过了扎架阶段。
     * 分母先判零；占比只作进度观察，不反推阶次归属。
     */
    fun pastFrameRatio(results: List<StepResult>): Double {
        if (results.isEmpty()) {
            return 0.0
        }
        return results.count { it.stage.index >= PasteStep.PASTE.index }.toDouble() / results.size
    }

    /** 档位厚度次序：薄面到厚壁按层数递增，供厚度排序对照。 */
    fun tierOrder(): List<PaperTier> = listOf(
        PaperTier.NONE,
        PaperTier.THIN,
        PaperTier.REINFORCE,
        PaperTier.GLARE,
        PaperTier.THICK
    )

    /** 样本中最高阶次：无样本回落破篾，保证结果确定。 */
    fun highestStage(results: List<StepResult>): PasteStep {
        return results.maxByOrNull { it.stage.index }?.stage ?: PasteStep.SPLIT
    }

    /** 各阶典型层数与样本平均层数之差：偏离过大提示排产档位异常。 */
    fun layerDeviation(results: List<StepResult>, stage: PasteStep): Double {
        val inStage = results.filter { it.stage == stage }
        if (inStage.isEmpty()) {
            return 0.0
        }
        val avg = inStage.map { it.layers }.average()
        return avg - (STAGE_TYPICAL_LAYERS[stage] ?: stage.index)
    }

    /** 档位分布：薄面到厚壁各档条数，供厚度选型对照。 */
    fun tierDistribution(results: List<StepResult>): Map<PaperTier, Int> {
        return results.groupingBy { it.tier }.eachCount()
    }

    /** 已到上烛阶的条数：整批里完成扎糊工序的灯盏数。 */
    fun completedCount(results: List<StepResult>): Int {
        return results.count { it.stage == PasteStep.CANDLE }
    }

    /** 平均厚度档位编号：编号越大壁越厚，空表回落零。 */
    fun avgTierRank(results: List<StepResult>): Double {
        if (results.isEmpty()) {
            return 0.0
        }
        return results.map { host.tierRank(it.tier) }.average()
    }

    /** 样本是否全部越过扎架阶段：进度观察用，不改变阶次归属。 */
    fun allPastFrame(results: List<StepResult>): Boolean {
        return results.isNotEmpty() && results.all { it.stage.index >= PasteStep.PASTE.index }
    }
}

package io.legado.app.core.host.tanninstep

// Stats 层：对落阶结果做分布与进度汇总，不重新判定阶目。
// 均值先判空列表；残缺样本不计入进度均值，只计入留档计数。

/** 一批样本的分阶汇总。 */
data class StepSummary(
    val total: Int,
    val validCount: Int,
    val invalidCount: Int,
    val avgProgress: Double,
    val boundaryCount: Int,
    val overtimeCount: Int,
    val stageTally: Map<String, Int>,
    val bandTally: Map<String, Int>
)

/** 汇总器；无状态，可重复调用。 */
class StepStats {

    private val host = StepHost()

    /** 空批汇总：计数与均值落零，档位列空表，返回确定对象。 */
    fun empty(): StepSummary = StepSummary(0, 0, 0, 0.0, 0, 0, emptyMap(), emptyMap())

    /** 汇总一批落阶结果：阶目分布、平均进度、临界与超时计数一并给出。 */
    fun summarize(models: List<StepModel>): StepSummary {
        if (models.isEmpty()) return empty()
        val valid = host.validOnly(models)
        val invalid = host.invalidOnly(models)
        val avgProgress = averageProgress(valid)
        val boundary = models.count { host.isOnBoundary(it) }
        val overtime = models.count { host.isOvertime(it) }
        val stageTally = stageTally(models).mapKeys { it.key.title }
        val bandTally = progressBandTally(models)
        return StepSummary(
            models.size,
            valid.size,
            invalid.size,
            avgProgress,
            boundary,
            overtime,
            stageTally,
            bandTally
        )
    }

    /** 按阶目归组计数；残缺样本不计入任何阶目。 */
    fun stageTally(models: List<StepModel>): Map<StepStage, Int> {
        val tally = mutableMapOf<StepStage, Int>()
        host.validOnly(models).forEach { m ->
            tally[m.stage] = (tally[m.stage] ?: 0) + 1
        }
        return tally
    }

    /** 进度分档计数：未开工 / 进行中 / 将成 / 已足 / 存疑。 */
    fun progressBandTally(models: List<StepModel>): Map<String, Int> {
        val bands = listOf("未开工", "进行中", "将成", "已足", "存疑")
        val counts = bands.associateWith { label -> models.count { host.progressBand(it) == label } }
        return counts
    }

    /** 临界样本清单：浓度压在边界上的有效样本，按入参顺序保留。 */
    fun boundarySamples(models: List<StepModel>): List<StepModel> =
        models.filter { host.isOnBoundary(it) }

    /** 超时样本清单：已耗工时超过阶目时长的有效样本。 */
    fun overtimeSamples(models: List<StepModel>): List<StepModel> =
        models.filter { host.isOvertime(it) }

    /** 每阶代表样本：每阶取第一条，供抽查落阶是否与边界规则一致。 */
    fun representativesPerStage(models: List<StepModel>): List<StepModel> {
        val seen = mutableSetOf<StepStage>()
        val out = mutableListOf<StepModel>()
        host.validOnly(models).forEach { m ->
            if (seen.add(m.stage)) out.add(m)
        }
        return out
    }

    /** 各阶平均进度：按阶目分组后分别求均值；空组不落值。 */
    fun avgProgressByStage(models: List<StepModel>): Map<String, Double> {
        val grouped = host.validOnly(models).groupBy { it.stage }
        return grouped.mapValues { (_, list) ->
            val finite = list.map { it.progress }.filter { it.isFinite() }
            if (finite.isEmpty()) 0.0 else finite.sum() / finite.size
        }.mapKeys { it.key.title }
    }

    /** 进度均值工具：空列表回落 0.0；逐项再判有限。 */
    private fun averageProgress(models: List<StepModel>): Double {
        if (models.isEmpty()) return 0.0
        val finite = models.map { it.progress }.filter { it.isFinite() }
        if (finite.isEmpty()) return 0.0
        return finite.sum() / finite.size
    }

    /** 有效样本工时合计：用于对照各阶标准工时总和。 */
    fun totalElapsedHours(models: List<StepModel>): Double =
        host.validOnly(models).sumOf { it.input.elapsedHours }
}

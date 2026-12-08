package io.legado.app.core.host.moatstep

/**
 * 防御五阶批次汇总快照。
 * 为什么合法与越界分开计数：越界样本兜底进了夯土阶，若混入阶计数会虚低防御水平，
 * 因此越界数单列，阶分布只统计合法落阶。
 */
data class MoatStepStatsSnapshot(
    val total: Int,
    val validCount: Int,
    val outOfRangeCount: Int,
    val counts: Map<DefenseStage, Int>,
    val distribution: Map<DefenseStage, Double>,
    val avgScore: Double,
    val topStage: DefenseStage,
    val stageSpread: Int,
    val boundaryCount: Int,
    val strongestStage: DefenseStage,
    val weakestStage: DefenseStage,
    val validRate: Double
)

/**
 * 防御等级批次统计宿主。
 * 口径：阶计数与占比只含 ERR_OK 样本；越界样本计入 outOfRangeCount 备查。
 */
object MoatStepStats {

    /** 筛出合法落阶结果。 */
    fun validAssignments(items: List<StageAssigned>): List<StageAssigned> =
        items.filter { it.errorCode == MoatStepHost.ERR_OK }

    /** 各阶计数：五阶固定出齐，缺阶记 0，方便落榜对齐列序。 */
    fun countByStage(items: List<StageAssigned>): Map<DefenseStage, Int> {
        val valid = validAssignments(items)
        return DefenseStage.values().associateWith { stage ->
            valid.count { it.stage == stage }
        }
    }

    /** 各阶占比（合法样本内）；合法样本为空时全阶记 0.0。 */
    fun distribution(items: List<StageAssigned>): Map<DefenseStage, Double> {
        val valid = validAssignments(items)
        if (valid.isEmpty()) {
            return DefenseStage.values().associateWith { 0.0 }
        }
        return DefenseStage.values().associateWith { stage ->
            valid.count { it.stage == stage }.toDouble() / valid.size
        }
    }

    /** 合法样本平均分；空批次返回 0.0。 */
    fun averageScore(items: List<StageAssigned>): Double {
        val valid = validAssignments(items)
        if (valid.isEmpty()) return 0.0
        return valid.sumOf { it.score.toDouble() } / valid.size
    }

    /**
     * 出现最多的阶；平票时取阶序较低者，保证结果确定。
     * 空批次兜底夯土阶，不返回 null。
     */
    fun topStage(items: List<StageAssigned>): DefenseStage {
        val counts = countByStage(items)
        if (counts.values.all { it == 0 }) return DefenseStage.HANGTU
        return counts.entries.maxWith(compareBy({ -it.value }, { it.key.ordinal }))?.key ?: DefenseStage.HANGTU
    }

    /** 阶差：最高阶名次减最低阶名次；空批次返回 0。 */
    fun stageSpread(items: List<StageAssigned>): Int {
        val valid = validAssignments(items)
        if (valid.isEmpty()) return 0
        val orders = valid.map { MoatStepHost.stageOrder(it.stage) }
        return (orders.maxOrNull() ?: 0) - (orders.minOrNull() ?: 0)
    }

    /** 越界样本占比；空批次返回 0.0。 */
    fun outOfRangeRate(items: List<StageAssigned>): Double {
        if (items.isEmpty()) return 0.0
        val bad = items.count { it.errorCode != MoatStepHost.ERR_OK }
        return bad.toDouble() / items.size
    }

    /** 边界分值样本数：合法样本中落在阶上下界上的条数。 */
    fun boundaryScoreCount(items: List<StageAssigned>): Int {
        return validAssignments(items).count { MoatStepHost.isBoundaryScore(it.score) }
    }

    /** 指定阶的合法样本平均分；该阶无样本返回 0.0。 */
    fun averageScoreByStage(stage: DefenseStage, items: List<StageAssigned>): Double {
        val subset = validAssignments(items).filter { it.stage == stage }
        if (subset.isEmpty()) return 0.0
        return subset.sumOf { it.score.toDouble() } / subset.size
    }

    /** 最强阶：合法样本中阶序最高者；空批次兜底夯土。 */
    fun strongestStage(items: List<StageAssigned>): DefenseStage {
        val valid = validAssignments(items)
        if (valid.isEmpty()) return DefenseStage.HANGTU
        return valid.maxByOrNull { MoatStepHost.stageOrder(it.stage) }?.stage ?: DefenseStage.HANGTU
    }

    /** 最弱阶：合法样本中阶序最低者；空批次兜底夯土。 */
    fun weakestStage(items: List<StageAssigned>): DefenseStage {
        val valid = validAssignments(items)
        if (valid.isEmpty()) return DefenseStage.HANGTU
        return valid.minByOrNull { MoatStepHost.stageOrder(it.stage) }?.stage ?: DefenseStage.HANGTU
    }

    /** 合法样本占比；空批次返回 0.0。 */
    fun validRate(items: List<StageAssigned>): Double {
        if (items.isEmpty()) return 0.0
        return validAssignments(items).size.toDouble() / items.size
    }

    /** 越界样本数：错误码非 0 的条数，与合法样本数互补。 */
    fun outOfRangeCount(items: List<StageAssigned>): Int =
        items.size - validAssignments(items).size

    /** 越界样本明细列表：供逐条复核兜底落阶是否合理。 */
    fun outOfRangeItems(items: List<StageAssigned>): List<StageAssigned> =
        items.filter { it.errorCode != MoatStepHost.ERR_OK }

    /** 众数阶汉文注记：topStage 对应 label，空批次兜底夯土。 */
    fun topStageLabel(items: List<StageAssigned>): String = topStage(items).label

    /** 升阶所需跨过的阶数：直接复用 Host 阶序差，口径与落阶判定一致。 */
    fun upgradeNeeded(from: DefenseStage, to: DefenseStage): Int =
        MoatStepHost.upgradeGap(from, to)

    /** 指定阶的原始分值列表；该阶无样本返回空表。 */
    fun scoresByStage(stage: DefenseStage, items: List<StageAssigned>): List<Int> =
        validAssignments(items).filter { it.stage == stage }.map { it.score }

    /** 样本最少的阶；平票取阶序低者，空批次兜底夯土。 */
    fun stageWithFewest(items: List<StageAssigned>): DefenseStage {
        val counts = countByStage(items)
        return counts.entries.minWith(compareBy({ it.value }, { it.key.ordinal }))?.key ?: DefenseStage.HANGTU
    }

    /** 边界分占比：边界样本 / 合法样本；无合法样本返回 0.0。 */
    fun boundaryRate(items: List<StageAssigned>): Double {
        val valid = validAssignments(items)
        if (valid.isEmpty()) return 0.0
        return boundaryScoreCount(items).toDouble() / valid.size
    }

    /** 升阶路径汉文注记：阶名用顿号连接，含两端。 */
    fun upgradePathText(from: DefenseStage, to: DefenseStage): String =
        MoatStepHost.upgradePath(from, to).joinToString("、") { it.label }

    /** 阶名计数表：以汉文 label 为键，便于直接落榜。 */
    fun labelCounts(items: List<StageAssigned>): Map<String, Int> =
        countByStage(items).mapKeys { it.key.label }

    /** 出现过的阶序列表：按阶序排列，空批次返回空表。 */
    fun stagesPresent(items: List<StageAssigned>): List<DefenseStage> =
        DefenseStage.values().filter { stage -> (countByStage(items)[stage] ?: 0) > 0 }

    /** 出现阶数：非空阶的个数，衡量一批样本覆盖了几个防御层级。 */
    fun stageCountPresent(items: List<StageAssigned>): Int = stagesPresent(items).size

    /** 合法样本最高分；空批次返回 0.0。 */
    fun strongestScore(items: List<StageAssigned>): Double {
        val valid = validAssignments(items)
        if (valid.isEmpty()) return 0.0
        return valid.maxOf { it.score }.toDouble()
    }

    /** 合法样本最低分；空批次返回 0.0。 */
    fun weakestScore(items: List<StageAssigned>): Double {
        val valid = validAssignments(items)
        if (valid.isEmpty()) return 0.0
        return valid.minOf { it.score }.toDouble()
    }

    /** 合法样本分值区间：最低分到最高分；空批次返回 (0,0)。 */
    fun scoreRange(items: List<StageAssigned>): Pair<Double, Double> {
        val valid = validAssignments(items)
        if (valid.isEmpty()) return 0.0 to 0.0
        return valid.minOf { it.score }.toDouble() to valid.maxOf { it.score }.toDouble()
    }

    /** 边界分值原始列表：供复核等值归属与边界样本来源。 */
    fun boundaryScoreList(items: List<StageAssigned>): List<Int> =
        validAssignments(items).filter { MoatStepHost.isBoundaryScore(it.score) }.map { it.score }

    /** 阶分布汉文注记：阶名加占比，顿号连接，空批次占比全零。 */
    fun distributionText(items: List<StageAssigned>): String =
        DefenseStage.values().joinToString("、") { stage ->
            "%s %.0f%%".format(stage.label, (distribution(items)[stage] ?: 0.0) * 100)
        }

    /**
     * 批次汇总主入口。
     * 先分合法与越界，再算阶分布与平均分；topStage 空批次兜底夯土。
     */
    fun summarize(items: List<StageAssigned>): MoatStepStatsSnapshot {
        val valid = validAssignments(items)
        return MoatStepStatsSnapshot(
            total = items.size,
            validCount = valid.size,
            outOfRangeCount = items.size - valid.size,
            counts = countByStage(items),
            distribution = distribution(items),
            avgScore = averageScore(items),
            topStage = topStage(items),
            stageSpread = stageSpread(items),
            boundaryCount = boundaryScoreCount(items),
            strongestStage = strongestStage(items),
            weakestStage = weakestStage(items),
            validRate = validRate(items)
        )
    }
}

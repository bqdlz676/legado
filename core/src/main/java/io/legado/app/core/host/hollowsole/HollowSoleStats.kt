package io.legado.app.core.host.hollowsole

/**
 * 凿齿分阶统计快照：累计评估轮次、非法回执与五阶各自落阶次数。
 * 各阶占比分母先判零，空态返 0.0，不除零。
 */
data class HollowSoleStats(
    val evaluations: Int,
    val invalidCount: Int,
    val selectBoardCount: Int,
    val planeFlatCount: Int,
    val chiselToothCount: Int,
    val strapOnCount: Int,
    val polishCount: Int
) {
    /** 合法落阶占比：分母为评估总轮次；零轮次返 0.0。 */
    val validRatio: Double
        get() = if (evaluations == 0) 0.0 else (evaluations - invalidCount).toDouble() / evaluations

    /** 非法回执占比：与 validRatio 互补，分母先判零。 */
    val invalidRatio: Double
        get() = if (evaluations == 0) 0.0 else invalidCount.toDouble() / evaluations

    /** 合法落阶总数：评估轮次扣非法回执，供分阶段位占比对账。 */
    val validCount: Int
        get() = evaluations - invalidCount

    /** 某阶落阶占合法落阶比：分母为合法落阶总数；空态返 0.0，不除零。 */
    fun stageRatio(stage: ToothStage): Double {
        if (validCount == 0) return 0.0
        return countOf(stage).toDouble() / validCount
    }

    /** 五阶计数成表：顺序即工艺先后，供上层画分布条对照。 */
    fun countsList(): List<Pair<ToothStage, Int>> {
        return ToothStage.values().map { it to countOf(it) }
    }

    /** 合法落阶总数的另一种口径：五阶计数逐项相加，与 validCount 对账一致。 */
    val stageCountTotal: Int
        get() = selectBoardCount + planeFlatCount + chiselToothCount + strapOnCount + polishCount

    /** 各阶占合法落阶比成表：顺序即工艺先后，供分布条与进度对照。 */
    fun stageRatioList(): List<Pair<ToothStage, Double>> {
        return ToothStage.values().map { it to stageRatio(it) }
    }

    /** 按阶取落阶次数：越阶调用返 0，不抛越界。 */
    fun countOf(stage: ToothStage): Int = when (stage) {
        ToothStage.SELECT_BOARD -> selectBoardCount
        ToothStage.PLANE_FLAT -> planeFlatCount
        ToothStage.CHISEL_TOOTH -> chiselToothCount
        ToothStage.STRAP_ON -> strapOnCount
        ToothStage.POLISH -> polishCount
    }

    /** 记录仪：逐条吃分阶回执，合法件计入对应阶，非法件只记回执码。 */
    class Recorder {
        private var evaluations = 0
        private var invalidCount = 0
        private var selectBoardCount = 0
        private var planeFlatCount = 0
        private var chiselToothCount = 0
        private var strapOnCount = 0
        private var polishCount = 0

        /** 记一条分阶回执；非法回执不进任何阶位计数。 */
        fun record(result: StageResult) {
            evaluations += 1
            if (result.code != StageCode.OK) {
                invalidCount += 1
                return
            }
            when (result.stage) {
                ToothStage.SELECT_BOARD -> selectBoardCount += 1
                ToothStage.PLANE_FLAT -> planeFlatCount += 1
                ToothStage.CHISEL_TOOTH -> chiselToothCount += 1
                ToothStage.STRAP_ON -> strapOnCount += 1
                ToothStage.POLISH -> polishCount += 1
            }
        }

        /** 出只读快照：内部计数字段不外泄。 */
        fun snapshot(): HollowSoleStats {
            return HollowSoleStats(
                evaluations = evaluations,
                invalidCount = invalidCount,
                selectBoardCount = selectBoardCount,
                planeFlatCount = planeFlatCount,
                chiselToothCount = chiselToothCount,
                strapOnCount = strapOnCount,
                polishCount = polishCount
            )
        }
    }

    companion object {
        /** 空基线：未分阶时的归零快照，供初始态与空态对照。 */
        val Empty = HollowSoleStats(0, 0, 0, 0, 0, 0, 0)
    }
}

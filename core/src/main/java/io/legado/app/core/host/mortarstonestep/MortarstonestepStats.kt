package io.legado.app.core.host.mortarstonestep

/**
 * 阶段判定统计件：承载各阶命中次数、阶间方向次数与最近阶段。
 * 为什么按阶分列字段而不是塞 Map：字段可穷举、可直接断言，
 * 界面层也能逐阶取数，不必再解析集合结构。
 */
data class MortarstonestepStats(
    val submissions: Int,
    val invalidCount: Int,
    val loadingCount: Int,
    val preliminaryCount: Int,
    val wedgingCount: Int,
    val heavyPressCount: Int,
    val drainingCount: Int,
    val forwardCount: Int,
    val backwardCount: Int,
    val holdCount: Int,
    val lastStage: PressStage?,
    val snapshotAtMs: Long
) {
    /** 产出当前快照本身：data class 不可变，snapshot 即自身。 */
    fun snapshot(): MortarstonestepStats = this

    /** 已落阶次数：五阶命中合计；用于核对计数是否对得上总提交。 */
    fun classifiedCount(): Int = loadingCount + preliminaryCount +
        wedgingCount + heavyPressCount + drainingCount

    /** 已记录方向次数：推进 / 回退 / 保持合计；首次判定的 INVALID 不计入。 */
    fun transitionCount(): Int = forwardCount + backwardCount + holdCount

    /** 合法落阶占比：已落阶 / 总提交；总提交为零时取 0.0，避免除零。 */
    fun validRatio(): Double {
        if (submissions <= 0) return 0.0
        return classifiedCount().toDouble() / submissions.toDouble()
    }

    /** 推进占比：推进次数 / 已记录方向次数；无方向记录时取 0.0。 */
    fun forwardRatio(): Double {
        if (transitionCount() <= 0) return 0.0
        return forwardCount.toDouble() / transitionCount().toDouble()
    }

    /** 某一阶命中占比：该阶次数 / 已落阶次数；未落阶时取 0.0，避免除零。 */
    fun ratioOf(stage: PressStage): Double {
        if (classifiedCount() <= 0) return 0.0
        val count = when (stage) {
            PressStage.LOADING -> loadingCount
            PressStage.PRELIMINARY -> preliminaryCount
            PressStage.WEDGING -> wedgingCount
            PressStage.HEAVY_PRESS -> heavyPressCount
            PressStage.DRAINING -> drainingCount
        }
        return count.toDouble() / classifiedCount().toDouble()
    }

    companion object {
        /** 空统计：尚未发生判定时使用，计数全零、最近阶段为空。 */
        val Empty: MortarstonestepStats = MortarstonestepStats(
            submissions = 0,
            invalidCount = 0,
            loadingCount = 0,
            preliminaryCount = 0,
            wedgingCount = 0,
            heavyPressCount = 0,
            drainingCount = 0,
            forwardCount = 0,
            backwardCount = 0,
            holdCount = 0,
            lastStage = null,
            snapshotAtMs = 0L
        )
    }
}

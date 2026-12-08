package io.legado.app.core.host.heddlestep

/**
 * 落阶结果包：校验码与阶别结果成对返回，永远非空。
 */
data class StepResult(
    val code: StepModel.StepCode,
    val stats: StepStats
)

/**
 * 批量节奏汇总：一组投梭节奏的阶别分布与总体节拍。
 *
 * 口径：
 * - [validCount] / [invalidCount] 通过校验与未通过条数。
 * - [avgRpm] 合法条目的平均每分钟次数。
 * - [fastestLevel] / [slowestLevel] 合法条目中最快与最慢阶别。
 * - [distribution] 各阶别命中条数，五阶齐全便于直接画分布。
 * - [highSpeedCount] 连阶及以上的高速条目数。
 */
data class StepSummary(
    val validCount: Int,
    val invalidCount: Int,
    val avgRpm: Double,
    val fastestLevel: StepModel.StepLevel,
    val slowestLevel: StepModel.StepLevel,
    val distribution: Map<StepModel.StepLevel, Int>,
    val highSpeedCount: Int,
    val stoppedCount: Int
)

/**
 * 节奏落阶 Host：把每分钟投梭次数切到 缓/匀/急/连/飞 五阶。
 *
 * 区间归属（写死，左闭右开，飞阶上不封顶）：
 * - 缓：[0, 120)
 * - 匀：[120, 200)
 * - 急：[200, 300)
 * - 连：[300, 420)
 * - 飞：[420, ∞)
 * 等值归属：120 归匀、200 归急、300 归连、420 归飞——下界闭区间。
 *
 * 判定链用“从小到大逐级上界比较”实现：先命中哪个上界就落哪一阶，
 * 天然保证边界值被更高一阶接走，不出现两可归属。
 *
 * 本类为纯函数：无状态，同入参重复落阶结果一致（幂等）。
 */
class StepHost {

    companion object {
        /** 倍率基准：缓阶下界 120 次/分，speedRatio = rpm / 120。 */
        const val RATIO_BASE_RPM: Double = 120.0

        /** 四个阶界值：等值归属判定与边界自测共用同一份清单。 */
        val BOUNDARIES: List<Double> = listOf(
            StepModel.BOUND_SLOW_EVEN,
            StepModel.BOUND_EVEN_BRISK,
            StepModel.BOUND_BRISK_RAPID,
            StepModel.BOUND_RAPID_FLIGHT
        )
    }

    /** 主入口：先校验再落阶；非法值返回错误码与兜底零值。
     * 校验先于区间判定，NaN 与零值各成独立错误码，避免脏转速混进落阶分布。 */
    fun classify(model: StepModel): StepResult {
        val code = model.validate()
        if (code != StepModel.StepCode.OK) {
            return StepResult(code, StepStats.invalid())
        }
        return StepResult(StepModel.StepCode.OK, buildStats(model))
    }

    /** 裸值入口：直接传每分钟次数，走同一套判定。 */
    fun classifyRaw(picksPerMin: Double): StepResult =
        classify(StepModel(picksPerMin))

    /**
     * 落阶本体。
     *
     * 适用条件：调用前数值已通过校验（非 NaN、非负、非零）。
     */
    private fun buildStats(model: StepModel): StepStats {
        val rpm = model.picksPerMin
        val level = levelOf(rpm)
        val bounds = StepStats.boundsOf(level)
        val intervalMs = 60000.0 / rpm
        val ratio = rpm / RATIO_BASE_RPM
        val position = bandPosition(rpm, bounds.first, bounds.second, bounds.third)
        return StepStats(
            level = level,
            levelIndex = level.ordinal,
            rpm = rpm,
            intervalMs = intervalMs,
            lowerBound = bounds.first,
            upperBound = bounds.second,
            upperClosed = bounds.third,
            speedRatio = ratio,
            picksPerSecond = model.picksPerSecond(),
            bandPosition = position,
            pressureLabel = StepStats.pressureOf(level)
        )
    }

    /**
     * 逐级比较落阶：链中第一个未被越过的上界即所在阶。
     *
     * 为什么不用区间表反查：逐级比较对边界等值最直观，
     * 120/200/300/420 四个等值归属由“< 上界”直接锁定。
     */
    private fun levelOf(rpm: Double): StepModel.StepLevel = when {
        rpm < StepModel.BOUND_SLOW_EVEN -> StepModel.StepLevel.SLOW
        rpm < StepModel.BOUND_EVEN_BRISK -> StepModel.StepLevel.EVEN
        rpm < StepModel.BOUND_BRISK_RAPID -> StepModel.StepLevel.BRISK
        rpm < StepModel.BOUND_RAPID_FLIGHT -> StepModel.StepLevel.RAPID
        else -> StepModel.StepLevel.FLIGHT
    }

    /**
     * 阶内相对位置：(rpm − 下界) / 阶宽；飞阶无上界直接记 1。
     *
     * 位置夹紧在 0–1，防止浮点越界让进度条画出界。
     */
    private fun bandPosition(
        rpm: Double,
        lower: Double,
        upper: Double,
        upperClosed: Boolean
    ): Double {
        if (upperClosed) return 1.0
        val span = upper - lower
        if (span <= 0.0) return 0.0
        val raw = (rpm - lower) / span
        return raw.coerceIn(0.0, 1.0)
    }

    /** 批量落阶：逐条独立判定，单条非法不影响其余条目，顺序与入参一致。 */
    fun classifyAll(models: List<StepModel>): List<StepResult> =
        models.map { classify(it) }

    /** 裸值是否踩在阶界上：供界面标注“边界转速”。 */
    fun isBoundaryRpm(rpm: Double): Boolean = BOUNDARIES.contains(rpm)

    /** 阶别区间文字描述：下界–上界，飞阶记封顶。 */
    fun bandDescription(level: StepModel.StepLevel): String {
        val bounds = StepStats.boundsOf(level)
        val upper = if (bounds.third) "封顶" else "${bounds.second}"
        return "${level.label}：[${bounds.first}, $upper)"
    }

    /**
     * 批量汇总：统计阶别分布、平均节拍与快慢极值。
     *
     * 非法条目不计入分布：其节奏未通过校验，纳入平均会拉偏节拍口径；
     * 非法条数单独列出供上游排查。
     */
    fun summarize(models: List<StepModel>): StepSummary {
        val results = classifyAll(models)
        val valid = results.filter { it.code == StepModel.StepCode.OK }
        val invalid = results.size - valid.size
        if (valid.isEmpty()) {
            return StepSummary(
                validCount = 0,
                invalidCount = invalid,
                avgRpm = 0.0,
                fastestLevel = StepModel.StepLevel.SLOW,
                slowestLevel = StepModel.StepLevel.SLOW,
                distribution = emptyMap(),
                highSpeedCount = 0,
                stoppedCount = 0
            )
        }
        val avgRpm = valid.map { it.stats.rpm }.average()
        val fastest = valid.maxBy { it.stats.level.order }.stats.level
        val slowest = valid.minBy { it.stats.level.order }.stats.level
        val distribution = valid.groupingBy { it.stats.level }.eachCount()
        val highSpeed = valid.count { it.stats.isHighSpeed() }
        return StepSummary(
            validCount = valid.size,
            invalidCount = invalid,
            avgRpm = avgRpm,
            fastestLevel = fastest,
            slowestLevel = slowest,
            distribution = distribution,
            highSpeedCount = highSpeed,
            stoppedCount = results.count { it.code == StepModel.StepCode.ZERO_RPM }
        )
    }

    /** 合法条目的平均投梭间隔：毫秒；无合法条目返回 0。 */
    fun averageInterval(results: List<StepResult>): Double {
        val valid = results.filter { it.code == StepModel.StepCode.OK }
        if (valid.isEmpty()) return 0.0
        return valid.map { it.stats.intervalMs }.average()
    }

    /** 两条节奏快慢比较：前者更快返回正序差，用于节拍排序。 */
    fun orderDelta(a: StepModel, b: StepModel): Int {
        val ra = classify(a)
        val rb = classify(b)
        if (ra.code != StepModel.StepCode.OK || rb.code != StepModel.StepCode.OK) {
            return 0
        }
        return ra.stats.level.order - rb.stats.level.order
    }
}

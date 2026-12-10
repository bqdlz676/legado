package io.legado.app.core.host.axlestep

/** 校验注记：码值加可读说明，判定只认 code；文案仅供展示，改动说明不应影响分支判定。 */
data class StepCheck(val code: StepErrorCode, val message: String)

/** 计算结果密封族：成功携带落阶注记，失败携带校验结论；两类结果分开承载，上层按密封分支取数，不必判空混读。 */
sealed class StepResult {
    data class Success(val stats: AxleStepStats) : StepResult()
    data class Failure(val check: StepCheck) : StepResult()
}

/**
 * 载重阶 Host：把载重切成轻 / 常 / 重 / 大 / 超 五阶。
 * 纯函数，坏输入走错误码，不抛异常；边界归属固定为左闭右开。
 */
object AxleStepHost {

    /** 分界点写死在一处：调用方与测试都从这里取，避免阈值散落。 */
    val boundaryValues: List<Double> = listOf(1.0, 3.0, 8.0, 15.0)

    /**
     * 阶表：下界闭、上界开。
     * 二阶分界点 1.0 归常阶、3.0 归重阶、8.0 归大阶、15.0 归超阶；
     * 这样设计是为了让“恰好满载一档”按更高一档处理，偏保守调度。
     */
    fun boundaryTable(): List<StepBoundary> {
        return listOf(
            StepBoundary(StepLevel.LIGHT, 0.0, 1.0, "轻"),
            StepBoundary(StepLevel.NORMAL, 1.0, 3.0, "常"),
            StepBoundary(StepLevel.HEAVY, 3.0, 8.0, "重"),
            StepBoundary(StepLevel.LARGE, 8.0, 15.0, "大"),
            StepBoundary(StepLevel.OVER, 15.0, Double.POSITIVE_INFINITY, "超")
        )
    }

    /** 数值层校验：先 NaN，再无穷，再负值；顺序固定以保证幂等。 */
    fun check(load: Double): StepCheck {
        if (load.isNaN()) {
            return StepCheck(StepErrorCode.E_NAN, "载重为非数 NaN")
        }
        if (load.isInfinite()) {
            return StepCheck(StepErrorCode.E_INFINITE, "载重为无穷大")
        }
        if (load < 0.0) {
            return StepCheck(StepErrorCode.E_NEGATIVE, "载重为负")
        }
        return StepCheck(StepErrorCode.OK, "载重合法")
    }

    /**
     * 落阶主入口：沿阶表顺序匹配首个包含区间。
     * 为什么顺序遍历而不是二分：五阶表极小，遍历可读性优先；
     * 阶数增长到两位数以上再换二分。
     */
    fun classify(load: Double): StepResult {
        val check = check(load)
        if (check.code != StepErrorCode.OK) {
            return StepResult.Failure(check)
        }
        val matched = boundaryTable().firstOrNull { it.contains(load) }
        val level = matched?.level ?: StepLevel.ILLEGAL
        val interval = matched?.intervalText() ?: "—"
        val stats = AxleStepStats(level, level.rank, interval, load, isLegal = true)
        return StepResult.Success(stats)
    }

    /** 包装输入对象的便捷入口：与裸值判定共用同一套逻辑，保持口径一致。 */
    fun classifyInput(input: AxleStepInput): StepResult {
        return classify(input.load)
    }

    /** 阶数统计：合法阶固定五档，非法阶不计入；供面板核对阶表有没有被增减档位。 */
    fun legalLevelCount(): Int {
        return StepLevel.values().count { it != StepLevel.ILLEGAL }
    }

    /** 取某阶的边界注记；越界返回 null 以外的兜底对象，避免上层判空。 */
    fun boundaryOf(level: StepLevel): StepBoundary {
        return boundaryTable().firstOrNull { it.level == level }
            ?: StepBoundary(StepLevel.ILLEGAL, Double.NaN, Double.NaN, "非法")
    }

    /** 是否为分界点附近：容差 1e-12，用于注记高亮，不改变归属。 */
    fun isAtBoundary(load: Double): Boolean {
        if (!load.isFinite()) return false
        return boundaryValues.any { Math.abs(it - load) <= 1e-12 }
    }

    /** 升阶邻接：超阶之上封顶仍为超阶；非法阶回到轻阶起点。 */
    fun nextLevel(level: StepLevel): StepLevel {
        val order = legalLevels()
        val index = order.indexOf(level)
        if (index < 0) return StepLevel.LIGHT
        if (index == order.size - 1) return StepLevel.OVER
        return order[index + 1]
    }

    /** 降阶邻接：轻阶之下封底仍为轻阶；非法阶不动。 */
    fun previousLevel(level: StepLevel): StepLevel {
        val order = legalLevels()
        val index = order.indexOf(level)
        if (index <= 0) return StepLevel.LIGHT
        return order[index - 1]
    }

    /** 合法阶顺序表：从轻到超，阶号与表下标一一对应。 */
    fun legalLevels(): List<StepLevel> {
        return listOf(StepLevel.LIGHT, StepLevel.NORMAL, StepLevel.HEAVY, StepLevel.LARGE, StepLevel.OVER)
    }

    /** 按阶号反查阶别：越号返回非法，避免上层拿错序号。 */
    fun levelByRank(rank: Int): StepLevel {
        return legalLevels().firstOrNull { it.rank == rank } ?: StepLevel.ILLEGAL
    }

    /** 阶别调度注记透传：Host 不另撰文案，口径集中在 StepAdvice。 */
    fun advice(level: StepLevel): String {
        return StepAdvice.forLevel(level)
    }

    /** 两载重落阶先后比较：阶号大者为重；非法阶互不为先后。 */
    fun compare(left: Double, right: Double): Int {
        val l = classify(left)
        val r = classify(right)
        val lRank = (l as? StepResult.Success)?.stats?.rank ?: 0
        val rRank = (r as? StepResult.Success)?.stats?.rank ?: 0
        return lRank.compareTo(rRank)
    }

    /** 载重是否落在合法数值域：有限且非负；越界由落阶分支另行标注。 */
    fun withinNumericDomain(load: Double): Boolean {
        return load.isFinite() && load >= 0.0
    }

    /** 阶宽快照：供刻度绘制取各阶跨度，OVER 阶宽度为无穷。 */
    fun spanSnapshot(): Map<StepLevel, Double> {
        return boundaryTable().associate { it.level to it.span() }
    }

    /** 阶中点快照：供注记标签居中摆放，口径与边界表一致。 */
    fun midpointSnapshot(): Map<StepLevel, Double> {
        return boundaryTable().associate { it.level to it.midpoint() }
    }

    /** 限速政策透传：Host 不另定值，口径集中在 StepPolicy。 */
    fun speedLimit(level: StepLevel): Double {
        return StepPolicy.speedLimit(level)
    }

    /** 限轴政策透传：与限速同一政策对象，避免两处各写一套。 */
    fun axleLimit(level: StepLevel): Int {
        return StepPolicy.axleLimit(level)
    }

    /** 低于当前阶的阶数：用于估算还能加码几阶；非法阶记零。 */
    fun levelsBelow(level: StepLevel): Int {
        val order = legalLevels()
        val index = order.indexOf(level)
        return if (index < 0) 0 else index
    }

    /** 高于当前阶的阶数：超阶之上为零；非法阶按最轻计。 */
    fun levelsAbove(level: StepLevel): Int {
        val order = legalLevels()
        val index = order.indexOf(level)
        if (index < 0) return order.size - 1
        return order.size - 1 - index
    }

    /** 坏载重兜底值：NaN 与无穷回退零，负值回退零，保证后续比较可算。 */
    fun clampLoad(load: Double): Double {
        if (!load.isFinite() || load < 0.0) return 0.0
        return load
    }

    /** 单行描述：阶名、区间、限速拼一句，供列表行直接展示。 */
    fun describe(load: Double): String {
        val result = classify(load)
        val stats = (result as? StepResult.Success)?.stats
            ?: return "非法阶 — 待补参数"
        return "${stats.oneLine()}｜限速 ${speedLimit(stats.level)}"
    }

    /** 最低阶下界：轻阶起点零，供刻度轴定位。 */
    fun lowerBound(): Double {
        return boundaryTable().first().lower
    }

    /** 分界点升序校验：表内边界必须递增，供自检边界表是否被改乱。 */
    fun boundariesMonotonic(): Boolean {
        val lowers = boundaryTable().map { it.lower }
        return lowers == lowers.sorted()
    }
}
